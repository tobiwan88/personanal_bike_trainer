package io.github.tobiwan88.velopace.fec

import io.github.tobiwan88.velopace.domain.TrainerTelemetry
import kotlin.math.roundToInt

/** Data pages of the ANT+ Fitness Equipment device profile (D000001231), as far as they are used here. */
internal object FecPages {
    const val GENERAL_DATA: Byte = 0x10
    const val TRAINER_DATA: Byte = 0x19
    const val CAPABILITIES: Byte = 0x36
    const val COMMAND_STATUS: Byte = 0x47

    private const val BASIC_RESISTANCE: Byte = 0x30
    private const val TARGET_POWER: Byte = 0x31
    private const val WIND_RESISTANCE: Byte = 0x32
    private const val TRACK_RESISTANCE: Byte = 0x33
    private const val USER_CONFIGURATION: Byte = 0x37
    private const val REQUEST_PAGE: Byte = 0x46

    private const val PASSED: Byte = 0

    /** Failed, not supported, rejected. */
    private val REFUSED = 1..3

    /** Also the value of a field left unused or unknown. */
    private const val RESERVED: Byte = 0xFF.toByte()

    /** The same road and air as the FTMS simulation parameters. */
    private const val ROLLING_RESISTANCE_0_0040: Byte = 80
    private const val WIND_RESISTANCE_0_51: Byte = 51
    private const val NO_WIND: Byte = 127
    private const val NO_DRAFTING: Byte = 100

    fun basicResistanceOff() = page(BASIC_RESISTANCE, 7 to 0)

    fun targetPower(watts: Int): ByteArray {
        val quarterWatts = watts.coerceIn(0, 4_000) * 4
        return page(TARGET_POWER, 6 to quarterWatts, 7 to (quarterWatts shr 8))
    }

    fun windResistance() = page(
        WIND_RESISTANCE,
        5 to WIND_RESISTANCE_0_51.toInt(),
        6 to NO_WIND.toInt(),
        7 to NO_DRAFTING.toInt(),
    )

    /** The grade is offset by -200 % and counted in hundredths. */
    fun trackResistance(gradePercent: Double): ByteArray {
        val raw = ((gradePercent.coerceIn(-200.0, 200.0) + 200) * 100).roundToInt()
        return page(TRACK_RESISTANCE, 5 to raw, 6 to (raw shr 8), 7 to ROLLING_RESISTANCE_0_0040.toInt())
    }

    /** Only the rider's weight; bike, wheel and gearing keep the trainer's defaults. */
    fun userConfiguration(riderWeightKg: Double): ByteArray {
        val raw = (riderWeightKg * 100).roundToInt().coerceIn(0, 65_534)
        return page(USER_CONFIGURATION, 1 to raw, 2 to (raw shr 8), 7 to 0)
    }

    /** Asks the trainer to send [number] [times] over. */
    fun request(number: Byte, times: Int = 4) = page(REQUEST_PAGE, 5 to times, 6 to number.toInt(), 7 to 1)

    /**
     * Whether the command status page [status] says that [command] was the last one received and passed.
     * It repeats the command's data, which tells a release from an earlier command of the same page.
     */
    fun isAccepted(status: ByteArray, command: ByteArray): Boolean {
        val data = when (command[0]) {
            BASIC_RESISTANCE -> 7..7
            TARGET_POWER -> 6..7
            else -> 5..6 // the grade
        }
        return status[1] == command[0] && status[3] == PASSED && data.all { status[it] == command[it] }
    }

    fun isRefused(status: ByteArray, command: ByteArray) = status[1] == command[0] && status[3] in REFUSED

    /** The trainer has nothing to tell. */
    fun isUnknown(status: ByteArray) = status[1] == RESERVED || status[3] == RESERVED

    fun offeredBy(capabilities: ByteArray): Offered {
        val bits = capabilities[7].toInt()
        return Offered(basicResistance = bits and 1 != 0, targetPower = bits and 2 != 0, simulation = bits and 4 != 0)
    }

    class Offered(val basicResistance: Boolean, val targetPower: Boolean, val simulation: Boolean)

    /** Speed and heart rate. */
    fun general(page: ByteArray): TrainerTelemetry {
        val millimetresPerSecond = page.unsigned(4) or (page.unsigned(5) shl 8)
        val heartRate = page.unsigned(6)
        return TrainerTelemetry(
            speedKph = millimetresPerSecond.takeIf { it != 0xFFFF }?.let { it * 0.0036 },
            heartRateBpm = heartRate.takeIf { it in 1..254 },
        )
    }

    /** Cadence and power. */
    fun trainer(page: ByteArray): TrainerTelemetry {
        val cadence = page.unsigned(2)
        val watts = page.unsigned(5) or (page.unsigned(6) and 0x0F shl 8)
        return TrainerTelemetry(
            powerWatts = watts.takeIf { it != 0xFFF },
            cadenceRpm = cadence.takeIf { it != 0xFF }?.toDouble(),
        )
    }

    private fun ByteArray.unsigned(index: Int) = this[index].toInt() and 0xFF

    private fun page(number: Byte, vararg fields: Pair<Int, Int>): ByteArray {
        val page = ByteArray(AntMessage.PAGE_SIZE) { RESERVED }
        page[0] = number
        fields.forEach { (index, value) -> page[index] = value.toByte() }
        return page
    }
}
