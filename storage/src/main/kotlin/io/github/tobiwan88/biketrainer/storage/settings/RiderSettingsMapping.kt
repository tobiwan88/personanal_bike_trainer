package io.github.tobiwan88.biketrainer.storage.settings

import io.github.tobiwan88.biketrainer.domain.RiderSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

fun RiderSettingsDao.observeSettings(): Flow<RiderSettings?> = observe().map { row ->
    row?.let {
        RiderSettings(it.ftpWatts, it.weightKg, it.trainerDifficultyPercent, it.gradeSmoothingMeters, it.maxGradePercent)
    }
}

suspend fun RiderSettingsDao.saveSettings(settings: RiderSettings) = save(
    RiderSettingsEntity(
        ftpWatts = settings.ftpWatts,
        weightKg = settings.weightKg,
        trainerDifficultyPercent = settings.trainerDifficultyPercent,
        gradeSmoothingMeters = settings.gradeSmoothingMeters,
        maxGradePercent = settings.maxGradePercent,
    ),
)
