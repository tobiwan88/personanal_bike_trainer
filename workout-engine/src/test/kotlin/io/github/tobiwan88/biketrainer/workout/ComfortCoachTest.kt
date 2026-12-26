package io.github.tobiwan88.biketrainer.workout

import io.github.tobiwan88.biketrainer.domain.StepTarget.FtpPercent
import io.github.tobiwan88.biketrainer.domain.Workout
import io.github.tobiwan88.biketrainer.domain.WorkoutStep
import io.github.tobiwan88.biketrainer.workout.ComfortNotice.DRINK
import io.github.tobiwan88.biketrainer.workout.ComfortNotice.FAN
import io.github.tobiwan88.biketrainer.workout.ComfortNotice.HIGH_HEART_RATE
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class ComfortCoachTest {
    @Test
    fun `the fan comes once after five minutes, drinking at every interval`() {
        val coach = ComfortCoach(15.minutes, remindOfFan = true, maxHeartRateBpm = null)

        val shown = coach.ride(1..45 * 60)

        assertEquals(
            listOf(FAN to (300..309), DRINK to (900..909), DRINK to (1800..1809), DRINK to (2700..2700)),
            shown,
        )
    }

    @Test
    fun `reminders that are off stay silent`() {
        val coach = ComfortCoach(drinkEvery = null, remindOfFan = false, maxHeartRateBpm = null)

        assertEquals(emptyList(), coach.ride(1..3600) { 250 })
    }

    @Test
    fun `a reminder waits for a quiet moment and is not repeated to catch up`() {
        val coach = ComfortCoach(10.minutes, remindOfFan = false, maxHeartRateBpm = null)

        val shown = coach.ride(1..1900, isQuiet = { it > 1250 })

        assertEquals(listOf(DRINK to (1251..1260), DRINK to (1800..1809)), shown)
    }

    @Test
    fun `a heart rate staying above 95 percent is noticed, again only after ten minutes`() {
        val coach = ComfortCoach(drinkEvery = null, remindOfFan = false, maxHeartRateBpm = 180)

        val shown = coach.ride(1..900, isQuiet = { false }) { 172 }

        assertEquals(listOf(HIGH_HEART_RATE to (108..122), HIGH_HEART_RATE to (708..722)), shown)
    }

    @Test
    fun `spikes, the threshold itself and no reading are not a high heart rate`() {
        val coach = ComfortCoach(drinkEvery = null, remindOfFan = false, maxHeartRateBpm = 180)

        assertEquals(emptyList(), coach.ride(1..600) { if (it % 120 < 60) 230 else 150 })
        assertEquals(emptyList(), coach.ride(601..900) { 171 })
        assertEquals(emptyList(), coach.ride(901..1200) { null })
    }

    @Test
    fun `after a stop the heart rate has to stay high anew`() {
        val coach = ComfortCoach(drinkEvery = null, remindOfFan = false, maxHeartRateBpm = 180)
        coach.ride(1..100) { 175 }

        coach.interrupt()

        assertEquals(listOf(HIGH_HEART_RATE to (208..222)), coach.ride(101..300) { 175 })
    }

    @Test
    fun `a high heart rate replaces a reminder`() {
        val coach = ComfortCoach(drinkEvery = null, remindOfFan = true, maxHeartRateBpm = 180)

        val shown = coach.ride(1..330) { if (it > 195) 175 else 140 }

        assertEquals(listOf(FAN to (300..302), HIGH_HEART_RATE to (303..317)), shown)
    }

    @Test
    fun `a step is quiet away from its start and its countdown`() {
        val workout = Workout("steady", listOf(WorkoutStep(1.minutes, FtpPercent(90.0))))
        fun isQuietAt(second: Int) = WorkoutPlayback(workout, second.seconds).isQuietMoment

        assertEquals((10..40).toList(), (0..59).filter(::isQuietAt))
    }

    /** What was shown, and in which seconds. */
    private fun ComfortCoach.ride(
        seconds: IntRange,
        isQuiet: (Int) -> Boolean = { true },
        heartRate: (Int) -> Int? = { null },
    ): List<Pair<ComfortNotice, IntRange>> {
        val shown = mutableListOf<Pair<ComfortNotice, IntRange>>()
        for (second in seconds) {
            val notice = nextSecond(second.seconds, heartRate(second), isQuiet(second)) ?: continue
            val last = shown.lastOrNull()
            if (last != null && last.first == notice && last.second.last == second - 1) {
                shown[shown.lastIndex] = notice to (last.second.first..second)
            } else {
                shown += notice to (second..second)
            }
        }
        return shown
    }
}
