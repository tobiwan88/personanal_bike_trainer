package io.github.tobiwan88.biketrainer.simulator

import io.github.tobiwan88.biketrainer.domain.StepTarget
import io.github.tobiwan88.biketrainer.domain.TrainerLink
import io.github.tobiwan88.biketrainer.domain.TrainerLoad
import io.github.tobiwan88.biketrainer.domain.Workout
import io.github.tobiwan88.biketrainer.domain.WorkoutStep
import io.github.tobiwan88.biketrainer.ftms.FtmsTrainer
import io.github.tobiwan88.biketrainer.workout.LoadState
import io.github.tobiwan88.biketrainer.workout.WorkoutRide
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.testTimeSource

@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutRideOnSimulatorTest {
    private val transport = SimulatedFtmsTransport()
    private val trainer = FtmsTrainer(transport)
    private val target = TrainerLoad.TargetPower(250)

    @Test
    fun `trainer reaches the workout target`() = runTest {
        startRide()
        advanceTimeBy(20.seconds)

        assertEquals(target, transport.load.value)
        assertEquals(250, trainer.telemetry.value.powerWatts)
    }

    @Test
    fun `short outage releases on reconnect and ramps back while the clock runs`() = runTest {
        val ride = startRide()
        advanceTimeBy(20.seconds)
        val loads = mutableListOf<TrainerLoad>()
        backgroundScope.launch { transport.load.toList(loads) }

        transport.isReachable = false
        advanceTimeBy(5.seconds)
        assertEquals(LoadState.LinkLost, ride.state.value.loadState)
        transport.isReachable = true
        advanceTimeBy(15.seconds)

        assertEquals(listOf(target, TrainerLoad.RoadGrade(0.0)), loads.take(2))
        assertEquals(target, loads.last())
        val rampWatts = loads.drop(2).map { assertIs<TrainerLoad.TargetPower>(it).watts }
        assertTrue(rampWatts.zipWithNext().all { (a, b) -> abs(b - a) <= 40 }, "Not a soft ramp: $rampWatts")
        assertFalse(ride.state.value.playback.isPaused)
        assertTrue(ride.state.value.playback.position > 38.seconds)
    }

    @Test
    fun `long outage pauses and keeps resistance released after reconnect`() = runTest {
        val ride = startRide()
        advanceTimeBy(20.seconds)

        transport.isReachable = false
        advanceTimeBy(40.seconds)
        transport.isReachable = true
        advanceTimeBy(20.seconds)

        assertEquals(TrainerLink.READY, trainer.link.value)
        assertTrue(ride.state.value.playback.isPaused)
        assertEquals(TrainerLoad.RoadGrade(0.0), transport.load.value)

        ride.resume()
        advanceTimeBy(10.seconds)
        assertEquals(target, transport.load.value)
    }

    @Test
    fun `exhausted rider is released before cadence collapses and gets the load back`() = runTest {
        val ride = startRide()
        advanceTimeBy(20.seconds)

        transport.rider.sustainablePowerWatts = 200
        advanceTimeBy(4.seconds)
        assertIs<LoadState.CadenceProtection>(ride.state.value.loadState)
        assertEquals(TrainerLoad.RoadGrade(0.0), transport.load.value)

        transport.rider.sustainablePowerWatts = 350
        advanceTimeBy(15.seconds)
        assertEquals(target, transport.load.value)
    }

    @Test
    fun `disconnecting on purpose releases the trainer first`() = runTest {
        val connection = launch { trainer.stayConnected() }
        advanceTimeBy(1.seconds)
        trainer.apply(target)
        advanceTimeBy(1.seconds)
        assertEquals(target, transport.load.value)

        connection.cancelAndJoin()

        assertEquals(TrainerLoad.RoadGrade(0.0), transport.load.value)
    }

    @Test
    fun `silent trainer counts as standstill and releases resistance`() = runTest {
        startRide()
        advanceTimeBy(20.seconds)

        transport.sendsTelemetry = false
        advanceTimeBy(6.seconds)
        assertEquals(0.0, trainer.telemetry.value.cadenceRpm)
        assertEquals(TrainerLoad.RoadGrade(0.0), transport.load.value)

        transport.sendsTelemetry = true
        advanceTimeBy(10.seconds)
        assertEquals(target, transport.load.value)
    }

    @Test
    fun `reconnected trainer gets no load before its first telemetry`() = runTest {
        startRide()
        advanceTimeBy(20.seconds)
        transport.isReachable = false
        advanceTimeBy(2.seconds)

        transport.sendsTelemetry = false
        transport.isReachable = true
        advanceTimeBy(10.seconds)

        assertEquals(TrainerLink.CONNECTING, trainer.link.value)
        assertEquals(TrainerLoad.RoadGrade(0.0), transport.load.value)
    }

    @Test
    fun `target power is limited to the range the trainer supports`() = runTest {
        val limitedTransport = SimulatedFtmsTransport(supportedPowerWatts = 50..200)
        val limitedTrainer = FtmsTrainer(limitedTransport)
        backgroundScope.launch { limitedTrainer.stayConnected() }
        advanceTimeBy(1.seconds)

        limitedTrainer.apply(target)
        advanceTimeBy(1.seconds)

        assertEquals(TrainerLoad.TargetPower(200), limitedTransport.load.value)
    }

    private fun TestScope.startRide(): WorkoutRide {
        val workout = Workout("steady", listOf(WorkoutStep(10.minutes, StepTarget.FtpPercent(100.0))))
        val ride = WorkoutRide(trainer, workout, ftpWatts = 250, timeSource = testTimeSource)
        backgroundScope.launch { trainer.stayConnected() }
        backgroundScope.launch { ride.run() }
        return ride
    }
}
