package io.github.tobiwan88.velopace.domain

import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit

data class RideSummary(
    val ridingTime: Duration,
    val averagePowerWatts: Int?,
    val weightedPowerWatts: Int?,
    val maxPowerWatts: Int?,
    val workKilojoules: Int?,
    val averageHeartRateBpm: Int?,
    val maxHeartRateBpm: Int?,
    val averageCadenceRpm: Int?,
    val distanceMeters: Double?,
) {
    /** Weighted power as a share of FTP, in percent. */
    fun ftpPercent(ftpWatts: Int): Int? = weightedPowerWatts?.let { (it * 100.0 / ftpWatts).roundToInt() }

    /** An hour at FTP is 100. */
    fun trainingLoad(ftpWatts: Int): Int? = load(ridingTime, weightedPowerWatts, ftpWatts)

    companion object {
        private const val ROLLING_AVERAGE_SAMPLES = 30
        private const val MIN_POWER_COVERAGE = 0.9
        private const val MAX_SAMPLE_GAP_MS = 1500L

        /** The background history calculation already has riding time and needs no other summary fields. */
        fun trainingLoad(samples: List<RideSample>, ridingTime: Duration, ftpWatts: Int): Int? =
            load(ridingTime, weightedPower(samples, ridingTime), ftpWatts)

        private fun load(ridingTime: Duration, watts: Int?, ftpWatts: Int): Int? = watts?.let {
            (ridingTime.toDouble(DurationUnit.HOURS) * (it.toDouble() / ftpWatts).pow(2) * 100).roundToInt()
        }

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
                weightedPowerWatts = weightedPower(samples, ridingTime),
                maxPowerWatts = power.maxOrNull(),
                workKilojoules = if (power.isEmpty()) null else (power.average() * ridingTime.inWholeSeconds / 1000).roundToInt(),
                averageHeartRateBpm = heartRate.averageOrNull(),
                maxHeartRateBpm = heartRate.maxOrNull(),
                averageCadenceRpm = cadence.map { it.roundToInt() }.averageOrNull(),
                distanceMeters = samples.mapNotNull { it.distanceMeters }.maxOrNull(),
            )
        }

        /** Only use uninterrupted 30-second windows. Do not extrapolate isolated efforts to an entire ride. */
        private fun weightedPower(samples: List<RideSample>, ridingTime: Duration): Int? {
            if (samples.size < ROLLING_AVERAGE_SAMPLES || samples.none { it.powerWatts != null }) return null
            val power = samples.powerWithoutSpikes()
            var consecutive = 0
            var sum = 0L
            var fourthPowers = 0.0
            var windows = 0
            var covered = 0
            for ((index, sample) in samples.withIndex()) {
                if (sample.powerWatts == null || index > 0 && sample.recordedAtMs - samples[index - 1].recordedAtMs > MAX_SAMPLE_GAP_MS) {
                    consecutive = 0
                    sum = 0L
                }
                if (sample.powerWatts == null) continue
                sum += power[index]
                consecutive++
                if (consecutive < ROLLING_AVERAGE_SAMPLES) continue
                if (consecutive > ROLLING_AVERAGE_SAMPLES) sum -= power[index - ROLLING_AVERAGE_SAMPLES]
                covered += if (consecutive == ROLLING_AVERAGE_SAMPLES) ROLLING_AVERAGE_SAMPLES else 1
                fourthPowers += (sum.toDouble() / ROLLING_AVERAGE_SAMPLES).pow(4)
                windows++
            }
            val expected = maxOf(samples.size.toLong(), ridingTime.inWholeSeconds + 1)
            if (covered < expected * MIN_POWER_COVERAGE) return null
            return (fourthPowers / windows).pow(0.25).roundToInt()
        }

        private fun List<Int>.averageOrNull(): Int? = if (isEmpty()) null else average().roundToInt()
    }
}

/** Zero when the ride was paused between both samples. */
fun RideSample.ridingTimeSince(previous: RideSample): Duration {
    val gap = (recordedAtMs - previous.recordedAtMs).milliseconds
    return if (gap > PAUSE_GAP) Duration.ZERO else gap
}

/** A longer gap between two samples is a pause. */
val PAUSE_GAP = 5.seconds
