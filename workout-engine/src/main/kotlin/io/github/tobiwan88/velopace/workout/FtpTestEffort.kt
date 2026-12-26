package io.github.tobiwan88.velopace.workout

import io.github.tobiwan88.velopace.domain.FtpTest
import io.github.tobiwan88.velopace.domain.PAUSE_GAP
import io.github.tobiwan88.velopace.workout.plan.WorkoutCatalogue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/**
 * Whether the all-out part of an FTP test, from [start] to [end] of its workout, was ridden as an estimate
 * needs it: [needed] of it from its start, without a pause, a stop or a skip, and [metNeeded] of that with
 * the target held or met.
 */
data class FtpTestEffort(
    val start: Duration,
    val end: Duration,
    val needed: Duration,
    val metNeeded: Duration = Duration.ZERO,
    val ridden: Duration = Duration.ZERO,
    private val met: Duration = Duration.ZERO,
    private val standing: Duration = Duration.ZERO,
    private val isSpoiled: Boolean = false,
    /** The rider stopped after riding enough, so nothing from then on belongs to the effort. */
    val isOver: Boolean = false,
) {
    val isCompleted: Boolean get() = !isSpoiled && ridden >= needed && met >= metNeeded

    /** [playback] is as it is [elapsed] after it was at [from]. [isMet] is whether the target was held or met. */
    fun record(from: Duration, playback: WorkoutPlayback, elapsed: Duration, isMet: Boolean): FtpTestEffort {
        if (isOver) return this
        val inEffort = (minOf(playback.position, end) - maxOf(from, start)).coerceAtLeast(Duration.ZERO)
        val total = ridden + inEffort
        val standing = if (playback.clock.isHalted) standing + elapsed else Duration.ZERO
        // Once enough is ridden, stopping is how a ramp ends.
        val isUnderway = total.isPositive() && total < needed
        val isStopped = playback.isPaused || standing > PAUSE_GAP
        val stillNeeded = (needed - ridden).coerceAtLeast(Duration.ZERO)
        return copy(
            ridden = total,
            met = if (isMet) met + minOf(inEffort, stillNeeded) else met,
            standing = standing,
            isSpoiled = isSpoiled || isUnderway && isStopped,
            isOver = total >= needed && standing > PAUSE_GAP,
        )
    }

    /** [playback] is as it was before its step was skipped. */
    fun skip(playback: WorkoutPlayback): FtpTestEffort {
        val skipsEffort = !isOver && playback.position < end && playback.workout.stepEnds[playback.stepIndex] > start
        return if (skipsEffort) copy(isSpoiled = true) else this
    }

    companion object {
        /** Eight steps, up to 94 % of the FTP, so that a ramp given up early says nothing. */
        private val RAMP_NEEDED = 8.minutes

        /** Most of them, so that spinning gently through the steps says nothing either. */
        private val RAMP_MET_NEEDED = 6.minutes

        fun of(test: FtpTest): FtpTestEffort {
            val stepEnds = WorkoutCatalogue.ftpTest(test).stepEnds
            return when (test) {
                // Everything after the warm-up.
                FtpTest.RAMP -> FtpTestEffort(stepEnds.first(), stepEnds.last(), RAMP_NEEDED, RAMP_MET_NEEDED)
                // The free ride block.
                FtpTest.TWENTY_MINUTES -> FtpTestEffort(stepEnds[2], stepEnds[3], stepEnds[3] - stepEnds[2])
            }
        }
    }
}
