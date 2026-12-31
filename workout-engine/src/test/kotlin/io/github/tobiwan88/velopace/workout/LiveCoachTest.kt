package io.github.tobiwan88.velopace.workout

import io.github.tobiwan88.velopace.domain.FtpTest
import io.github.tobiwan88.velopace.domain.StepTarget
import io.github.tobiwan88.velopace.domain.TrainerTelemetry
import io.github.tobiwan88.velopace.domain.Workout
import io.github.tobiwan88.velopace.domain.WorkoutStep
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class LiveCoachTest {
    private val workout = Workout("test", listOf(WorkoutStep(5.minutes, StepTarget.FtpPercent(100.0))))
    private val riding = WorkoutRideState(WorkoutPlayback(workout), 200)

    private fun WorkoutRideState.ride(
        seconds: Int,
        power: Int? = 160,
        load: LoadState = LoadState.PowerHold(200),
        cadence: Double = if (load is LoadState.CadenceProtection) 40.0 else 85.0,
    ): WorkoutRideState = (1..seconds).fold(this) { previous, _ ->
        val telemetry = TrainerTelemetry(power, cadence)
        val next = previous.playback.advance(1.seconds, load != LoadState.LinkLost, telemetry.isPedaling)
        val coach = previous.coach.observe(previous, next, load, telemetry, 1.seconds)
        previous.copy(playback = next, loadState = load, coach = coach)
    }

    @Test
    fun `only confirmation changes intensity and an answer is final`() {
        val ask = riding.ride(20)
        assertEquals(EaseReason.POWER, ask.coach.reason)
        assertEquals(100, ask.playback.intensityPercent)
        val accepted = ask.answerCoach(true).answerCoach(true)
        assertEquals(95, accepted.playback.intensityPercent)
        assertNull(accepted.ride(40).coach.reason)
        val declined = ask.answerCoach(false)
        assertEquals(100, declined.playback.intensityPercent)
        assertNull(declined.ride(40).coach.reason)
        assertEquals(100, ask.ride(30).answerCoach(true).playback.intensityPercent)
    }

    @Test
    fun `a stale offer cannot be accepted after power disappears or pedalling stops`() {
        val ask = riding.ride(20)
        assertEquals(EaseReason.POWER, ask.coach.reason)
        listOf(ask.ride(1, power = null), ask.ride(1, cadence = 0.0)).forEach {
            assertNull(it.coach.reason)
            assertEquals(100, it.answerCoach(true).playback.intensityPercent)
        }
    }

    @Test
    fun `two separate cadence releases prompt only after recovery`() {
        val first = riding.ride(10, load = LoadState.CadenceProtection()).ride(5, 200)
        assertNull(first.coach.reason)
        val second = first.ride(3, load = LoadState.CadenceProtection())
        assertNull(second.coach.reason)
        assertEquals(EaseReason.CADENCE, second.ride(1, 200).coach.reason)
    }

    @Test
    fun `ignore outages missing readings tests and easy rides`() {
        assertNull(riding.ride(19).ride(1, load = LoadState.LinkLost).ride(19).coach.reason)
        assertNull(riding.ride(19).ride(5, power = null).ride(19).coach.reason)
        assertNull(riding.copy(testEffort = FtpTestEffort.of(FtpTest.RAMP)).ride(30).coach.reason)
        assertNull(riding.copy(playback = riding.playback.adjustIntensity(-30)).ride(30, 80).coach.reason)
    }
}
