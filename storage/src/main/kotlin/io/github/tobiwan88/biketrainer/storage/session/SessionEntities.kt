package io.github.tobiwan88.biketrainer.storage.session

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey
import io.github.tobiwan88.biketrainer.storage.route.RouteEntity
import io.github.tobiwan88.biketrainer.storage.workout.WorkoutEntity

@Entity(
    tableName = "sessions",
    foreignKeys = [
        ForeignKey(WorkoutEntity::class, ["id"], ["workout_id"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(RouteEntity::class, ["id"], ["route_id"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("workout_id"), Index("route_id"), Index("started_at_ms")],
)
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    @ColumnInfo("started_at_ms") val startedAtMs: Long,
    /** Null while recording, or after the app was killed mid-ride. */
    @ColumnInfo("ended_at_ms") val endedAtMs: Long? = null,
    @ColumnInfo("workout_id") val workoutId: Long? = null,
    @ColumnInfo("route_id") val routeId: Long? = null,
    @ColumnInfo("ftp_watts") val ftpWatts: Int,
    @ColumnInfo("weight_kg") val weightKg: Double,
    /** How hard the ride felt, 1 to 10. */
    val effort: Int? = null,
    /** Name of the FTP test this ride was. */
    @ColumnInfo("ftp_test") val ftpTest: String? = null,
    /** Read from a file, not recorded by this app. */
    @ColumnInfo(defaultValue = "0") val imported: Boolean = false,
    /** Ridden on the simulated trainer, so it is no training. */
    @ColumnInfo(defaultValue = "0") val simulated: Boolean = false,
)

@Entity(
    tableName = "samples",
    primaryKeys = ["session_id", "recorded_at_ms"],
    foreignKeys = [
        ForeignKey(SessionEntity::class, ["id"], ["session_id"], onDelete = ForeignKey.CASCADE),
    ],
)
data class SampleEntity(
    @ColumnInfo("session_id") val sessionId: Long,
    @ColumnInfo("recorded_at_ms") val recordedAtMs: Long,
    @ColumnInfo("power_watts") val powerWatts: Int?,
    @ColumnInfo("target_power_watts") val targetPowerWatts: Int?,
    @ColumnInfo("cadence_rpm") val cadenceRpm: Double?,
    @ColumnInfo("heart_rate_bpm") val heartRateBpm: Int?,
    @ColumnInfo("speed_kph") val speedKph: Double?,
    @ColumnInfo("distance_meters") val distanceMeters: Double?,
    @ColumnInfo("grade_percent") val gradePercent: Double?,
)

/** [RideStats][io.github.tobiwan88.biketrainer.domain.RideStats] of a finished ride, derived from its samples. */
@Entity(
    tableName = "ride_stats",
    foreignKeys = [
        ForeignKey(SessionEntity::class, ["id"], ["session_id"], onDelete = ForeignKey.CASCADE),
    ],
)
data class RideStatsEntity(
    @PrimaryKey @ColumnInfo("session_id") val sessionId: Long,
    @ColumnInfo("riding_ms") val ridingMs: Long,
    @ColumnInfo("hard_seconds") val hardSeconds: Int,
    /** One byte of percent of FTP per slice of the ride. */
    val profile: ByteArray,
)

@Entity(
    tableName = "best_efforts",
    primaryKeys = ["session_id", "seconds"],
    foreignKeys = [
        ForeignKey(SessionEntity::class, ["id"], ["session_id"], onDelete = ForeignKey.CASCADE),
    ],
)
data class BestEffortEntity(
    @ColumnInfo("session_id") val sessionId: Long,
    val seconds: Int,
    val watts: Int,
)

/** [WorkoutOutcome][io.github.tobiwan88.biketrainer.domain.WorkoutOutcome] of a workout ridden in this app. */
@Entity(
    tableName = "workout_outcomes",
    foreignKeys = [
        ForeignKey(SessionEntity::class, ["id"], ["session_id"], onDelete = ForeignKey.CASCADE),
    ],
)
data class WorkoutOutcomeEntity(
    @PrimaryKey @ColumnInfo("session_id") val sessionId: Long,
    @ColumnInfo("start_intensity_percent") val startIntensityPercent: Int,
    @ColumnInfo("hard_planned_ms") val hardPlannedMs: Long,
    @ColumnInfo("hard_ridden_ms") val hardRiddenMs: Long,
    @ColumnInfo("hard_erg_off_ms") val hardErgOffMs: Long,
    @ColumnInfo("intensity_drop_percent") val intensityDropPercent: Int,
)
