package io.github.tobiwan88.biketrainer.storage.settings

import io.github.tobiwan88.biketrainer.domain.FtpChange
import io.github.tobiwan88.biketrainer.domain.RiderSettings
import io.github.tobiwan88.biketrainer.domain.TrainingGoal
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

fun RiderSettingsDao.observeSettings(): Flow<RiderSettings?> = observe().map { row ->
    row?.let {
        RiderSettings(
            ftpWatts = it.ftpWatts,
            weightKg = it.weightKg,
            trainerDifficultyPercent = it.trainerDifficultyPercent,
            gradeSmoothingMeters = it.gradeSmoothingMeters,
            maxGradePercent = it.maxGradePercent,
            goal = TrainingGoal.valueOf(it.goal),
            ridesPerWeek = it.ridesPerWeek,
            minutesPerRide = it.minutesPerRide,
            needsMedicalClearance = it.needsMedicalClearance,
            intervalSounds = it.intervalSounds,
            onlineMap = it.onlineMap,
            topoMap = it.topoMap,
            drinkReminderMinutes = it.drinkReminderMinutes,
            fanReminder = it.fanReminder,
            reminderSounds = it.reminderSounds,
            maxHeartRateBpm = it.maxHeartRateBpm,
            birthYear = it.birthYear,
        )
    }
}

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
