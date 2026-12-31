package io.github.tobiwan88.velopace.storage.plan

import androidx.room3.ColumnInfo
import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Upsert
import androidx.room3.migration.AutoMigrationSpec
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import io.github.tobiwan88.velopace.domain.TrainingGoal
import io.github.tobiwan88.velopace.domain.TrainingPlan
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** The one running plan. Its weeks are derived from the training settings it started with and the rides. */
@Entity(tableName = "training_plan")
data class TrainingPlanEntity(
    @PrimaryKey val id: Int = SINGLE_ROW_ID,
    @ColumnInfo("start_day") val startDay: Long,
    val weeks: Int,
    @ColumnInfo(defaultValue = "FTP") val goal: String,
    @ColumnInfo("rides_per_week", defaultValue = "3") val ridesPerWeek: Int,
    @ColumnInfo("minutes_per_ride", defaultValue = "45") val minutesPerRide: Int,
) {
    companion object {
        const val SINGLE_ROW_ID = 1
    }
}

@Entity(tableName = "training_calendar")
data class CalendarEntity(
    @PrimaryKey val id: Int = 1,
    val monday: Int?,
    val tuesday: Int?,
    val wednesday: Int?,
    val thursday: Int?,
    val friday: Int?,
    val saturday: Int?,
    val sunday: Int?,
    val overrideDay: Long?,
    val overrideMinutes: Int?,
    val eventDay: Long?,
    val focus: String?,
    val route: String?,
    val distanceKm: Int?,
    val ascentMeters: Int?,
)

@Dao
interface TrainingPlanDao {
    @Query("SELECT * FROM training_calendar WHERE id = 1")
    fun observeCalendar(): Flow<CalendarEntity?>

    @Upsert
    suspend fun saveCalendar(calendar: CalendarEntity)

    @Query("SELECT * FROM training_plan")
    fun observe(): Flow<TrainingPlanEntity?>

    @Upsert
    suspend fun save(plan: TrainingPlanEntity)

    @Query("DELETE FROM training_plan")
    suspend fun delete()
}

fun TrainingPlanDao.observePlan(): Flow<TrainingPlan?> = observe().map { row ->
    row?.let {
        TrainingPlan(
            LocalDate.ofEpochDay(it.startDay),
            it.weeks,
            TrainingGoal.valueOf(it.goal),
            it.ridesPerWeek,
            it.minutesPerRide,
        )
    }
}

suspend fun TrainingPlanDao.savePlan(plan: TrainingPlan) = save(
    TrainingPlanEntity(
        startDay = plan.start.toEpochDay(),
        weeks = plan.weeks,
        goal = plan.goal.name,
        ridesPerWeek = plan.ridesPerWeek,
        minutesPerRide = plan.minutesPerRide,
    ),
)

/**
 * A plan from before it kept its settings takes the current ones. Ride stats from before the current
 * limit for hard power are dropped, so that they are computed again.
 */
class CompletePlanAndStats : AutoMigrationSpec {
    override suspend fun onPostMigrate(connection: SQLiteConnection) {
        connection.execSQL(
            "UPDATE training_plan SET (goal, rides_per_week, minutes_per_ride) = " +
                "(SELECT goal, rides_per_week, minutes_per_ride FROM rider_settings) " +
                "WHERE EXISTS (SELECT 1 FROM rider_settings)",
        )
        connection.execSQL("DELETE FROM best_efforts")
        connection.execSQL("DELETE FROM ride_stats")
    }
}
