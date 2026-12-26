package io.github.tobiwan88.velopace.domain

import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals

class RouteTest {
    private val route = Route("hills", List(200) { RoutePoint(0.0, 0.0, 100.0 + it * 10.0, 500 + 40 * sin(it / 7.0)) })

    @Test
    fun `the climb still ahead counts every rise after the rider`() {
        val distances = listOf(0.0, 100.0, 105.0, 110.0, 777.7, 1_500.0, 2_085.0, 2_090.0, 3_000.0)
        for (distance in distances) {
            val here = route.elevationAt(distance.coerceIn(100.0, route.distanceMeters))
            val ahead = listOf(here) + route.points.filter { it.distanceMeters > distance }.map { it.elevationMeters }
            val expected = ahead.zipWithNext { a, b -> (b - a).coerceAtLeast(0.0) }.sum()

            assertEquals(expected, route.ascentMetersAfter(distance), 1e-9, "after $distance m")
        }
    }

    @Test
    fun `the last point up to a distance is found`() {
        assertEquals(-1, route.lastIndexUpTo(99.0))
        assertEquals(0, route.lastIndexUpTo(100.0))
        assertEquals(0, route.lastIndexUpTo(109.9))
        assertEquals(1, route.lastIndexUpTo(110.0))
        assertEquals(199, route.lastIndexUpTo(9_999.0))
    }

    @Test
    fun `the elevation range spans all points`() {
        assertEquals(route.points.minOf { it.elevationMeters }, route.lowestElevationMeters)
        assertEquals(route.points.maxOf { it.elevationMeters }, route.highestElevationMeters)
    }
}
