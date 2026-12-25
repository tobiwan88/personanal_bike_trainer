package io.github.tobiwan88.biketrainer.ui.chart

import androidx.compose.ui.geometry.Offset
import io.github.tobiwan88.biketrainer.domain.Route
import io.github.tobiwan88.biketrainer.domain.RoutePoint
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.sinh
import kotlin.math.tan

/** What a Web Mercator map has to show to lie exactly behind the drawn route. */
data class MapCamera(val latitude: Double, val longitude: Double, val zoom: Double)

/** Centres the route north up in a box of [width] × [height] dp, in the projection of online maps. */
internal class RouteFit(route: Route, private val width: Float, private val height: Float, padding: Float) {
    private val west = route.points.minOf { mercatorX(it.longitude) }
    private val east = route.points.maxOf { mercatorX(it.longitude) }
    private val north = route.points.minOf { mercatorY(it.latitude) }
    private val south = route.points.maxOf { mercatorY(it.latitude) }
    private val centerX = (west + east) / 2
    private val centerY = (north + south) / 2

    /** The width of the whole world in dp. A route without extent in one direction divides to infinity. */
    private val worldSize = minOf(
        (width - 2 * padding).coerceAtLeast(1f) / (east - west),
        (height - 2 * padding).coerceAtLeast(1f) / (south - north),
        TILE_SIZE_DP * 2.0.pow(CLOSEST_ZOOM),
    )

    val camera = MapCamera(
        latitude = Math.toDegrees(atan(sinh(PI * (1 - 2 * centerY)))),
        longitude = centerX * 360 - 180,
        zoom = log2(worldSize / TILE_SIZE_DP),
    )

    /** Position in dp from the top left corner of the box. */
    fun offsetOf(point: RoutePoint) = Offset(
        width / 2 + ((mercatorX(point.longitude) - centerX) * worldSize).toFloat(),
        height / 2 + ((mercatorY(point.latitude) - centerY) * worldSize).toFloat(),
    )

    private fun mercatorX(longitude: Double) = (longitude + 180) / 360

    private fun mercatorY(latitude: Double): Double {
        val radians = Math.toRadians(latitude.coerceIn(-LATITUDE_LIMIT, LATITUDE_LIMIT))
        return (1 - ln(tan(PI / 4 + radians / 2)) / PI) / 2
    }
}

private const val TILE_SIZE_DP = 512.0
private const val CLOSEST_ZOOM = 17
private const val LATITUDE_LIMIT = 85.05
