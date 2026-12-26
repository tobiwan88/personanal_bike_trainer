package io.github.tobiwan88.velopace.storage.workout

import androidx.room3.ColumnInfo
import androidx.room3.Embedded
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.PrimaryKey

@Entity(tableName = "workouts")
data class WorkoutEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @ColumnInfo("imported_at_ms") val importedAtMs: Long,
    /** A folder exists as long as a workout is in it. */
    val folder: String? = null,
)

@Entity(
    tableName = "workout_steps",
    primaryKeys = ["workout_id", "step_index"],
    foreignKeys = [
        ForeignKey(WorkoutEntity::class, ["id"], ["workout_id"], onDelete = ForeignKey.CASCADE),
    ],
)
data class WorkoutStepEntity(
    @ColumnInfo("workout_id") val workoutId: Long,
    @ColumnInfo("step_index") val stepIndex: Int,
    @ColumnInfo("duration_ms") val durationMs: Long,
    /** Both FTP columns are null for a free-ride step. */
    @ColumnInfo("start_ftp_percent") val startFtpPercent: Double?,
    @ColumnInfo("end_ftp_percent") val endFtpPercent: Double?,
)

/** A step together with what its workout is called and filed under. */
data class NamedStepRow(
    val name: String,
    val folder: String?,
    @Embedded val step: WorkoutStepEntity,
)
