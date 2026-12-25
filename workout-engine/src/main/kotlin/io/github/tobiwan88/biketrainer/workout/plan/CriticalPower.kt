package io.github.tobiwan88.biketrainer.workout.plan

import io.github.tobiwan88.biketrainer.domain.RiderSettings
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.DurationUnit

/**
 * The two-parameter model of best power: [watts] that can be held for long, plus [reserveJoules] that
 * can be spent above it. It only means something for all-out efforts, which the data cannot prove, so
 * a fit that does not look like them is refused.
 */
data class CriticalPower(val watts: Int, val reserveJoules: Int) {
    companion object {
        /** Effort lengths the model is used for. */
        val WINDOWS = listOf(2.minutes, 5.minutes, 10.minutes, 20.minutes)

        private const val FEWEST_EFFORTS = 3
        private val PLAUSIBLE_RESERVE_JOULES = 5_000.0..40_000.0
        private const val LARGEST_MISS = 0.03

        fun fit(bestWatts: Map<Duration, Int>): CriticalPower? {
            val efforts = WINDOWS.mapNotNull { window -> bestWatts[window]?.let { window.toDouble(DurationUnit.SECONDS) to it } }
            if (efforts.size < FEWEST_EFFORTS) return null
            // A straight line through the work done over each length: its slope is the critical power.
            val meanSeconds = efforts.map { it.first }.average()
            val meanJoules = efforts.map { it.first * it.second }.average()
            val power = efforts.sumOf { (seconds, watts) -> (seconds - meanSeconds) * (seconds * watts - meanJoules) } /
                efforts.sumOf { (seconds, _) -> (seconds - meanSeconds) * (seconds - meanSeconds) }
            val reserve = meanJoules - power * meanSeconds
            val fits = efforts.all { (seconds, watts) -> abs(power + reserve / seconds - watts) <= LARGEST_MISS * watts }
            val isPlausible = fits && reserve in PLAUSIBLE_RESERVE_JOULES && power.roundToInt() in RiderSettings.FTP_RANGE_WATTS
            return if (isPlausible) CriticalPower(power.roundToInt(), reserve.roundToInt()) else null
        }
    }
}
