package io.github.tobiwan88.biketrainer.route

import io.github.tobiwan88.biketrainer.domain.Route
import io.github.tobiwan88.biketrainer.domain.RoutePoint
import kotlin.test.Test
import kotlin.test.assertEquals

class GradeSimulationTest {
    private val steadyClimb = route(0.0 to 0.0, 1000.0 to 100.0)
    private val elevationSpike = route(0.0 to 0.0, 100.0 to 0.0, 102.0 to 2.0, 104.0 to 0.0, 200.0 to 0.0)

    @Test
    fun `difficulty scales the grade sent to the trainer`() {
        val simulation = GradeSimulation(steadyClimb, GradeSettings(difficultyPercent = 50))

        assertEquals(5.0, simulation.loadAt(500.0).percent, 1e-9)
    }

    @Test
    fun `grade limit applies after difficulty`() {
        val simulation = GradeSimulation(steadyClimb, GradeSettings(difficultyPercent = 100, maxGradePercent = 6.0))

        assertEquals(6.0, simulation.loadAt(500.0).percent, 1e-9)
    }

    @Test
    fun `smoothing flattens gps elevation spikes`() {
        val simulation = GradeSimulation(elevationSpike, GradeSettings(smoothingMeters = 40.0))

        assertEquals(0.0, simulation.smoothedGradeAt(101.0), 1e-9)
    }

    @Test
    fun `grade stays correct at and beyond both ends of the route`() {
        val simulation = GradeSimulation(steadyClimb)

        listOf(-10.0, 0.0, 1000.0, 1010.0).forEach {
            assertEquals(10.0, simulation.smoothedGradeAt(it), 1e-9)
        }
    }

    private fun route(vararg profile: Pair<Double, Double>) =
        Route("test", profile.map { (distance, elevation) -> RoutePoint(0.0, 0.0, distance, elevation) })
}
