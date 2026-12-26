package io.github.tobiwan88.velopace.domain

import java.time.LocalDate
import kotlin.time.Duration

/** What the app may be allowed to read from Health Connect. */
enum class HealthAccess { EXERCISE, SLEEP, RESTING_HEART_RATE }

data class TimeSpan(val startMs: Long, val endMs: Long) {
    /** The others together take up more than half of this time. Nobody does two things at once. */
    fun isMostlyCoveredBy(others: List<TimeSpan>): Boolean {
        var covered = 0L
        var countedUntil = startMs
        others.sortedBy { it.startMs }.forEach {
            val end = minOf(it.endMs, endMs)
            covered += (end - maxOf(it.startMs, countedUntil)).coerceAtLeast(0)
            countedUntil = maxOf(countedUntil, end)
        }
        return 2 * covered > endMs - startMs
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
    /**
     * Leaves out the rides recorded or imported here, and the same activity from a second app. Rides are
     * kept first and gentle activities last.
     */
    fun withoutDuplicates(ownRides: List<TimeSpan>): HealthData {
        val kept = mutableListOf<Activity>()
        val order = compareByDescending<Activity> { it.isRide }.thenBy { it.isGentle }.thenByDescending { it.millis }
        activities.sortedWith(order).forEach { activity ->
            if (!activity.span.isMostlyCoveredBy(ownRides + kept.map { it.span })) kept += activity
        }
        return copy(activities = kept)
    }
}

fun restingRate(today: LocalDate, daily: Map<LocalDate, Int>): RestingHeartRate? {
    val latest = daily.keys.maxOrNull()?.takeIf { it >= today.minusDays(1) } ?: return null
    val before = daily.filterKeys { it < latest }.values.sorted()
    if (before.size < 7) return null
    val usual = (before[before.size / 2] + before[(before.size - 1) / 2]) / 2
    return RestingHeartRate(daily.getValue(latest), usual)
}
