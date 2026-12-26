package io.github.tobiwan88.velopace.simulator

import io.github.tobiwan88.velopace.domain.TrainerLoad
import io.github.tobiwan88.velopace.ftms.FtmsTrainer
import io.github.tobiwan88.velopace.route.GradeSettings
import io.github.tobiwan88.velopace.workout.FreeRide
import io.github.tobiwan88.velopace.workout.FreeRideMode
import io.github.tobiwan88.velopace.workout.LoadState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.testTimeSource

@OptIn(ExperimentalCoroutinesApi::class)
class FreeRideOnSimulatorTest {
    private val transport = SimulatedFtmsTransport()
    private val trainer = FtmsTrainer(transport)

    @Test
    fun `clock and distance wait for the first pedal stroke`() = runTest {
        transport.rider.preferredCadenceRpm = 0.0
        val ride = startRide()
        advanceTimeBy(30.seconds)
        assertEquals(Duration.ZERO, ride.state.value.clock.ridden)
        assertEquals(0.0, ride.state.value.distanceMeters)

        transport.rider.preferredCadenceRpm = 90.0
        advanceTimeBy(30.seconds)
        assertTrue(ride.state.value.clock.ridden > 25.seconds)
        assertTrue(ride.state.value.distanceMeters > 100)
    }

    @Test
    fun `a trainer without simulation mode rides the free ride by watts`() = runTest {
        val transport = SimulatedFtmsTransport(hasSimulationMode = false)
        val trainer = FtmsTrainer(transport)
        val ride = FreeRide(trainer, riderWeightKg = 75.0, ftpWatts = 250, timeSource = testTimeSource)
        backgroundScope.launch { trainer.stayConnected() }
        backgroundScope.launch { ride.run() }
        advanceTimeBy(20.seconds)

        assertEquals(FreeRideMode.POWER, ride.state.value.mode)
        assertEquals(TrainerLoad.TargetPower(ride.state.value.targetWatts), transport.load.value)
    }

    @Test
    fun `the chosen grade reaches the trainer scaled and slows the bike`() = runTest {
        val ride = startRide()
        advanceTimeBy(1.minutes)
        assertEquals(TrainerLoad.RoadGrade(0.0), transport.load.value)
        val flatSpeed = ride.state.value.speedKph

        repeat(6) { ride.adjust(1) }
        advanceTimeBy(1.minutes)

        assertEquals(6.0, ride.state.value.gradePercent)
        assertEquals(TrainerLoad.RoadGrade(3.0), transport.load.value)
        assertTrue(ride.state.value.speedKph < flatSpeed)
        assertEquals(false, ride.state.value.isFinished)
    }

    @Test
    fun `grade and watts stay within their limits`() = runTest {
        val ride = startRide(GradeSettings(difficultyPercent = 100, maxGradePercent = 5.0))
        repeat(40) { ride.adjust(1) }
        advanceTimeBy(5.seconds)
        assertEquals(20, ride.state.value.chosenGradePercent)
        assertEquals(TrainerLoad.RoadGrade(5.0), transport.load.value)

        repeat(60) { ride.adjust(-1) }
        assertEquals(-10, ride.state.value.chosenGradePercent)

        ride.select(FreeRideMode.POWER)
        repeat(20) { ride.adjust(-1) }
        assertEquals(50, ride.state.value.targetWatts)
    }

    @Test
    fun `fixed watts ramp up, follow the buttons and give way to the grade again`() = runTest {
        val ride = startRide()
        advanceTimeBy(20.seconds)
        ride.adjust(2)

        ride.select(FreeRideMode.POWER)
        repeat(13) { ride.adjust(1) }
        advanceTimeBy(1.seconds)
        assertTrue(ride.state.value.loadState is LoadState.PowerRamp)
        assertNull(ride.state.value.gradePercent)
        advanceTimeBy(10.seconds)
        assertEquals(TrainerLoad.TargetPower(260), transport.load.value)

        ride.adjust(-1)
        advanceTimeBy(1.seconds)
        assertEquals(TrainerLoad.TargetPower(250), transport.load.value)

        ride.select(FreeRideMode.GRADE)
        advanceTimeBy(1.seconds)
        assertEquals(TrainerLoad.RoadGrade(1.0), transport.load.value)
    }

    @Test
    fun `slow cadence releases fixed watts`() = runTest {
        val ride = startRide()
        ride.select(FreeRideMode.POWER)
        advanceTimeBy(20.seconds)
        assertEquals(TrainerLoad.TargetPower(130), transport.load.value)

        transport.rider.preferredCadenceRpm = 30.0
        advanceTimeBy(10.seconds)

        assertTrue(ride.state.value.loadState is LoadState.CadenceProtection)
    }

    @Test
    fun `pause and a lost trainer release the resistance and stop the bike`() = runTest {
        val ride = startRide()
        ride.select(FreeRideMode.POWER)
        advanceTimeBy(20.seconds)

        ride.pause()
        advanceTimeBy(1.seconds)
        val distance = ride.state.value.distanceMeters
        advanceTimeBy(10.seconds)
        assertEquals(distance, ride.state.value.distanceMeters)
        assertEquals(TrainerLoad.RoadGrade(0.0), transport.load.value)

        ride.resume()
        advanceTimeBy(10.seconds)
        transport.isReachable = false
        advanceTimeBy(30.seconds)
        assertEquals(LoadState.LinkLost, ride.state.value.loadState)
        assertTrue(ride.state.value.clock.isPaused)
    }

    private fun TestScope.startRide(gradeSettings: GradeSettings = GradeSettings()): FreeRide {
        val ride = FreeRide(trainer, riderWeightKg = 75.0, ftpWatts = 250, gradeSettings, timeSource = testTimeSource)
        backgroundScope.launch { trainer.stayConnected() }
        backgroundScope.launch { ride.run() }
        return ride
    }
}
