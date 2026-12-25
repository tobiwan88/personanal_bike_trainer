package io.github.tobiwan88.biketrainer.domain

import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

data class RideSummary(
    val ridingTime: Duration,
    val averagePowerWatts: Int?,
    val normalizedPowerWatts: Int?,
    val maxPowerWatts: Int?,
    val workKilojoules: Int?,
    val averageHeartRateBpm: Int?,
    val maxHeartRateBpm: Int?,
    val averageCadenceRpm: Int?,
    val distanceMeters: Double?,
) {
    companion object {
        private const val ROLLING_AVERAGE_SAMPLES = 30

        /** Expects one sample per second of riding. */
        fun of(samples: List<RideSample>): RideSummary {
            val power = samples.mapNotNull { it.powerWatts }
            val heartRate = samples.mapNotNull { it.heartRateBpm }
            val cadence = samples.mapNotNull { it.cadenceRpm }.filter { it > 0 }
            val ridingTime = samples.zipWithNext { previous, next -> next.ridingTimeSince(previous) }
                .fold(Duration.ZERO, Duration::plus)
            return RideSummary(
                ridingTime = ridingTime,
                averagePowerWatts = power.averageOrNull(),
                normalizedPowerWatts = normalizedPower(power),
                maxPowerWatts = power.maxOrNull(),
                workKilojoules = if (power.isEmpty()) null else (power.average() * ridingTime.inWholeSeconds / 1000).roundToInt(),
                averageHeartRateBpm = heartRate.averageOrNull(),
                maxHeartRateBpm = heartRate.maxOrNull(),
                averageCadenceRpm = cadence.map { it.roundToInt() }.averageOrNull(),
                distanceMeters = samples.mapNotNull { it.distanceMeters }.maxOrNull(),
            )
        }

        private fun normalizedPower(power: List<Int>): Int? {
            if (power.size < ROLLING_AVERAGE_SAMPLES) return null
            val fourthPowers = power.windowed(ROLLING_AVERAGE_SAMPLES) { it.average().pow(4) }
            return fourthPowers.average().pow(0.25).roundToInt()
        }

        private fun List<Int>.averageOrNull(): Int? = if (isEmpty()) null else average().roundToInt()
    }
}

/** Zero when the ride was paused between both samples. */
fun RideSample.ridingTimeSince(previous: RideSample): Duration {
    val gap = (recordedAtMs - previous.recordedAtMs).milliseconds
    return if (gap > PAUSE_GAP) Duration.ZERO else gap
}

private val PAUSE_GAP = 5.seconds
