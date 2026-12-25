package io.github.tobiwan88.biketrainer.domain

import java.time.LocalDate
import kotlin.time.Duration

/** What the app may be allowed to read from Health Connect. */
enum class HealthAccess { EXERCISE, SLEEP, RESTING_HEART_RATE }

data class TimeSpan(val startMs: Long, val endMs: Long) {
    /** They share more than half of the shorter one's time. Nobody does two things at once. */
    fun isSameAs(other: TimeSpan): Boolean {
        val shared = minOf(endMs, other.endMs) - maxOf(startMs, other.startMs)
        return 2 * shared > minOf(endMs - startMs, other.endMs - other.startMs)
    }
}

/** An exercise another app recorded. [isGentle] for walks, yoga and the like. */
data class Activity(
    val day: LocalDate,
    val span: TimeSpan,
    val isRide: Boolean,
    val isGentle: Boolean = false,
) {
    val millis: Long get() = span.endMs - span.startMs
}

/** [usualBpm] is what the rider's earlier days had. */
data class RestingHeartRate(val bpm: Int, val usualBpm: Int)

/** What Health Connect knows. Any part may be missing, which changes nothing. */
data class HealthData(
    val activities: List<Activity> = emptyList(),
    val lastNightSleep: Duration? = null,
    val restingHeartRate: RestingHeartRate? = null,
) {
    /** Leaves out the rides recorded or imported here, and the same activity from a second app. */
    fun withoutDuplicates(ownRides: List<TimeSpan>): HealthData {
        val kept = mutableListOf<Activity>()
        activities.sortedWith(compareByDescending<Activity> { it.isRide }.thenByDescending { it.millis })
            .forEach { activity ->
                val known = ownRides + kept.map { it.span }
                if (known.none(activity.span::isSameAs)) kept += activity
            }
        return copy(activities = kept)
    }
}
