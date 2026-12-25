package io.github.tobiwan88.biketrainer.domain

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** Time only counts while the rider pedals, so it starts with the first stroke. */
data class RideClock(
    val ridden: Duration = Duration.ZERO,
    val isPaused: Boolean = false,
    val linkOutage: Duration = Duration.ZERO,
    val standstill: Duration = STANDSTILL_GRACE,
) {
    /** The pedals have not turned for a while. Unlike a pause, this ends with the next stroke. */
    val isStandingStill: Boolean get() = standstill >= STANDSTILL_GRACE

    val isHalted: Boolean get() = isPaused || isStandingStill

    val timeUntilOutagePause: Duration get() = (LINK_OUTAGE_GRACE - linkOutage).coerceAtLeast(Duration.ZERO)

    fun advance(elapsed: Duration, linkReady: Boolean, isPedaling: Boolean): RideClock {
        val next = copy(
            linkOutage = if (linkReady) Duration.ZERO else linkOutage + elapsed,
            standstill = when {
                !linkReady -> standstill
                isPedaling -> Duration.ZERO
                else -> standstill + elapsed
            },
        )
        return when {
            next.linkOutage > LINK_OUTAGE_GRACE -> next.copy(isPaused = true)
            next.isHalted -> next
            else -> next.copy(ridden = ridden + elapsed)
        }
    }

    companion object {
        val LINK_OUTAGE_GRACE = 20.seconds
        val STANDSTILL_GRACE = 3.seconds
    }
}
