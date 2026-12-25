package io.github.tobiwan88.biketrainer.domain

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

data class RideClock(
    val ridden: Duration = Duration.ZERO,
    val isPaused: Boolean = false,
    val linkOutage: Duration = Duration.ZERO,
) {
    fun advance(elapsed: Duration, linkReady: Boolean): RideClock {
        val outage = if (linkReady) Duration.ZERO else linkOutage + elapsed
        return when {
            isPaused -> copy(linkOutage = outage)
            outage > LINK_OUTAGE_GRACE -> copy(linkOutage = outage, isPaused = true)
            else -> copy(linkOutage = outage, ridden = ridden + elapsed)
        }
    }

    val timeUntilOutagePause: Duration get() = (LINK_OUTAGE_GRACE - linkOutage).coerceAtLeast(Duration.ZERO)

    companion object {
        val LINK_OUTAGE_GRACE = 20.seconds
    }
}
