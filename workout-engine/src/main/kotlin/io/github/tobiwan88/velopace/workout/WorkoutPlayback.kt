package io.github.tobiwan88.velopace.workout

import io.github.tobiwan88.velopace.domain.RideClock
import io.github.tobiwan88.velopace.domain.StepTarget
import io.github.tobiwan88.velopace.domain.TrainerLoad
import io.github.tobiwan88.velopace.domain.Workout
import io.github.tobiwan88.velopace.domain.WorkoutStep
import kotlin.math.roundToInt
import kotlin.time.Duration

data class Repetition(val number: Int, val total: Int)

data class WorkoutPlayback(
    val workout: Workout,
    val position: Duration = Duration.ZERO,
    val intensityPercent: Int = 100,
    val clock: RideClock = RideClock(),
) {
    val isPaused: Boolean get() = clock.isPaused
    val isFinished: Boolean get() = position >= workout.duration
    val stepIndex: Int get() = workout.stepEnds.indexOfFirst { position < it }.takeIf { it >= 0 } ?: workout.steps.lastIndex
    val step: WorkoutStep get() = workout.steps[stepIndex]
    val stepRemaining: Duration get() = workout.stepEnds[stepIndex] - position

    /** Which of its identical steps this is, or null for a step that occurs once. */
    val repetition: Repetition?
        get() {
            val alike = workout.steps.indices.filter { workout.steps[it] == step }
            return if (alike.size > 1) Repetition(alike.indexOf(stepIndex) + 1, alike.size) else null
        }

    fun advance(elapsed: Duration, linkReady: Boolean, isPedaling: Boolean): WorkoutPlayback {
        val nextClock = clock.advance(elapsed, linkReady, isPedaling)
        val nextPosition = position + (nextClock.ridden - clock.ridden)
        return copy(clock = nextClock, position = nextPosition.coerceAtMost(workout.duration))
    }

    fun pause() = copy(clock = clock.copy(isPaused = true))

    fun resume() = copy(clock = clock.copy(isPaused = false))

    fun skipStep() = copy(position = workout.stepEnds[stepIndex])

    fun adjustIntensity(deltaPercent: Int) =
        copy(intensityPercent = (intensityPercent + deltaPercent).coerceIn(INTENSITY_RANGE_PERCENT))

    fun targetLoad(ftpWatts: Int): TrainerLoad {
        if (clock.isHalted || isFinished) return TrainerLoad.Free
        return targetWatts(ftpWatts)?.let(TrainerLoad::TargetPower) ?: TrainerLoad.Free
    }

    /** What the step asks for at this position, whether or not the rider is riding. Null in a free ride step. */
    fun targetWatts(ftpWatts: Int): Int? {
        val target = step.target as? StepTarget.FtpPercent ?: return null
        val stepProgress = 1 - stepRemaining / step.duration
        val ftpPercent = target.start + (target.end - target.start) * stepProgress
        return (ftpWatts * ftpPercent / 100 * intensityPercent / 100).roundToInt()
    }

    companion object {
        val INTENSITY_RANGE_PERCENT = 50..150
    }
}
