package io.github.tobiwan88.velopace.workout

import io.github.tobiwan88.velopace.domain.StepTarget
import io.github.tobiwan88.velopace.domain.Workout
import io.github.tobiwan88.velopace.domain.WorkoutStep
import kotlin.time.Duration

/** A workout as a rider thinks of it, rather than step by step. */
sealed interface WorkoutBlock {
    val steps: List<WorkoutStep>

    data class Single(val step: WorkoutStep) : WorkoutBlock {
        override val steps: List<WorkoutStep> get() = listOf(step)
    }

    /** [times] efforts with a rest between them, none after the last. */
    data class Intervals(val times: Int, val work: WorkoutStep, val rest: WorkoutStep) : WorkoutBlock {
        init {
            require(times >= 2) { "Intervals need at least two efforts" }
        }

        override val steps: List<WorkoutStep>
            get() = List(times) { if (it < times - 1) listOf(work, rest) else listOf(work) }.flatten()
    }
}

fun List<WorkoutBlock>.toWorkout(name: String): Workout = Workout(name, flatMap { it.steps })

/**
 * The workout as the editor shows it, so that a change applies to every effort at once: an effort and an
 * easier rest that repeat are [WorkoutBlock.Intervals], all else stays single steps. The preview groups
 * differently, see [foldRepeats].
 */
fun Workout.toBlocks(): List<WorkoutBlock> {
    val blocks = mutableListOf<WorkoutBlock>()
    var index = 0
    while (index < steps.size) {
        val intervals = intervalsAt(index)
        val block = intervals ?: WorkoutBlock.Single(steps[index])
        blocks += block
        index += block.steps.size
    }
    return blocks
}

private fun Workout.intervalsAt(start: Int): WorkoutBlock.Intervals? {
    val work = steps[start]
    val rest = steps.getOrNull(start + 1)?.takeIf { it != work && it.isEasierThan(work) } ?: return null
    var times = 1
    while (steps.getOrNull(start + 2 * times - 1) == rest && steps.getOrNull(start + 2 * times) == work) times++
    return if (times >= 2) WorkoutBlock.Intervals(times, work, rest) else null
}

private fun WorkoutStep.isEasierThan(other: WorkoutStep): Boolean {
    val mine = target as? StepTarget.FtpPercent
    val theirs = other.target as? StepTarget.FtpPercent
    return mine != null && theirs != null && mine.start < theirs.start
}

/** Sensible starting points for a new block. */
object NewBlock {
    fun steady(duration: Duration, percent: Double) =
        WorkoutBlock.Single(WorkoutStep(duration, StepTarget.FtpPercent(percent)))

    fun ramp(duration: Duration, from: Double, to: Double) =
        WorkoutBlock.Single(WorkoutStep(duration, StepTarget.FtpPercent(from, to)))

    fun free(duration: Duration) = WorkoutBlock.Single(WorkoutStep(duration, StepTarget.FreeRide))

    fun intervals(times: Int, work: Duration, workPercent: Double, rest: Duration, restPercent: Double) =
        WorkoutBlock.Intervals(
            times,
            WorkoutStep(work, StepTarget.FtpPercent(workPercent)),
            WorkoutStep(rest, StepTarget.FtpPercent(restPercent)),
        )
}
