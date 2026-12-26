package io.github.tobiwan88.velopace.storage.settings

import io.github.tobiwan88.velopace.domain.FtpChange
import io.github.tobiwan88.velopace.domain.RiderSettings
import io.github.tobiwan88.velopace.domain.TrainingGoal
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

fun RiderSettingsDao.observeSettings(): Flow<RiderSettings?> = observe().map { it?.toSettings() }

suspend fun RiderSettingsDao.settings(): RiderSettings? = current()?.toSettings()

fun RiderSettingsDao.observeFtpHistory(): Flow<List<FtpChange>> = observeFtpChanges().map { rows ->
    rows.map { FtpChange(LocalDate.ofEpochDay(it.epochDay), it.ftpWatts) }
}

suspend fun RiderSettingsDao.saveSettings(settings: RiderSettings, day: LocalDate = LocalDate.now()) = save(
    RiderSettingsEntity(
        ftpWatts = settings.ftpWatts,
        weightKg = settings.weightKg,
        trainerDifficultyPercent = settings.trainerDifficultyPercent,
        gradeSmoothingMeters = settings.gradeSmoothingMeters,
        maxGradePercent = settings.maxGradePercent,
        goal = settings.goal.name,
        ridesPerWeek = settings.ridesPerWeek,
        minutesPerRide = settings.minutesPerRide,
        needsMedicalClearance = settings.needsMedicalClearance,
        intervalSounds = settings.intervalSounds,
        onlineMap = settings.onlineMap,
        topoMap = settings.topoMap,
        drinkReminderMinutes = settings.drinkReminderMinutes,
        fanReminder = settings.fanReminder,
        reminderSounds = settings.reminderSounds,
        maxHeartRateBpm = settings.maxHeartRateBpm,
        birthYear = settings.birthYear,
    ),
    day.toEpochDay(),
)

private fun RiderSettingsEntity.toSettings() = RiderSettings(
    ftpWatts = ftpWatts,
    weightKg = weightKg,
    trainerDifficultyPercent = trainerDifficultyPercent,
    gradeSmoothingMeters = gradeSmoothingMeters,
    maxGradePercent = maxGradePercent,
    goal = TrainingGoal.valueOf(goal),
    ridesPerWeek = ridesPerWeek,
    minutesPerRide = minutesPerRide,
    needsMedicalClearance = needsMedicalClearance,
    intervalSounds = intervalSounds,
    onlineMap = onlineMap,
    topoMap = topoMap,
    drinkReminderMinutes = drinkReminderMinutes,
    fanReminder = fanReminder,
    reminderSounds = reminderSounds,
    maxHeartRateBpm = maxHeartRateBpm,
    birthYear = birthYear,
)
