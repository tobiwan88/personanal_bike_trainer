package io.github.tobiwan88.biketrainer.workout

import io.github.tobiwan88.biketrainer.domain.FtpTest
import io.github.tobiwan88.biketrainer.workout.plan.WorkoutCatalogue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.minutes

class WorkoutBlockTest {
    @Test
    fun `every built-in workout survives the editor unchanged`() {
        val builtIn = WorkoutCatalogue.workouts.map { it.workout } + FtpTest.entries.map(WorkoutCatalogue::ftpTest)

        builtIn.forEach { assertEquals(it, it.toBlocks().toWorkout(it.name), it.name) }
    }

    @Test
    fun `repeated efforts become one block`() {
        val blocks = listOf(
            NewBlock.ramp(8.minutes, 45.0, 70.0),
            NewBlock.intervals(4, 4.minutes, 110.0, 3.minutes, 50.0),
            NewBlock.steady(5.minutes, 50.0),
        )

        assertEquals(blocks, blocks.toWorkout("test").toBlocks())
    }
}
