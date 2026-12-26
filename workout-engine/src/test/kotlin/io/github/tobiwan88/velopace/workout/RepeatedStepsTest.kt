package io.github.tobiwan88.velopace.workout

import io.github.tobiwan88.velopace.domain.StepTarget
import io.github.tobiwan88.velopace.domain.Workout
import io.github.tobiwan88.velopace.domain.WorkoutStep
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.minutes

class RepeatedStepsTest {
    private val warmup = WorkoutStep(10.minutes, StepTarget.FtpPercent(50.0))
    private val hard = WorkoutStep(4.minutes, StepTarget.FtpPercent(110.0))
    private val easy = WorkoutStep(3.minutes, StepTarget.FtpPercent(50.0))

    private fun folded(vararg steps: WorkoutStep) = Workout("test", steps.toList()).foldRepeats()

    private fun once(step: WorkoutStep) = RepeatedSteps(listOf(step), 1)

    @Test
    fun `interval pairs and equal steps fold into one`() {
        assertEquals(
            listOf(once(warmup), RepeatedSteps(listOf(hard, easy), 3), RepeatedSteps(listOf(warmup), 2)),
            folded(warmup, hard, easy, hard, easy, hard, easy, warmup, warmup),
        )
    }

    @Test
    fun `a pair that does not come round again stays apart`() {
        assertEquals(listOf(once(hard), once(easy), once(hard)), folded(hard, easy, hard))
        assertEquals(listOf(once(warmup)), folded(warmup))
    }

    @Test
    fun `pairs go before single steps`() {
        assertEquals(listOf(RepeatedSteps(listOf(hard), 3)), folded(hard, hard, hard))
        assertEquals(listOf(RepeatedSteps(listOf(hard, hard), 2)), folded(hard, hard, hard, hard))
        assertEquals(listOf(RepeatedSteps(listOf(hard, hard), 2), once(hard)), folded(hard, hard, hard, hard, hard))
    }

    @Test
    fun `the preview folds any pair, the editor only an effort with an easier rest`() {
        val workout = Workout("test", listOf(easy, hard, easy, hard, easy))

        assertEquals(listOf(RepeatedSteps(listOf(easy, hard), 2), once(easy)), workout.foldRepeats())
        assertEquals(
            listOf(WorkoutBlock.Single(easy), WorkoutBlock.Intervals(2, hard, easy), WorkoutBlock.Single(easy)),
            workout.toBlocks(),
        )
    }
}
