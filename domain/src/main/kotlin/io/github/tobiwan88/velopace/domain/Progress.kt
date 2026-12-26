package io.github.tobiwan88.velopace.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlin.time.Duration

/** The week starting on [monday]. */
data class TrainingWeek(val monday: LocalDate, val ridingTime: Duration) {
    companion object {
        /**
         * Every week up to this one, oldest first and without gaps. It reaches back to the first ride,
         * and at least [atLeast] weeks.
         */
        fun upTo(today: LocalDate, rides: List<Pair<LocalDate, Duration>>, atLeast: Int): List<TrainingWeek> {
            val times = rides.groupingBy { it.first.monday() }
                .fold(Duration.ZERO) { total, ride -> total + ride.second }
            val last = today.monday()
            val oldest = last.minusWeeks(atLeast - 1L)
            val first = minOf(oldest, times.keys.minOrNull() ?: oldest)
            return List(ChronoUnit.WEEKS.between(first, last).toInt() + 1) {
                val monday = first.plusWeeks(it.toLong())
                TrainingWeek(monday, times[monday] ?: Duration.ZERO)
            }
        }

        private fun LocalDate.monday() = with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    }
}

/** Whether this day is one of the last [weeks] weeks up to [today], counted in days. */
fun LocalDate.isInLastWeeks(weeks: Int, today: LocalDate): Boolean = this > today.minusWeeks(weeks.toLong())

/** From [day] on the rider trained with [ftpWatts]. */
data class FtpChange(val day: LocalDate, val ftpWatts: Int)
