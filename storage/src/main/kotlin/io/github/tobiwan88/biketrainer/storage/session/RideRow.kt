package io.github.tobiwan88.biketrainer.storage.session

import androidx.room3.ColumnInfo

data class RideRow(
    val title: String,
    @ColumnInfo("started_at_ms") val startedAtMs: Long,
    val effort: Int?,
    @ColumnInfo("ftp_test") val ftpTest: String?,
    @ColumnInfo("hard_seconds") val hardSeconds: Int,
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
