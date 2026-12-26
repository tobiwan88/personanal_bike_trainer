package io.github.tobiwan88.velopace.home

import io.github.tobiwan88.velopace.storage.workout.WorkoutDao
import io.github.tobiwan88.velopace.storage.workout.add
import io.github.tobiwan88.velopace.storage.workout.update
import io.github.tobiwan88.velopace.workout.toWorkout
import kotlinx.coroutines.Job

/** Stores what the editor holds. A double tap on save does not store a new workout twice. */
class WorkoutSaver(
    private val workouts: WorkoutDao,
    private val launch: (suspend () -> Unit) -> Job,
) {
    private var saving: Job? = null

    fun save(editor: HomeDestination.Editor, saved: (HomeDestination.WorkoutPreparation) -> Unit) {
        if (saving?.isActive == true) return
        saving = launch {
            val workout = editor.blocks.toWorkout(editor.name.trim())
            val id = editor.id?.also { workouts.update(it, workout) }
                ?: workouts.add(workout, System.currentTimeMillis())
            saved(HomeDestination.WorkoutPreparation(id, workout, origin = HomeDestination.Workouts))
        }
    }
}
