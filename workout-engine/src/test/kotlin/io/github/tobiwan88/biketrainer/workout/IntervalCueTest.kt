package io.github.tobiwan88.biketrainer.workout

import io.github.tobiwan88.biketrainer.domain.StepTarget
import io.github.tobiwan88.biketrainer.domain.Workout
import io.github.tobiwan88.biketrainer.domain.WorkoutStep
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest

class IntervalCueTest {
    private val start = WorkoutPlayback(
        Workout("two steps", List(2) { WorkoutStep(10.seconds, StepTarget.FtpPercent(100.0)) }),
    )

    @Test
    fun `counts three seconds down to every change and to the finish`() = runTest {
        val ticks = generateSequence(start) { it.ride(500.milliseconds) }.take(41).toList()

        val cues = ticks.zipWithNext().mapNotNull { (before, after) ->
            cueBetween(before, after)?.let { after.position.inWholeMilliseconds to it }
        }

        assertEquals(
            listOf(7_000L, 8_000L, 9_000L).map { it to IntervalCue.COUNTDOWN } +
                (10_000L to IntervalCue.CHANGE) +
                listOf(17_000L, 18_000L, 19_000L).map { it to IntervalCue.COUNTDOWN } +
                (20_000L to IntervalCue.CHANGE),
            cues,
        )
        assertEquals(cues.map { it.second }, ticks.asFlow().intervalCues().toList())
    }

    @Test
    fun `uneven ticks sound each second once`() {
        val ticks = generateSequence(start) { it.ride(530.milliseconds) }.take(20).toList()

        val cues = ticks.zipWithNext().mapNotNull { (before, after) -> cueBetween(before, after) }

        assertEquals(List(3) { IntervalCue.COUNTDOWN } + IntervalCue.CHANGE, cues)
    }

    @Test
    fun `a paused or standing clock is silent`() {
        val nearTheEnd = start.ride(7.seconds)
        val paused = nearTheEnd.pause()

        assertNull(cueBetween(paused, paused.ride(1.seconds)))
        assertNull(cueBetween(nearTheEnd, nearTheEnd.adjustIntensity(5)))
    }

    @Test
    fun `skipping a step announces the change`() {
        assertEquals(IntervalCue.CHANGE, cueBetween(start.ride(1.seconds), start.ride(1.seconds).skipStep()))
    }

    private fun WorkoutPlayback.ride(time: Duration) = advance(time, linkReady = true, isPedaling = true)
}
