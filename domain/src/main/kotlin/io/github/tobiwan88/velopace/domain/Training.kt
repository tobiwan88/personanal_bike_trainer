package io.github.tobiwan88.velopace.domain

import java.time.LocalDate
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

enum class TrainingGoal { FTP, FITNESS }

/** How the rider says they feel today. */
enum class Condition { GOOD, TIRED, ILL }

/** A finished ride, reduced to what decides the next suggestion. */
data class PastRide(
    val day: LocalDate,
    val hardSeconds: Int,
    val effort: Int? = null,
    val title: String = "",
    val isFtpTest: Boolean = false,
    /** A workout of which too much of the hard part was left out. */
    val missedHardWork: Boolean = false,
) {
    /** Measured power alone, which is what moves a plan up. */
    val hasHardPower: Boolean get() = hardSeconds >= HARD_SECONDS

    /** For the safety rules. A ramp test is all-out, however short its hard part. */
    val isHard: Boolean get() = hasHardPower || isFtpTest || (effort ?: 0) >= HARD_EFFORT

    companion object {
        /** Power from this share of FTP counts as hard. Just below sweet spot, so that it counts. */
        const val HARD_FTP_SHARE = 0.88
        const val HARD_SECONDS = 8 * 60

        /** Anything shorter is a try-out, not training. */
        val SHORTEST_TRAINING = 10.minutes

        /** On the 1 to 10 scale of perceived effort. */
        private const val HARD_EFFORT = 7
    }
}

/** [share] of the best average power over [window] estimates the FTP. */
enum class FtpTest(val window: Duration, val share: Double) {
    RAMP(1.minutes, 0.75),
    TWENTY_MINUTES(20.minutes, 0.95),
    ;

    /**
     * Only says something about a test whose effort was completed, which the ride alone can tell.
     * Expects one sample per second of riding.
     */
    fun estimateWatts(samples: List<RideSample>): Int? = estimateWatts(RideStats.bestWatts(samples))

    /** The same from the best efforts kept of a ride. */
    fun estimateWatts(bestWatts: Map<Duration, Int>): Int? =
        bestWatts[window]?.let { (it * share).roundToInt() }?.takeIf { it in RiderSettings.FTP_RANGE_WATTS }
}
