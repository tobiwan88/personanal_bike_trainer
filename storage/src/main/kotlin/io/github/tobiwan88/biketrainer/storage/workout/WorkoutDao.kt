package io.github.tobiwan88.biketrainer.storage.workout

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkoutDao {
    @Insert
    suspend fun insert(workout: WorkoutEntity): Long

    @Insert
    suspend fun insertSteps(steps: List<WorkoutStepEntity>)

    @Transaction
    suspend fun insertWithSteps(workout: WorkoutEntity, steps: List<WorkoutStepEntity>): Long {
        val workoutId = insert(workout)
        insertSteps(steps.map { it.copy(workoutId = workoutId) })
        return workoutId
    }

    @Query("UPDATE workouts SET name = :name WHERE id = :workoutId")
    suspend fun rename(workoutId: Long, name: String)

    @Query("DELETE FROM workout_steps WHERE workout_id = :workoutId")
    suspend fun deleteSteps(workoutId: Long)

    @Transaction
    suspend fun replace(workoutId: Long, name: String, steps: List<WorkoutStepEntity>) {
        rename(workoutId, name)
        deleteSteps(workoutId)
        insertSteps(steps.map { it.copy(workoutId = workoutId) })
    }

    @Query("SELECT * FROM workouts ORDER BY name")
    fun observeAll(): Flow<List<WorkoutEntity>>

    @Query("SELECT * FROM workouts WHERE id = :workoutId")
    suspend fun find(workoutId: Long): WorkoutEntity?

    @Query("SELECT * FROM workout_steps WHERE workout_id = :workoutId ORDER BY step_index")
    suspend fun steps(workoutId: Long): List<WorkoutStepEntity>

    @Query("DELETE FROM workouts WHERE id = :workoutId")
    suspend fun delete(workoutId: Long)
}
