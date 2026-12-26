package io.github.tobiwan88.velopace.storage.workout

import io.github.tobiwan88.velopace.domain.StepTarget
import io.github.tobiwan88.velopace.domain.Workout
import io.github.tobiwan88.velopace.domain.WorkoutStep
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

suspend fun WorkoutDao.add(workout: Workout, importedAtMs: Long): Long =
    insertWithSteps(WorkoutEntity(name = workout.name, importedAtMs = importedAtMs), workout.stepEntities())

suspend fun WorkoutDao.update(workoutId: Long, workout: Workout) =
    replace(workoutId, workout.name, workout.stepEntities())

private fun Workout.stepEntities(): List<WorkoutStepEntity> = steps.mapIndexed { index, step ->
    val target = step.target as? StepTarget.FtpPercent
    WorkoutStepEntity(
        workoutId = 0,
        stepIndex = index,
        durationMs = step.duration.inWholeMilliseconds,
        startFtpPercent = target?.start,
        endFtpPercent = target?.end,
    )
}

data class StoredWorkout(val id: Long, val folder: String?, val workout: Workout)

/** The rider's workouts, ordered by name. */
fun WorkoutDao.observeWorkouts(): Flow<List<StoredWorkout>> = observeSteps().map { rows ->
    rows.groupBy { it.step.workoutId }.map { (id, steps) ->
        val first = steps.first()
        val workout = Workout(first.name, steps.map { WorkoutStep(it.step.durationMs.milliseconds, it.step.target()) })
        StoredWorkout(id, first.folder, workout)
    }
}

private fun WorkoutStepEntity.target(): StepTarget =
    if (startFtpPercent != null && endFtpPercent != null) {
        StepTarget.FtpPercent(startFtpPercent, endFtpPercent)
    } else {
        StepTarget.FreeRide
    }
