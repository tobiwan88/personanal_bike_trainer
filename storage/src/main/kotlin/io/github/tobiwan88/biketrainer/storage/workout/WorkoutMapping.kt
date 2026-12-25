package io.github.tobiwan88.biketrainer.storage.workout

import io.github.tobiwan88.biketrainer.domain.StepTarget
import io.github.tobiwan88.biketrainer.domain.Workout
import io.github.tobiwan88.biketrainer.domain.WorkoutStep
import kotlin.time.Duration.Companion.milliseconds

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

suspend fun WorkoutDao.load(workoutId: Long): Workout? = find(workoutId)?.let { workout ->
    Workout(workout.name, steps(workoutId).map { WorkoutStep(it.durationMs.milliseconds, it.target()) })
}

private fun WorkoutStepEntity.target(): StepTarget =
    if (startFtpPercent != null && endFtpPercent != null) {
        StepTarget.FtpPercent(startFtpPercent, endFtpPercent)
    } else {
        StepTarget.FreeRide
    }
