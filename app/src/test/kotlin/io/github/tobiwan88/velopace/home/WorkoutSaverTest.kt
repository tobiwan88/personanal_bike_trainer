package io.github.tobiwan88.velopace.home

import io.github.tobiwan88.velopace.VeloPaceApplication
import io.github.tobiwan88.velopace.domain.StepTarget
import io.github.tobiwan88.velopace.domain.WorkoutStep
import io.github.tobiwan88.velopace.storage.workout.observeWorkouts
import io.github.tobiwan88.velopace.workout.WorkoutBlock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WorkoutSaverTest {
    private val app = RuntimeEnvironment.getApplication() as VeloPaceApplication

    @Test
    fun `a double tap stores a new workout once`() = runBlocking {
        val tapsDone = CompletableDeferred<Unit>()
        val saved = mutableListOf<HomeDestination.WorkoutPreparation>()
        var saving = launch { }
        val saver = WorkoutSaver(app.database.workouts()) { action ->
            launch {
                tapsDone.await()
                action()
            }.also { saving = it }
        }
        val blocks = listOf(WorkoutBlock.Single(WorkoutStep(5.minutes, StepTarget.FtpPercent(60.0))))
        val editor = HomeDestination.Editor(null, " Openers ", blocks, HomeDestination.Workouts)

        saver.save(editor, saved::add)
        saver.save(editor, saved::add)
        tapsDone.complete(Unit)
        saving.join()

        assertEquals(listOf("Openers"), app.database.workouts().observeWorkouts().first().map { it.workout.name })
        assertEquals(1, saved.size)
    }
}
