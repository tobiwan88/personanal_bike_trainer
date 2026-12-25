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
        val fit = RouteFit(Route("square", listOf(southWest, northEast)), width = 300f, height = 200f, padding = 10f)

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
        val fit = RouteFit(Route("straight", listOf(west, east)), width = 400f, height = 200f, padding = 20f)

        val worldSize = 512 * 2.0.pow(fit.camera.zoom)

        assertEquals(worldSize * 0.1 / 360, (fit.offsetOf(east).x - fit.offsetOf(west).x).toDouble(), 0.01)
        assertEquals(8.05, fit.camera.longitude, 1e-9)
        assertEquals(0.0, fit.camera.latitude, 1e-9)
    }

    @Test
    fun `a very short route does not zoom in endlessly`() {
        val start = RoutePoint(47.0, 8.0, 0.0, 0.0)
        val end = RoutePoint(47.000001, 8.0, 0.1, 0.0)

        val fit = RouteFit(Route("tiny", listOf(start, end)), width = 400f, height = 200f, padding = 20f)

        assertEquals(17.0, fit.camera.zoom, 1e-9)
        assertTrue(fit.offsetOf(start).y in 99f..101f)
    }
}
