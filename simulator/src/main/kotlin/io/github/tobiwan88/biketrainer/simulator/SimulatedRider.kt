package io.github.tobiwan88.biketrainer.simulator

import io.github.tobiwan88.biketrainer.domain.TrainerLoad
import kotlin.math.max
import kotlin.time.Duration
import kotlin.time.DurationUnit

class SimulatedRider(
    @Volatile var preferredCadenceRpm: Double = 90.0,
    @Volatile var sustainablePowerWatts: Int = 350,
) {
    var cadenceRpm = 0.0
        private set
    var powerWatts = 0.0
        private set
    var heartRateBpm = RESTING_HEART_RATE
        private set
    val speedKph: Double get() = cadenceRpm / 3

    fun ride(load: TrainerLoad, elapsed: Duration) {
        val seconds = elapsed.toDouble(DurationUnit.SECONDS)
        val isOverloaded = load is TrainerLoad.TargetPower && load.watts > sustainablePowerWatts
        val cadenceGoal = if (isOverloaded) 0.0 else preferredCadenceRpm
        val cadenceChange = CADENCE_CHANGE_RPM_PER_SECOND * seconds
        cadenceRpm += (cadenceGoal - cadenceRpm).coerceIn(-cadenceChange, cadenceChange)

        val powerGoal = when {
            cadenceRpm == 0.0 -> 0.0
            load is TrainerLoad.TargetPower -> load.watts.toDouble()
            load is TrainerLoad.RoadGrade -> flatRoadPower + load.percent * WATTS_PER_GRADE_PERCENT
            else -> flatRoadPower
        }
        powerWatts += (max(powerGoal, 0.0) - powerWatts) * (seconds / POWER_RESPONSE_SECONDS).coerceAtMost(1.0)
        val heartRateGoal = RESTING_HEART_RATE + powerWatts * HEART_BEATS_PER_WATT
        heartRateBpm += (heartRateGoal - heartRateBpm) * (seconds / HEART_RESPONSE_SECONDS).coerceAtMost(1.0)
    }

    private val flatRoadPower get() = cadenceRpm * FLAT_ROAD_WATTS_PER_RPM

    private companion object {
        const val CADENCE_CHANGE_RPM_PER_SECOND = 15.0
        const val FLAT_ROAD_WATTS_PER_RPM = 1.2
        const val WATTS_PER_GRADE_PERCENT = 25.0
        const val POWER_RESPONSE_SECONDS = 1.0
        const val RESTING_HEART_RATE = 70.0
        const val HEART_BEATS_PER_WATT = 0.35
        const val HEART_RESPONSE_SECONDS = 25.0
    }
}
