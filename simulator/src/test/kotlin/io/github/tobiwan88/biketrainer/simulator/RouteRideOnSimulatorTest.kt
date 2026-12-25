package io.github.tobiwan88.biketrainer.simulator

import io.github.tobiwan88.biketrainer.domain.Route
import io.github.tobiwan88.biketrainer.domain.RoutePoint
import io.github.tobiwan88.biketrainer.domain.TrainerLoad
import io.github.tobiwan88.biketrainer.ftms.FtmsTrainer
import io.github.tobiwan88.biketrainer.route.RouteRide
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.testTimeSource

@OptIn(ExperimentalCoroutinesApi::class)
class RouteRideOnSimulatorTest {
    private val transport = SimulatedFtmsTransport()
    private val trainer = FtmsTrainer(transport)
    private val climb = Route("climb", listOf(RoutePoint(0.0, 0.0, 0.0, 0.0), RoutePoint(0.0, 0.0, 500.0, 30.0)))

    @Test
    fun `climb sends the scaled grade and finishes released`() = runTest {
        val ride = startRide()
        advanceTimeBy(20.seconds)
        assertEquals(TrainerLoad.RoadGrade(3.0), transport.load.value)

        advanceTimeBy(5.minutes)
        assertTrue(ride.state.value.isFinished)
        assertEquals(TrainerLoad.RoadGrade(0.0), transport.load.value)
    }

    @Test
    fun `pause stops the bike and releases the grade`() = runTest {
        val ride = startRide()
        advanceTimeBy(20.seconds)

        ride.pause()
        advanceTimeBy(1.seconds)
        val distance = ride.state.value.distanceMeters
        advanceTimeBy(10.seconds)

        assertEquals(distance, ride.state.value.distanceMeters)
        assertEquals(TrainerLoad.RoadGrade(0.0), transport.load.value)
    }

    @Test
    fun `difficulty scales the grade of the running ride within its limits`() = runTest {
        val ride = startRide()
        advanceTimeBy(20.seconds)

        ride.adjustDifficulty(1)
        advanceTimeBy(1.seconds)
        assertEquals(TrainerLoad.RoadGrade(3.6), transport.load.value)

        repeat(12) { ride.adjustDifficulty(-1) }
        advanceTimeBy(1.seconds)
        assertEquals(TrainerLoad.RoadGrade(0.0), transport.load.value)
        assertEquals(0, ride.state.value.difficultyPercent)

        repeat(12) { ride.adjustDifficulty(1) }
        assertEquals(100, ride.state.value.difficultyPercent)
    }

    private fun TestScope.startRide(): RouteRide {
        val ride = RouteRide(trainer, climb, riderWeightKg = 75.0, timeSource = testTimeSource)
        backgroundScope.launch { trainer.stayConnected() }
        backgroundScope.launch { ride.run() }
        return ride
    }
}
