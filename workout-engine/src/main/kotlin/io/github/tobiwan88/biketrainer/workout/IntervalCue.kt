package io.github.tobiwan88.biketrainer.workout

import kotlin.math.ceil
import kotlin.time.Duration
import kotlin.time.DurationUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** What the rider should hear: the last seconds of a step, the change itself, a reminder or notice. */
enum class IntervalCue { COUNTDOWN, CHANGE, NOTICE }

private const val COUNTDOWN_SECONDS = 3

/** The cues of a ride, ending after the one for the finish. */
fun Flow<WorkoutPlayback>.intervalCues(): Flow<IntervalCue> = flow {
    var previous: WorkoutPlayback? = null
    collect { current ->
        previous?.let { cueBetween(it, current) }?.let { emit(it) }
        previous = current
    }
}

/** A paused or halted clock stands still, so it is silent. */
fun cueBetween(before: WorkoutPlayback, after: WorkoutPlayback): IntervalCue? {
    if (after.position <= before.position) return null
    if (after.stepIndex != before.stepIndex || after.isFinished) return IntervalCue.CHANGE
    val secondsLeft = after.stepRemaining.startedSeconds()
    val isNextSecond = secondsLeft < before.stepRemaining.startedSeconds()
    return IntervalCue.COUNTDOWN.takeIf { isNextSecond && secondsLeft <= COUNTDOWN_SECONDS }
}

private fun Duration.startedSeconds() = ceil(toDouble(DurationUnit.SECONDS)).toInt()
