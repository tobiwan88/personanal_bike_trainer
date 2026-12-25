package io.github.tobiwan88.biketrainer.domain

data class RideSample(
    val recordedAtMs: Long,
    val powerWatts: Int? = null,
    val targetPowerWatts: Int? = null,
    val cadenceRpm: Double? = null,
    val heartRateBpm: Int? = null,
    val speedKph: Double? = null,
    val distanceMeters: Double? = null,
    val gradePercent: Double? = null,
)
