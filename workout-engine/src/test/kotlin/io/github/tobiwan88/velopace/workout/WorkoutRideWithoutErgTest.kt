package io.github.tobiwan88.velopace.workout

import io.github.tobiwan88.velopace.domain.FtpTest
import io.github.tobiwan88.velopace.domain.StepTarget
import io.github.tobiwan88.velopace.domain.Trainer
import io.github.tobiwan88.velopace.domain.TrainerCapabilities
import io.github.tobiwan88.velopace.domain.TrainerLink
import io.github.tobiwan88.velopace.domain.TrainerLoad
import io.github.tobiwan88.velopace.domain.TrainerTelemetry
import io.github.tobiwan88.velopace.domain.Workout
import io.github.tobiwan88.velopace.domain.isHard
import io.github.tobiwan88.velopace.workout.plan.WorkoutCatalogue
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.testTimeSource

@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutRideWithoutErgTest {
    /** Only measures power, so the rider holds the targets by hand. */
    private class PowerMeter : Trainer {
        override val link = MutableStateFlow(TrainerLink.READY)
        override val telemetry = MutableStateFlow(TrainerTelemetry())
        override val capabilities = MutableStateFlow(TrainerCapabilities(targetPower = false))

        override fun apply(load: TrainerLoad) = Unit

        override suspend fun stayConnected(): Nothing = awaitCancellation()
    }

    private val trainer = PowerMeter()

    /** [power] is what the rider pedals, asked twice a second with the target of the moment. */
    private fun TestScope.ride(
        workout: Workout,
        ftpWatts: Int,
        ftpTest: FtpTest? = null,
        power: (targetWatts: Int, secondsIntoStep: Double, reading: Int) -> Double,
    ): WorkoutRide {
        val ride = WorkoutRide(trainer, workout, ftpWatts, timeSource = testTimeSource, ftpTest = ftpTest)
        backgroundScope.launch {
            var reading = 0
            while (true) {
                val playback = ride.state.value.playback
                val target = playback.targetWatts(ftpWatts) ?: 0
                val secondsIntoStep = (playback.step.duration - playback.stepRemaining).inWholeMilliseconds / 1000.0
                val watts = power(target, secondsIntoStep, reading++).roundToInt()
                trainer.telemetry.value = TrainerTelemetry(powerWatts = watts, cadenceRpm = 90.0)
                delay(500.milliseconds)
            }
        }
        backgroundScope.launch { ride.run() }
        return ride
    }

    private val shortIntervals = WorkoutCatalogue.workouts.map { it.workout }.single { it.name == "30/15 × 2 sets" }

    @Test
    fun `short intervals paced by hand count as ridden`() = runTest {
        var before = 150.0
        val ride = ride(shortIntervals, ftpWatts = 250) { target, secondsIntoStep, reading ->
            // It takes a few seconds to get there, and power then swings by a fifth around the target.
            val reached = (secondsIntoStep / 4).coerceAtMost(1.0)
            if (secondsIntoStep >= 4) before = target.toDouble()
            (before + (target - before) * reached) * if (reading % 3 == 0) 0.8 else 1.1
        }

        advanceTimeBy(shortIntervals.duration + 1.seconds)

        val outcome = ride.state.value.outcome
        assertTrue(outcome.hardRidden >= outcome.hardPlanned * 0.95, "Ridden: ${outcome.hardRidden} of ${outcome.hardPlanned}")
    }

    @Test
    fun `clearly under-ridden intervals do not count`() = runTest {
        val ride = ride(shortIntervals, ftpWatts = 250) { target, _, reading ->
            target * 0.7 * if (reading % 3 == 0) 0.8 else 1.1
        }

        advanceTimeBy(shortIntervals.duration + 1.seconds)

        val outcome = ride.state.value.outcome
        val hardSteps = shortIntervals.steps.count { it.target.isHard }
        assertTrue(outcome.hardRidden <= 5.seconds * hardSteps + 5.seconds, "Ridden: ${outcome.hardRidden}")
    }

    private val ramp = WorkoutCatalogue.ftpTest(FtpTest.RAMP)

    @Test
    fun `spinning gently through a ramp does not complete it`() = runTest {
        val ride = ride(ramp, ftpWatts = 200, FtpTest.RAMP) { _, _, _ -> 110.0 }

        advanceTimeBy(20.minutes)

        assertFalse(requireNotNull(ride.state.value.testEffort).isCompleted)
    }

    @Test
    fun `a ramp whose targets were held for eight minutes is completed`() = runTest {
        val ride = ride(ramp, ftpWatts = 200, FtpTest.RAMP) { target, _, _ -> minOf(target, 190).toDouble() }

        advanceTimeBy(14.minutes)

        assertTrue(requireNotNull(ride.state.value.testEffort).isCompleted)
    }
}
