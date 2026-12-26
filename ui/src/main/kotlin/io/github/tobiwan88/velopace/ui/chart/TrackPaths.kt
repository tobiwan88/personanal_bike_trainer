package io.github.tobiwan88.velopace.ui.chart

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import io.github.tobiwan88.velopace.domain.Route

/**
 * A route's lines on screen for one [projection], in pixels. The whole track is projected once. The part
 * behind the rider only grows, so a step of the rider adds the points just passed and nothing else.
 */
internal class TrackPaths(private val route: Route, private val projection: MapProjection, private val density: Float) {
    val whole = Path().also { it.add(projection.linesOf(route.points)) }

    private val ridden = Path()
    private var riddenTo = 0

    /** The track as far as the last recorded point at or before [distanceMeters], and from there to the rider. */
    fun behind(distanceMeters: Double): Pair<Path, Path> {
        val passed = route.lastIndexUpTo(distanceMeters).coerceAtLeast(0)
        if (passed < riddenTo) {
            ridden.reset()
            riddenTo = 0
        }
        if (passed > riddenTo) {
            ridden.add(projection.linesOf(route.points.subList(riddenTo, passed + 1)))
            riddenTo = passed
        }
        val rest = Path().also {
            it.add(projection.linesOf(listOf(route.points[passed], route.pointAt(distanceMeters))))
        }
        return ridden to rest
    }

    private fun Path.add(lines: List<List<Offset>>) {
        for (line in lines) {
            line.forEachIndexed { index, offset ->
                val pixel = offset * density
                if (index == 0) moveTo(pixel.x, pixel.y) else lineTo(pixel.x, pixel.y)
            }
        }
    }
}
