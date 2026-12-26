package io.github.tobiwan88.velopace.domain

import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** What the history needs to know about a finished ride, so that it need not read every sample again. */
data class RideStats(
    val ridingTime: Duration,
    val hardSeconds: Int,
    /** Highest average power over each of [BEST_EFFORT_WINDOWS] the ride was long enough for. */
    val bestWatts: Map<Duration, Int>,
    /** Power from start to end in a few slices, as percent of FTP. Empty without a power meter. */
    val profile: List<Int>,
) {
    companion object {
        val BEST_EFFORT_WINDOWS: List<Duration> =
            listOf(5.seconds, 15.seconds, 30.seconds, 1.minutes, 2.minutes, 5.minutes, 10.minutes, 20.minutes, 30.minutes, 1.hours)

        private const val PROFILE_SLICES = 48
        private const val HIGHEST_PROFILE_PERCENT = 255

        /** Expects one sample per second of riding. */
        fun of(samples: List<RideSample>, ftpWatts: Int): RideStats {
            val hasPower = samples.any { it.powerWatts != null }
            return RideStats(
                ridingTime = samples.zipWithNext { previous, next -> next.ridingTimeSince(previous) }
                    .fold(Duration.ZERO, Duration::plus),
                hardSeconds = samples.count { (it.powerWatts ?: 0) >= ftpWatts * PastRide.HARD_FTP_SHARE },
                bestWatts = bestWatts(samples),
                profile = if (hasPower) profile(samples, ftpWatts) else emptyList(),
            )
        }

        /**
         * Highest average power over each of [BEST_EFFORT_WINDOWS]. Pauses count as no power, so an effort
         * cannot be stitched together from both sides of a rest. Expects one sample per second of riding.
         */
        fun bestWatts(samples: List<RideSample>): Map<Duration, Int> {
            val power = samples.powerWithoutSpikes()
            val totals = ArrayList<Long>(samples.size + 1)
            totals += 0L
            samples.forEachIndexed { index, sample ->
                val gap = if (index == 0) 0 else sample.recordedAtMs - samples[index - 1].recordedAtMs
                if (gap > PAUSE_GAP.inWholeMilliseconds) {
                    val pausedSeconds = (gap / 1000.0).roundToLong() - 1
                    repeat(minOf(pausedSeconds, BEST_EFFORT_WINDOWS.last().inWholeSeconds).toInt()) { totals += totals.last() }
                }
                totals += totals.last() + power[index]
            }
            return BEST_EFFORT_WINDOWS.mapNotNull { window ->
                val length = window.inWholeSeconds.toInt()
                if (length >= totals.size) return@mapNotNull null
                val most = (length until totals.size).maxOf { totals[it] - totals[it - length] }
                val watts = (most.toDouble() / length).roundToInt()
                if (watts > 0) window to watts else null
            }.toMap()
        }

        private fun profile(samples: List<RideSample>, ftpWatts: Int): List<Int> {
            val slices = minOf(PROFILE_SLICES, samples.size)
            return List(slices) { slice ->
                val part = samples.subList(samples.size * slice / slices, samples.size * (slice + 1) / slices)
                val percent = part.sumOf { it.powerWatts ?: 0 } * 100.0 / part.size / ftpWatts
                percent.roundToInt().coerceIn(0, HIGHEST_PROFILE_PERCENT)
            }
        }
    }
}
