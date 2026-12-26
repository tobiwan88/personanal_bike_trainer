package io.github.tobiwan88.biketrainer.ui.chart

import androidx.compose.ui.geometry.Offset
import io.github.tobiwan88.biketrainer.domain.Route
import io.github.tobiwan88.biketrainer.domain.RoutePoint
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.tan

/** What a Web Mercator map has to show to lie exactly behind the drawn route. */
data class MapCamera(
    val latitude: Double,
    val longitude: Double,
    val zoom: Double,
    /** Degrees clockwise from north that point up. */
    val bearing: Double = 0.0,
    /** Degrees the view leans away from straight down. */
    val tilt: Double = 0.0,
)

/**
 * Where [camera] shows points in a box of [width] × [height] dp. The perspective is the one of MapLibre:
 * the camera stands 1.5 box heights away from the point in the middle.
 */
internal class MapProjection(val camera: MapCamera, private val width: Float, private val height: Float) {
    private val worldSize = TILE_SIZE_DP * 2.0.pow(camera.zoom)
    private val centerX = mercatorX(camera.longitude)
    private val centerY = mercatorY(camera.latitude)
    private val bearing = Math.toRadians(camera.bearing)
    private val tilt = Math.toRadians(camera.tilt)
    private val distance = CAMERA_DISTANCE * height

    /** Position in dp from the top left corner of the box. */
    fun offsetOf(point: RoutePoint) = project(groundOf(point))

    /** The track on screen, in pieces: what lies far behind a tilted camera is cut off. */
    fun linesOf(points: List<RoutePoint>): List<List<Offset>> {
        val pieces = mutableListOf<MutableList<Offset>>()
        var previous: Offset? = null
        for (ground in points.map(::groundOf)) {
            val isShown = camera.tilt == 0.0 || ground.y <= height
            val wasShown = previous?.let { camera.tilt == 0.0 || it.y <= height }
            if (isShown && wasShown != true) pieces += mutableListOf<Offset>()
            if (wasShown != null && wasShown != isShown) {
                val from = previous!!
                pieces.last() += project(from + (ground - from) * ((height - from.y) / (ground.y - from.y)))
            }
            if (isShown) pieces.last() += project(ground)
            previous = ground
        }
        return pieces
    }

    /** Position on the untilted map, in dp from its middle. */
    private fun groundOf(point: RoutePoint): Offset {
        val east = (mercatorX(point.longitude) - centerX) * worldSize
        val south = (mercatorY(point.latitude) - centerY) * worldSize
        return Offset(
            (east * cos(bearing) + south * sin(bearing)).toFloat(),
            (south * cos(bearing) - east * sin(bearing)).toFloat(),
        )
    }

    private fun project(ground: Offset): Offset {
        val scale = (distance / (distance - ground.y * sin(tilt))).toFloat()
        return Offset(width / 2 + ground.x * scale, height / 2 + ground.y * cos(tilt).toFloat() * scale)
    }
}

/** Centres the whole route, north up. */
internal fun fitRoute(route: Route, width: Float, height: Float, padding: Float): MapProjection {
    val west = route.points.minOf { mercatorX(it.longitude) }
    val east = route.points.maxOf { mercatorX(it.longitude) }
    val north = route.points.minOf { mercatorY(it.latitude) }
    val south = route.points.maxOf { mercatorY(it.latitude) }

    /** The width of the whole world in dp. A route without extent in one direction divides to infinity. */
    val worldSize = minOf(
        (width - 2 * padding).coerceAtLeast(1f) / (east - west),
        (height - 2 * padding).coerceAtLeast(1f) / (south - north),
        TILE_SIZE_DP * 2.0.pow(CLOSEST_ZOOM),
    )
    val camera = MapCamera(
        latitude = latitudeOf((north + south) / 2),
        longitude = longitudeOf((west + east) / 2),
        zoom = log2(worldSize / TILE_SIZE_DP),
    )
    return MapProjection(camera, width, height)
}

/** Tilted and turned so that the road ahead runs up the screen, with the rider in its lower part. */
internal fun followRider(route: Route, distanceMeters: Double, width: Float, height: Float): MapProjection {
    val rider = route.pointAt(distanceMeters)
    val start = distanceMeters.coerceAtMost(route.distanceMeters - LOOK_AHEAD_METERS)
    val from = route.pointAt(start)
    val to = route.pointAt(start + LOOK_AHEAD_METERS)
    val bearing = atan2(
        mercatorX(to.longitude) - mercatorX(from.longitude),
        mercatorY(from.latitude) - mercatorY(to.latitude),
    )
    // How far ahead of the rider the middle of the map is, so that the rider shows a quarter below it.
    val below = height / 4.0
    val distance = CAMERA_DISTANCE * height
    val tilt = Math.toRadians(FOLLOW_TILT)
    val ahead = below * distance / (distance * cos(tilt) + below * sin(tilt))
    val worldSize = TILE_SIZE_DP * 2.0.pow(FOLLOW_ZOOM)
    val camera = MapCamera(
        latitude = latitudeOf(mercatorY(rider.latitude) - cos(bearing) * ahead / worldSize),
        longitude = longitudeOf(mercatorX(rider.longitude) + sin(bearing) * ahead / worldSize),
        zoom = FOLLOW_ZOOM,
        bearing = Math.toDegrees(bearing),
        tilt = FOLLOW_TILT,
    )
    return MapProjection(camera, width, height)
}

private fun mercatorX(longitude: Double) = (longitude + 180) / 360

private fun mercatorY(latitude: Double): Double {
    val radians = Math.toRadians(latitude.coerceIn(-LATITUDE_LIMIT, LATITUDE_LIMIT))
    return (1 - ln(tan(PI / 4 + radians / 2)) / PI) / 2
}

private fun longitudeOf(x: Double) = x * 360 - 180

private fun latitudeOf(y: Double) = Math.toDegrees(atan(sinh(PI * (1 - 2 * y))))

private const val TILE_SIZE_DP = 512.0
private const val CAMERA_DISTANCE = 1.5f
private const val CLOSEST_ZOOM = 17
private const val FOLLOW_ZOOM = 15.0
private const val FOLLOW_TILT = 55.0
private const val LOOK_AHEAD_METERS = 150.0
private const val LATITUDE_LIMIT = 85.05
