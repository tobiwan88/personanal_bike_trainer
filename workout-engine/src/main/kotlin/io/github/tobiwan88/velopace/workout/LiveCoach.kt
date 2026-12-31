package io.github.tobiwan88.velopace.workout

import io.github.tobiwan88.velopace.domain.PastRide
import io.github.tobiwan88.velopace.domain.TrainerTelemetry
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

enum class EaseReason { POWER, CADENCE }

/**
 * One optional adjustment per workout. Only count steady, hard riding. Two releases of the
 * trainer in one interval or sustained power below target warrant asking, never an automatic cut.
 */
data class LiveCoach(
    val reason: EaseReason? = null,
    private val shortfall: Duration = Duration.ZERO,
    private val releases: Int = 0,
    private val expires: Duration? = null,
    private val done: Boolean = false,
) {
    internal fun interrupt() = if (done || reason != null) LiveCoach(done = true) else LiveCoach()

    internal fun observe(
        before: WorkoutRideState,
        next: WorkoutPlayback,
        load: LoadState,
        telemetry: TrainerTelemetry,
        elapsed: Duration,
    ): LiveCoach {
        if (done || before.testEffort != null) return this
        if (next.clock.isHalted || load == LoadState.LinkLost || next.stepIndex != before.playback.stepIndex ||
            next.isFinished || elapsed > 2.seconds
        ) {
            return interrupt()
        }
        val watts = next.targetWatts(before.ftpWatts) ?: return interrupt()
        if (watts < before.ftpWatts * PastRide.HARD_FTP_SHARE || next.intensityPercent < MIN_START) return interrupt()
        if (expires != null) {
            val missingPower = reason == EaseReason.POWER && telemetry.powerWatts == null
            return if (next.position >= expires || missingPower || !telemetry.isPedaling) interrupt() else this
        }

        return measure(before.loadState, next, load, telemetry, elapsed, watts)
    }

    private fun measure(
        previous: LoadState,
        next: WorkoutPlayback,
        load: LoadState,
        telemetry: TrainerTelemetry,
        elapsed: Duration,
        watts: Int,
    ): LiveCoach {
        val released = load is LoadState.CadenceProtection && previous !is LoadState.CadenceProtection
        val count = if (released && telemetry.isPedaling) releases + 1 else releases
        val steady = load is LoadState.PowerHold || load is LoadState.Direct
        val low = steady && telemetry.isPedaling && (telemetry.powerWatts ?: 0) in 1..(watts * 0.9).toInt()
        val below = if (low) shortfall + elapsed else Duration.ZERO
        val suggestion = when {
            !steady || next.stepRemaining < 10.seconds -> null
            count >= 2 -> EaseReason.CADENCE
            below >= 20.seconds -> EaseReason.POWER
            else -> null
        }
        return LiveCoach(suggestion, below, count, suggestion?.let { next.position + 30.seconds })
    }

    companion object {
        const val REDUCTION = 5
        private val MIN_START = WorkoutPlayback.INTENSITY_RANGE_PERCENT.first + REDUCTION
    }
}

internal fun WorkoutRideState.answerCoach(accept: Boolean): WorkoutRideState {
    if (coach.reason == null) return this
    val adjusted = if (accept) playback.adjustIntensity(-LiveCoach.REDUCTION) else playback
    return copy(playback = adjusted, coach = coach.interrupt())
}
