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
    @ColumnInfo(defaultValue = "FTP") val goal: String = "FTP",
    @ColumnInfo("rides_per_week", defaultValue = "3") val ridesPerWeek: Int = 3,
    @ColumnInfo("minutes_per_ride", defaultValue = "45") val minutesPerRide: Int = 45,
    @ColumnInfo("needs_medical_clearance", defaultValue = "0") val needsMedicalClearance: Boolean = false,
    @ColumnInfo("interval_sounds", defaultValue = "1") val intervalSounds: Boolean = true,
    @ColumnInfo("online_map", defaultValue = "0") val onlineMap: Boolean = false,
    @ColumnInfo("drink_reminder_minutes", defaultValue = "15") val drinkReminderMinutes: Int = 15,
    @ColumnInfo("fan_reminder", defaultValue = "1") val fanReminder: Boolean = true,
    @ColumnInfo("reminder_sounds", defaultValue = "0") val reminderSounds: Boolean = false,
    @ColumnInfo("max_heart_rate") val maxHeartRateBpm: Int? = null,
    @ColumnInfo("birth_year") val birthYear: Int? = null,
    @ColumnInfo("topo_map", defaultValue = "0") val topoMap: Boolean = false,
) {
    companion object {
        const val SINGLE_ROW_ID = 1
    }
}
