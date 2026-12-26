package io.github.tobiwan88.biketrainer.ui.chart

import io.github.tobiwan88.biketrainer.domain.Route
import io.github.tobiwan88.biketrainer.domain.RoutePoint
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RouteFitTest {
    @Test
    fun `north is up and the route is centred with its true proportions`() {
        // A square on the ground at 60° north: a degree of longitude is half as long as one of latitude.
        val southWest = RoutePoint(59.995, 10.0, 0.0, 0.0)
        val northEast = RoutePoint(60.005, 10.02, 1_000.0, 0.0)
        val fit = fitRoute(Route("square", listOf(southWest, northEast)), width = 300f, height = 200f, padding = 10f)

        val from = fit.offsetOf(southWest)
        val to = fit.offsetOf(northEast)

        assertEquals(10f, to.y, 0.1f)
        assertEquals(190f, from.y, 0.1f)
        assertEquals(150f, (from.x + to.x) / 2, 0.1f)
        assertEquals(180f, to.x - from.x, 0.5f)
    }

    @Test
    fun `the camera matches the drawn scale`() {
        val west = RoutePoint(0.0, 8.0, 0.0, 0.0)
        val east = RoutePoint(0.0, 8.1, 1_000.0, 0.0)
        val fit = fitRoute(Route("straight", listOf(west, east)), width = 400f, height = 200f, padding = 20f)

        val worldSize = 512 * 2.0.pow(fit.camera.zoom)

        assertEquals(worldSize * 0.1 / 360, (fit.offsetOf(east).x - fit.offsetOf(west).x).toDouble(), 0.01)
        assertEquals(8.05, fit.camera.longitude, 1e-9)
        assertEquals(0.0, fit.camera.latitude, 1e-9)
    }

    @Test
    fun `a very short route does not zoom in endlessly`() {
        val start = RoutePoint(47.0, 8.0, 0.0, 0.0)
        val end = RoutePoint(47.000001, 8.0, 0.1, 0.0)

        val fit = fitRoute(Route("tiny", listOf(start, end)), width = 400f, height = 200f, padding = 20f)

        assertEquals(17.0, fit.camera.zoom, 1e-9)
        assertTrue(fit.offsetOf(start).y in 99f..101f)
    }

    @Test
    fun `a tilted camera shows what is near larger than what is far`() {
        val projection = MapProjection(MapCamera(0.0, 0.0, ZOOM, tilt = 45.0), width = 200f, height = 100f)

        val far = projection.offsetOf(at(south = -50, east = 20))
        val near = projection.offsetOf(at(south = 50, east = 20))

        assertTrue(far.y in 0f..50f && near.y in 50f..100f)
        assertTrue(50f - far.y < near.y - 50f)
        assertTrue(far.x - 100f < 20f && near.x - 100f > 20f)
    }

    @Test
    fun `the tilted view turns the road ahead up and keeps the rider low in the middle`() {
        val start = RoutePoint(47.0, 8.0, 0.0, 0.0)
        val east = RoutePoint(47.0, 8.02, 1_500.0, 0.0)
        val projection = followRider(Route("east", listOf(start, east)), distanceMeters = 700.0, width = 400f, height = 200f)

        val rider = projection.offsetOf(Route("east", listOf(start, east)).pointAt(700.0))
        val ahead = projection.offsetOf(Route("east", listOf(start, east)).pointAt(900.0))

        assertEquals(90.0, projection.camera.bearing, 0.01)
        assertEquals(200f, rider.x, 0.1f)
        assertEquals(150f, rider.y, 0.1f)
        assertEquals(200f, ahead.x, 0.1f)
        assertTrue(ahead.y < rider.y)
    }

    @Test
    fun `the view still looks along the road at its end`() {
        val start = RoutePoint(47.0, 8.0, 0.0, 0.0)
        val north = RoutePoint(47.01, 8.0, 1_100.0, 0.0)

        val projection = followRider(Route("north", listOf(start, north)), distanceMeters = 1_100.0, width = 400f, height = 200f)

        assertEquals(0.0, projection.camera.bearing, 0.01)
    }

    @Test
    fun `a tilted line is cut where it leaves the view behind the camera`() {
        val projection = MapProjection(MapCamera(0.0, 0.0, ZOOM, tilt = 55.0), width = 200f, height = 100f)
        val points = listOf(0, 50, 150, 50, 200).map { at(south = it) }

        val pieces = projection.linesOf(points)

        assertEquals(listOf(3, 3), pieces.map { it.size })
        assertEquals(1, MapProjection(projection.camera.copy(tilt = 0.0), 200f, 100f).linesOf(points).size)
    }

    /** A point this many dp from the middle of a map on the equator at [ZOOM]. */
    private fun at(south: Int, east: Int = 0): RoutePoint {
        val degreesPerDp = 360.0 / (512 * 2.0.pow(ZOOM))
        return RoutePoint(-south * degreesPerDp, east * degreesPerDp, 0.0, 0.0)
    }

    private companion object {
        const val ZOOM = 8.0
    }
}
