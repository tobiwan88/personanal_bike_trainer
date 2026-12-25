package io.github.tobiwan88.biketrainer.workout

import io.github.tobiwan88.biketrainer.domain.StepTarget
import io.github.tobiwan88.biketrainer.domain.TrainerLoad
import io.github.tobiwan88.biketrainer.domain.Workout
import io.github.tobiwan88.biketrainer.domain.WorkoutStep
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

data class WorkoutPlayback(
    val workout: Workout,
    val position: Duration = Duration.ZERO,
    val intensityPercent: Int = 100,
    val isPaused: Boolean = false,
    val linkOutage: Duration = Duration.ZERO,
) {
    val isFinished: Boolean get() = position >= workout.duration
    val stepIndex: Int get() = workout.stepEnds.indexOfFirst { position < it }.takeIf { it >= 0 } ?: workout.steps.lastIndex
    val step: WorkoutStep get() = workout.steps[stepIndex]
    val stepRemaining: Duration get() = workout.stepEnds[stepIndex] - position

    fun advance(elapsed: Duration, linkReady: Boolean): WorkoutPlayback {
        val outage = if (linkReady) Duration.ZERO else linkOutage + elapsed
        return when {
            isPaused || isFinished -> copy(linkOutage = outage)
            outage > LINK_OUTAGE_GRACE -> copy(linkOutage = outage, isPaused = true)
            else -> copy(linkOutage = outage, position = (position + elapsed).coerceAtMost(workout.duration))
        }
    }

    fun pause() = copy(isPaused = true)

    fun resume() = copy(isPaused = false)

    fun skipStep() = copy(position = workout.stepEnds[stepIndex])

    fun adjustIntensity(deltaPercent: Int) =
        copy(intensityPercent = (intensityPercent + deltaPercent).coerceIn(INTENSITY_RANGE_PERCENT))

    fun targetLoad(ftpWatts: Int): TrainerLoad {
        if (isPaused || isFinished) return TrainerLoad.Free
        return when (val target = step.target) {
            StepTarget.FreeRide -> TrainerLoad.Free
            is StepTarget.FtpPercent -> {
                val stepProgress = 1 - stepRemaining / step.duration
                val ftpPercent = target.start + (target.end - target.start) * stepProgress
                TrainerLoad.TargetPower((ftpWatts * ftpPercent / 100 * intensityPercent / 100).roundToInt())
            }
        }
    }

    companion object {
        val LINK_OUTAGE_GRACE = 20.seconds
        val INTENSITY_RANGE_PERCENT = 50..150
    }
}
