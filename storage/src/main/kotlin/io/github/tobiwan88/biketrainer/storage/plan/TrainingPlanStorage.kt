package io.github.tobiwan88.biketrainer.storage.plan

import androidx.room3.ColumnInfo
import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Upsert
import io.github.tobiwan88.biketrainer.domain.TrainingPlan
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** The one running plan. Its weeks are derived from the settings and rides. */
@Entity(tableName = "training_plan")
data class TrainingPlanEntity(
    @PrimaryKey val id: Int = SINGLE_ROW_ID,
    @ColumnInfo("start_day") val startDay: Long,
    val weeks: Int,
) {
    companion object {
        const val SINGLE_ROW_ID = 1
    }
}

@Dao
interface TrainingPlanDao {
    @Query("SELECT * FROM training_plan")
    fun observe(): Flow<TrainingPlanEntity?>

    @Upsert
    suspend fun save(plan: TrainingPlanEntity)

    @Query("DELETE FROM training_plan")
    suspend fun delete()
}

fun TrainingPlanDao.observePlan(): Flow<TrainingPlan?> = observe().map { row ->
    row?.let { TrainingPlan(LocalDate.ofEpochDay(it.startDay), it.weeks) }
}

suspend fun TrainingPlanDao.savePlan(plan: TrainingPlan) =
    save(TrainingPlanEntity(startDay = plan.start.toEpochDay(), weeks = plan.weeks))
