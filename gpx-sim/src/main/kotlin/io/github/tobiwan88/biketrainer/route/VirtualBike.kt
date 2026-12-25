package io.github.tobiwan88.biketrainer.route

import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.DurationUnit

/** Speed on a windless road from rider power, total mass and grade. */
class VirtualBike(riderWeightKg: Double) {
    private val massKg = riderWeightKg + BIKE_WEIGHT_KG

    fun nextSpeed(metersPerSecond: Double, powerWatts: Int, gradePercent: Double, elapsed: Duration): Double {
        val steps = (elapsed / INTEGRATION_STEP).toInt() + 1
        val stepSeconds = elapsed.toDouble(DurationUnit.SECONDS) / steps
        var speed = metersPerSecond
        repeat(steps) {
            val resistance = roadForce(gradePercent) + AIR_DRAG_KG_PER_METER * speed * speed
            val energyGain = (powerWatts * DRIVETRAIN_EFFICIENCY - resistance * speed) * stepSeconds
            speed = sqrt((speed * speed + 2 * energyGain / massKg).coerceAtLeast(0.0))
        }
        return speed
    }

    private fun roadForce(gradePercent: Double): Double {
        val angle = atan(gradePercent / 100)
        return massKg * GRAVITY * (sin(angle) + ROLLING_RESISTANCE * cos(angle))
    }

    private companion object {
        const val BIKE_WEIGHT_KG = 9.0
        const val GRAVITY = 9.81
        const val ROLLING_RESISTANCE = 0.004
        const val AIR_DRAG_KG_PER_METER = 0.5 * 1.225 * 0.32
        const val DRIVETRAIN_EFFICIENCY = 0.97
        val INTEGRATION_STEP = 100.milliseconds
    }
}
