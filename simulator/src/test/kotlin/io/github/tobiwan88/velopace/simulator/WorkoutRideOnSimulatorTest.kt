package io.github.tobiwan88.velopace.simulator

import io.github.tobiwan88.velopace.domain.FtpTest
import io.github.tobiwan88.velopace.domain.StepTarget
import io.github.tobiwan88.velopace.domain.TrainerLink
import io.github.tobiwan88.velopace.domain.TrainerLoad
import io.github.tobiwan88.velopace.domain.Workout
import io.github.tobiwan88.velopace.domain.WorkoutStep
import io.github.tobiwan88.velopace.ftms.FtmsTrainer
import io.github.tobiwan88.velopace.workout.LoadState
import io.github.tobiwan88.velopace.workout.WorkoutRide
import io.github.tobiwan88.velopace.workout.plan.WorkoutCatalogue
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit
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
    private val steady = Workout("steady", listOf(WorkoutStep(10.minutes, StepTarget.FtpPercent(100.0))))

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
    fun `without simulation mode a workout holds targets and releases to the lightest one`() = runTest {
        val transport = SimulatedFtmsTransport(hasSimulationMode = false)
        val trainer = FtmsTrainer(transport)
        val ride = WorkoutRide(trainer, steady, ftpWatts = 250, timeSource = testTimeSource)
        backgroundScope.launch { trainer.stayConnected() }
        backgroundScope.launch { ride.run() }
        advanceTimeBy(20.seconds)
        assertEquals(target, transport.load.value)

        ride.pause()
        advanceTimeBy(2.seconds)

        assertEquals(TrainerLoad.TargetPower(0), transport.load.value)
    }

    @Test
    fun `without ERG the plan runs on but an easy spin does not count as the target`() = runTest {
        val transport = SimulatedFtmsTransport(hasTargetPower = false)
        val trainer = FtmsTrainer(transport)
        val ride = WorkoutRide(trainer, steady, ftpWatts = 250, timeSource = testTimeSource)
        backgroundScope.launch { trainer.stayConnected() }
        backgroundScope.launch { ride.run() }
        advanceTimeBy(2.minutes)

        assertFalse(trainer.capabilities.value.targetPower)
        assertEquals(TrainerLoad.RoadGrade(0.0), transport.load.value)
        assertTrue(ride.state.value.playback.position > 1.minutes)
        // Only the moment until the first target was refused counts.
        assertTrue(ride.state.value.outcome.hardRidden < 2.seconds)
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

    @Test
    fun `ERG off releases at once and stays off across steps`() = runTest {
        val ride = startRide(WorkoutStep(1.minutes, StepTarget.FtpPercent(100.0)), WorkoutStep(1.minutes, StepTarget.FtpPercent(50.0)))
        advanceTimeBy(20.seconds)

        ride.setErg(false)
        advanceTimeBy(1.seconds)
        assertEquals(TrainerLoad.RoadGrade(0.0), transport.load.value)
        val loads = mutableListOf<TrainerLoad>()
        backgroundScope.launch { transport.load.toList(loads) }
        advanceTimeBy(1.minutes)

        assertEquals(listOf<TrainerLoad>(TrainerLoad.RoadGrade(0.0)), loads)
        assertEquals(1, ride.state.value.playback.stepIndex)
    }

    @Test
    fun `ERG on ramps softly back from what the rider is doing`() = runTest {
        val ride = startRide()
        advanceTimeBy(20.seconds)
        ride.setErg(false)
        advanceTimeBy(10.seconds)
        val loads = mutableListOf<TrainerLoad>()
        backgroundScope.launch { transport.load.toList(loads) }
        val riderWatts = transport.rider.powerWatts

        ride.setErg(true)
        advanceTimeBy(10.seconds)

        val rampWatts = loads.drop(1).map { assertIs<TrainerLoad.TargetPower>(it).watts }
        assertTrue(rampWatts.first() <= riderWatts + 40, "Starts too high: $rampWatts from $riderWatts")
        assertTrue(rampWatts.zipWithNext().all { (a, b) -> b - a in 0..40 }, "Not a soft ramp: $rampWatts")
        assertEquals(target, loads.last())
    }

    @Test
    fun `ERG stays off through a lost link and a pause`() = runTest {
        val ride = startRide()
        advanceTimeBy(20.seconds)
        ride.setErg(false)

        transport.isReachable = false
        advanceTimeBy(40.seconds)
        transport.isReachable = true
        advanceTimeBy(20.seconds)
        assertTrue(ride.state.value.playback.isPaused)
        ride.resume()
        advanceTimeBy(10.seconds)

        assertFalse(ride.state.value.isErgOn)
        assertEquals(TrainerLoad.RoadGrade(0.0), transport.load.value)
    }

    @Test
    fun `cadence protection still releases after ERG was switched back on`() = runTest {
        val ride = startRide()
        advanceTimeBy(20.seconds)
        ride.setErg(false)
        advanceTimeBy(5.seconds)
        transport.rider.sustainablePowerWatts = 200

        ride.setErg(true)
        advanceTimeBy(6.seconds)

        assertIs<LoadState.CadenceProtection>(ride.state.value.loadState)
        assertEquals(TrainerLoad.RoadGrade(0.0), transport.load.value)
    }

    @Test
    fun `a hard part paced by the rider without ERG is no struggle`() = runTest {
        val ride = ridePacedByHand(cadenceRpm = 210.0)

        val outcome = ride.state.value.outcome
        // All but the seconds it takes to get the pedals up to speed.
        assertTrue(outcome.hardRidden > 220.seconds, "${outcome.hardRidden}")
        assertEquals(Duration.ZERO, outcome.hardErgOff)
    }

    @Test
    fun `a hard part ridden far below its target without ERG does not count as ridden`() = runTest {
        val outcome = ridePacedByHand(cadenceRpm = 90.0).state.value.outcome

        assertTrue(outcome.hardRidden < 2.seconds)
        assertEquals(Duration.ZERO, outcome.hardErgOff)
    }

    private fun TestScope.ridePacedByHand(cadenceRpm: Double): WorkoutRide {
        val transport = SimulatedFtmsTransport(SimulatedRider(preferredCadenceRpm = cadenceRpm), hasTargetPower = false)
        val trainer = FtmsTrainer(transport)
        val hard = Workout("hard", listOf(WorkoutStep(4.minutes, StepTarget.FtpPercent(100.0))))
        val ride = WorkoutRide(trainer, hard, ftpWatts = 250, timeSource = testTimeSource)
        backgroundScope.launch { trainer.stayConnected() }
        backgroundScope.launch { ride.run() }
        advanceTimeBy(5.minutes)
        return ride
    }

    @Test
    fun `the outcome holds how the hard part was ridden`() = runTest {
        val ride = startRide(
            WorkoutStep(1.minutes, StepTarget.FtpPercent(50.0)),
            WorkoutStep(4.minutes, StepTarget.FtpPercent(95.0)),
            intensityPercent = 95,
        )
        advanceTimeBy(30.seconds)
        ride.adjustIntensity(-10)
        advanceTimeBy(5.seconds)
        ride.adjustIntensity(10)
        advanceTimeBy(85.seconds)
        ride.adjustIntensity(-5)
        advanceTimeBy(30.seconds)
        ride.setErg(false)
        advanceTimeBy(35.seconds)
        ride.skipStep()
        advanceTimeBy(2.seconds)

        val outcome = ride.state.value.outcome
        assertEquals(95, outcome.startIntensityPercent)
        assertEquals(4.minutes, outcome.hardPlanned)
        // Lowered during the easy step only counts for the hard part while it lasts.
        assertEquals(5, outcome.intensityDropPercent)
        assertEquals(90.0, outcome.hardRidden.toDouble(DurationUnit.SECONDS), absoluteTolerance = 5.0)
        assertEquals(35.0, outcome.hardErgOff.toDouble(DurationUnit.SECONDS), absoluteTolerance = 2.0)
    }

    @Test
    fun `time with the load released does not count as ridden`() = runTest {
        val ride = startRide()
        advanceTimeBy(20.seconds)
        transport.rider.sustainablePowerWatts = 200
        advanceTimeBy(4.seconds)
        assertIs<LoadState.CadenceProtection>(ride.state.value.loadState)
        val released = ride.state.value

        advanceTimeBy(1.seconds)

        assertIs<LoadState.CadenceProtection>(ride.state.value.loadState)
        assertTrue(ride.state.value.playback.position > released.playback.position)
        assertEquals(released.outcome.hardRidden, ride.state.value.outcome.hardRidden)
    }

    @Test
    fun `a ride starts at the chosen intensity`() = runTest {
        val ride = startRide(intensityPercent = 90)

        advanceTimeBy(20.seconds)

        assertEquals(TrainerLoad.TargetPower(225), transport.load.value)
        assertEquals(90, ride.state.value.playback.intensityPercent)
    }

    @Test
    fun `an FTP test ride completes its effort`() = runTest {
        val workout = WorkoutCatalogue.ftpTest(FtpTest.TWENTY_MINUTES)
        val ride = WorkoutRide(trainer, workout, ftpWatts = 250, timeSource = testTimeSource, ftpTest = FtpTest.TWENTY_MINUTES)
        backgroundScope.launch { trainer.stayConnected() }
        backgroundScope.launch { ride.run() }

        advanceTimeBy(49.minutes)
        assertFalse(requireNotNull(ride.state.value.testEffort).isCompleted)
        advanceTimeBy(2.minutes)

        assertTrue(requireNotNull(ride.state.value.testEffort).isCompleted)
    }

    private fun TestScope.startRide(
        vararg steps: WorkoutStep = arrayOf(WorkoutStep(10.minutes, StepTarget.FtpPercent(100.0))),
        intensityPercent: Int = 100,
    ): WorkoutRide {
        val workout = Workout("steady", steps.toList())
        val ride = WorkoutRide(
            trainer,
            workout,
            ftpWatts = 250,
            timeSource = testTimeSource,
            intensityPercent = intensityPercent,
        )
        backgroundScope.launch { trainer.stayConnected() }
        backgroundScope.launch { ride.run() }
        return ride
    }
}
