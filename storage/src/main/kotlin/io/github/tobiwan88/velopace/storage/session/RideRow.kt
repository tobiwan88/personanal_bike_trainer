package io.github.tobiwan88.velopace.storage.session

import androidx.room3.ColumnInfo
import io.github.tobiwan88.velopace.domain.RideDifficulty
import io.github.tobiwan88.velopace.domain.RideLimiter

data class RideRow(
    val title: String,
    @ColumnInfo("started_at_ms") val startedAtMs: Long,
    val effort: Int?,
    @ColumnInfo("ftp_test") val ftpTest: String?,
    @ColumnInfo("hard_seconds") val hardSeconds: Int,
    /** Null for anything but a workout, as are the two below. */
    @ColumnInfo("hard_planned_ms") val hardPlannedMs: Long?,
    @ColumnInfo("hard_ridden_ms") val hardRiddenMs: Long?,
    @ColumnInfo("hard_erg_off_ms") val hardErgOffMs: Long?,
)

class HistoryRow(
    val id: Long,
    val title: String,
    @ColumnInfo("started_at_ms") val startedAtMs: Long,
    @ColumnInfo("ended_at_ms") val endedAtMs: Long,
    /** Null until the ride's stats are computed. */
    val profile: ByteArray?,
)

data class RidingTimeRow(
    @ColumnInfo("started_at_ms") val startedAtMs: Long,
    @ColumnInfo("riding_ms") val ridingMs: Long,
)

data class BestEffortRow(val seconds: Int, val watts: Int)

data class UnsummarizedRide(val id: Long, @ColumnInfo("ftp_watts") val ftpWatts: Int)

/** The outcome columns are null for anything but a workout. */
data class RecordRow(
    val id: Long,
    val title: String,
    @ColumnInfo("started_at_ms") val startedAtMs: Long,
    val effort: Int?,
    @ColumnInfo("ftp_test") val ftpTest: String?,
    @ColumnInfo("ftp_test_completed") val ftpTestCompleted: Boolean,
    val imported: Boolean,
    @ColumnInfo("riding_ms") val ridingMs: Long,
    @ColumnInfo("start_intensity_percent") val startIntensityPercent: Int?,
    @ColumnInfo("hard_planned_ms") val hardPlannedMs: Long?,
    @ColumnInfo("hard_ridden_ms") val hardRiddenMs: Long?,
    @ColumnInfo("hard_erg_off_ms") val hardErgOffMs: Long?,
    @ColumnInfo("intensity_drop_percent") val intensityDropPercent: Int?,
    @ColumnInfo("test_ended_at_ms") val testEndedAtMs: Long?,
    @ColumnInfo("training_load") val trainingLoad: Int? = null,
    val difficulty: RideDifficulty? = null,
    val limiter: RideLimiter? = null,
)

data class RideEffortRow(@ColumnInfo("session_id") val sessionId: Long, val seconds: Int, val watts: Int)
