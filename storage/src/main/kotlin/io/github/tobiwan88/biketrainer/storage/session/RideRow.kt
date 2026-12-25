package io.github.tobiwan88.biketrainer.storage.session

import androidx.room3.ColumnInfo

data class RideRow(
    @ColumnInfo("started_at_ms") val startedAtMs: Long,
    val effort: Int?,
    @ColumnInfo("hard_seconds") val hardSeconds: Int,
)
