package io.github.tobiwan88.velopace.workout

import io.github.tobiwan88.velopace.domain.Workout
import io.github.tobiwan88.velopace.domain.WorkoutStep

/** [steps] ridden [times] times in a row. */
data class RepeatedSteps(val steps: List<WorkoutStep>, val times: Int)

/**
 * The workout as its preview lists it: one or two steps that directly repeat show once. Pairs go first,
 * so four equal steps show as two of them twice. The editor groups differently, see [toBlocks].
 */
fun Workout.foldRepeats(): List<RepeatedSteps> {
    val folded = mutableListOf<RepeatedSteps>()
    var start = 0
    while (start < steps.size) {
        val pairs = timesInARow(start, length = 2)
        val length = if (pairs > 1) 2 else 1
        val times = if (pairs > 1) pairs else timesInARow(start, length = 1)
        folded += RepeatedSteps(steps.subList(start, start + length), times)
        start += length * times
    }
    return folded
}

/** How often the [length] steps from [start] follow one another, at least once. */
private fun Workout.timesInARow(start: Int, length: Int): Int {
    var times = 1
    var next = start + length
    while (next + length <= steps.size && (0 until length).all { steps[next + it] == steps[start + it] }) {
        times++
        next += length
    }
    return times
}
