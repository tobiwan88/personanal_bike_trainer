package io.github.tobiwan88.biketrainer.workout.plan

import io.github.tobiwan88.biketrainer.domain.HealthData
import io.github.tobiwan88.biketrainer.workout.plan.WorkoutKind.ENDURANCE
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/**
 * Rules of thumb over what Health Connect knows, not medical advice. Each one names a suggestion for
 * today; it only counts if it is easier than the one made without Health Connect.
 */
object HealthRules {
    /** Longer than this, and not gentle, it counts like a hard ride: how hard it was is not known. */
    val LONG_ACTIVITY = 60.minutes

    /** Shorter rides, such as the way to work, do not count in the week. */
    val OUTSIDE_RIDE = 30.minutes

    val SHORT_SLEEP = 6.hours
    const val RAISED_HEART_RATE_BPM = 7

    fun outsideRideDays(health: HealthData): List<LocalDate> =
        health.activities.filter { it.isRide && it.millis >= OUTSIDE_RIDE.inWholeMilliseconds }.map { it.day }

    private fun longActivityDays(health: HealthData): List<LocalDate> =
        health.activities.filter { !it.isGentle && it.millis >= LONG_ACTIVITY.inWholeMilliseconds }.map { it.day }

    /** [hardRideDays] are those of the rides known here. */
    internal fun suggestions(health: HealthData, hardRideDays: List<LocalDate>, today: LocalDate): List<Suggestion> {
        fun daysAgo(day: LocalDate) = ChronoUnit.DAYS.between(day, today)
        val long = longActivityDays(health)
        val hardThisWeek = (hardRideDays + long).count { daysAgo(it) in 0L..6L }
        val sleep = health.lastNightSleep
        val heartRate = health.restingHeartRate
        return listOfNotNull(
            Suggestion(null, Reason.EXERCISED_TODAY).takeIf { today in long || today in outsideRideDays(health) },
            Suggestion(ENDURANCE, Reason.AFTER_LONG_ACTIVITY).takeIf { long.any { daysAgo(it) == 1L } },
            Suggestion(ENDURANCE, Reason.ACTIVE_ENOUGH)
                .takeIf { long.isNotEmpty() && hardThisWeek >= TrainingAdvisor.MAX_HARD_PER_WEEK },
            Suggestion(ENDURANCE, Reason.SHORT_SLEEP).takeIf { sleep != null && sleep < SHORT_SLEEP },
            Suggestion(ENDURANCE, Reason.RAISED_HEART_RATE)
                .takeIf { heartRate != null && heartRate.bpm - heartRate.usualBpm >= RAISED_HEART_RATE_BPM },
        )
    }
}
