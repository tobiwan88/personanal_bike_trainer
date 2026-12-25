package io.github.tobiwan88.biketrainer.storage.session

import io.github.tobiwan88.biketrainer.domain.RideSample

suspend fun SessionDao.record(sessionId: Long, sample: RideSample) = insert(
    SampleEntity(
        sessionId = sessionId,
        recordedAtMs = sample.recordedAtMs,
        powerWatts = sample.powerWatts,
        targetPowerWatts = sample.targetPowerWatts,
        cadenceRpm = sample.cadenceRpm,
        heartRateBpm = sample.heartRateBpm,
        speedKph = sample.speedKph,
        distanceMeters = sample.distanceMeters,
        gradePercent = sample.gradePercent,
    ),
)

suspend fun SessionDao.recordedSamples(sessionId: Long): List<RideSample> = samples(sessionId).map {
    RideSample(
        recordedAtMs = it.recordedAtMs,
        powerWatts = it.powerWatts,
        targetPowerWatts = it.targetPowerWatts,
        cadenceRpm = it.cadenceRpm,
        heartRateBpm = it.heartRateBpm,
        speedKph = it.speedKph,
        distanceMeters = it.distanceMeters,
        gradePercent = it.gradePercent,
    )
}
