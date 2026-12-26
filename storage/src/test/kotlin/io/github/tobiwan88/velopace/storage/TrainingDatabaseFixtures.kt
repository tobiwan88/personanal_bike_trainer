package io.github.tobiwan88.velopace.storage

import io.github.tobiwan88.velopace.storage.session.SampleEntity
import io.github.tobiwan88.velopace.storage.session.SessionEntity
import io.github.tobiwan88.velopace.storage.workout.StoredWorkout
import io.github.tobiwan88.velopace.storage.workout.observeWorkouts
import kotlinx.coroutines.flow.first

internal suspend fun TrainingDatabase.stored(workoutId: Long): StoredWorkout =
    workouts().observeWorkouts().first().single { it.id == workoutId }

internal fun session(workoutId: Long? = null) =
    SessionEntity(title = "Ride", startedAtMs = 0, workoutId = workoutId, ftpWatts = 250, weightKg = 75.0)

internal fun sample(sessionId: Long) = SampleEntity(sessionId, 1_000, 200, 200, 90.0, 140, 30.0, 8.3, null)
