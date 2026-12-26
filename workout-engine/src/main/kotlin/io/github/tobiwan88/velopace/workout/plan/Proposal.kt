package io.github.tobiwan88.velopace.workout.plan

import io.github.tobiwan88.velopace.domain.FtpTest
import io.github.tobiwan88.velopace.domain.ProposalKind
import io.github.tobiwan88.velopace.domain.RideRecord
import kotlin.time.Duration

/** A change the rider may accept, with what it is based on. */
sealed interface Proposal {
    val kind: ProposalKind

    data class EaseBackIn(val daysWithoutRide: Int, val percent: Int) : Proposal {
        override val kind: ProposalKind get() = ProposalKind.EASE_BACK_IN
    }

    /**
     * [rides] are the hard workouts that were a struggle, or easy. With [restartsComeback] only the easing
     * back in starts over at [toPercent], and the chosen intensity stays.
     */
    data class Intensity(
        override val kind: ProposalKind,
        val fromPercent: Int,
        val toPercent: Int,
        val rides: List<RideRecord>,
        val restartsComeback: Boolean = false,
    ) : Proposal

    /** Accepting takes workouts that start at [endsIntensityPercent] back to 100 % of their targets. */
    data class Ftp(
        override val kind: ProposalKind,
        val fromWatts: Int,
        val toWatts: Int,
        val basis: FtpBasis,
        val endsIntensityPercent: Int? = null,
    ) : Proposal
}

data class Effort(val length: Duration, val watts: Int, val ride: RideRecord)

sealed interface FtpBasis {
    data class Test(val test: FtpTest, val bestWatts: Int, val estimateWatts: Int, val ride: RideRecord) : FtpBasis

    /** [criticalPower] is null if the estimate is from the best 20 minutes. */
    data class Efforts(val efforts: List<Effort>, val criticalPower: CriticalPower?, val estimateWatts: Int) : FtpBasis

    /** Hard workouts that stayed a struggle at the lowest intensity [atPercent]. */
    data class Struggles(val rides: List<RideRecord>, val atPercent: Int) : FtpBasis
}
