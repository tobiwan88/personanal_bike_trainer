package io.github.tobiwan88.velopace.ui

import io.github.tobiwan88.velopace.domain.StepTarget
import io.github.tobiwan88.velopace.domain.Workout
import io.github.tobiwan88.velopace.domain.WorkoutStep
import io.github.tobiwan88.velopace.ui.detail.RepeatedBlock
import io.github.tobiwan88.velopace.ui.detail.repeatedBlocks
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.minutes

class RepeatedBlocksTest {
    private val warmup = WorkoutStep(10.minutes, StepTarget.FtpPercent(50.0))
    private val hard = WorkoutStep(4.minutes, StepTarget.FtpPercent(110.0))
    private val easy = WorkoutStep(3.minutes, StepTarget.FtpPercent(50.0))

    @Test
    fun `interval pairs and equal steps fold into one block`() {
        val workout = Workout("test", listOf(warmup, hard, easy, hard, easy, hard, easy, warmup, warmup))

        assertEquals(
            listOf(RepeatedBlock(listOf(warmup), 1), RepeatedBlock(listOf(hard, easy), 3), RepeatedBlock(listOf(warmup), 2)),
            workout.repeatedBlocks(),
        )
    }
}
