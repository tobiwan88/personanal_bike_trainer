package io.github.tobiwan88.biketrainer.storage.session

import io.github.tobiwan88.biketrainer.domain.RideSample

suspend fun SessionDao.record(sessionId: Long, sample: RideSample) = insert(sample.toEntity(sessionId))

internal fun RideSample.toEntity(sessionId: Long) = SampleEntity(
    sessionId = sessionId,
    recordedAtMs = recordedAtMs,
    powerWatts = powerWatts,
    targetPowerWatts = targetPowerWatts,
    cadenceRpm = cadenceRpm,
    heartRateBpm = heartRateBpm,
    speedKph = speedKph,
    distanceMeters = distanceMeters,
    gradePercent = gradePercent,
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
