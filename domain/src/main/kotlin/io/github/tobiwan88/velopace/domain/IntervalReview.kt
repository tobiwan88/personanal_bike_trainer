package io.github.tobiwan88.velopace.domain

import kotlin.math.roundToInt

data class IntervalReview(
    val step: Int,
    val targetWatts: Int?,
    val actualWatts: Int?,
    val skipped: Boolean,
    val heartRateBpm: Int? = null,
    val cadenceRpm: Int? = null,
)

data class PreviousWorkout(val id: Long, val startedAtMs: Long, val ftpWatts: Int, val effort: Int?)

data class WorkoutComparison(val previous: PreviousWorkout, val intervals: List<IntervalReview>)

fun intervalReviews(samples: List<RideSample>, events: List<RideEvent>): List<IntervalReview> {
    val starts = events.filter { it.type == RideEventType.STEP_STARTED && it.step != null }
    val skipped = events.filter { it.type == RideEventType.STEP_SKIPPED }.mapTo(mutableSetOf()) { it.step }
    var cursor = 0
    return starts.mapIndexed { index, start ->
        val end = starts.getOrNull(index + 1)?.recordedAtMs ?: Long.MAX_VALUE
        while (cursor < samples.size && samples[cursor].recordedAtMs < start.recordedAtMs) cursor++
        val first = cursor
        while (cursor < samples.size && samples[cursor].recordedAtMs < end) cursor++
        val interval = samples.subList(first, cursor)
        IntervalReview(
            requireNotNull(start.step),
            interval.mapNotNull { it.targetPowerWatts }.mean(),
            interval.mapNotNull { it.powerWatts }.mean(),
            start.step in skipped,
            interval.mapNotNull { it.heartRateBpm }.mean(),
            interval.mapNotNull { it.cadenceRpm }.filter { it > 0 }.takeIf { it.isNotEmpty() }?.average()?.roundToInt(),
        )
    }
}

private fun List<Int>.mean() = if (isEmpty()) null else average().roundToInt()
