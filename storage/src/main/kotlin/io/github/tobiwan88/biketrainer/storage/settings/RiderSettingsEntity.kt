package io.github.tobiwan88.biketrainer.storage.settings

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.PrimaryKey

@Entity(tableName = "rider_settings")
data class RiderSettingsEntity(
    @PrimaryKey val id: Int = SINGLE_ROW_ID,
    @ColumnInfo("ftp_watts") val ftpWatts: Int,
    @ColumnInfo("weight_kg") val weightKg: Double,
    @ColumnInfo("trainer_difficulty_percent") val trainerDifficultyPercent: Int = 50,
    @ColumnInfo("grade_smoothing_meters") val gradeSmoothingMeters: Double = 40.0,
    @ColumnInfo("max_grade_percent") val maxGradePercent: Double? = null,
) {
    companion object {
        const val SINGLE_ROW_ID = 1
    }
}
