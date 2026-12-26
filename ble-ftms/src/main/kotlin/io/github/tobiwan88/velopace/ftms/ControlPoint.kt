package io.github.tobiwan88.velopace.ftms

import io.github.tobiwan88.velopace.domain.TrainerLoad
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

internal object ControlPoint {
    private const val SET_TARGET_POWER: Byte = 0x05
    private const val SET_INDOOR_BIKE_SIMULATION: Byte = 0x11
    private const val RESPONSE: Byte = 0x80.toByte()
    const val SUCCESS: Byte = 0x01
    const val NOT_SUPPORTED: Byte = 0x02
    const val CONTROL_NOT_PERMITTED: Byte = 0x05

    private const val NO_WIND: Short = 0
    private const val ROLLING_RESISTANCE_0_0040: Byte = 40
    private const val WIND_RESISTANCE_0_51: Byte = 51

    val requestControl = byteArrayOf(0x00)
    val startOrResume = byteArrayOf(0x07)

    fun setLoad(load: TrainerLoad): ByteArray = when (load) {
        TrainerLoad.Free -> simulateGrade(0.0)
        is TrainerLoad.RoadGrade -> simulateGrade(load.percent)
        is TrainerLoad.TargetPower -> littleEndian(3).put(SET_TARGET_POWER).putShort(load.watts.toShort()).array()
    }

    fun isSimulation(request: ByteArray) = request[0] == SET_INDOOR_BIKE_SIMULATION

    /** Null if [response] does not answer [request]. */
    fun resultOf(request: ByteArray, response: ByteArray): Byte? =
        response.takeIf { it.size >= 3 && it[0] == RESPONSE && it[1] == request[0] }?.get(2)

    private fun simulateGrade(percent: Double): ByteArray = littleEndian(7)
        .put(SET_INDOOR_BIKE_SIMULATION)
        .putShort(NO_WIND)
        .putShort((percent * 100).roundToInt().toShort())
        .put(ROLLING_RESISTANCE_0_0040)
        .put(WIND_RESISTANCE_0_51)
        .array()

    private fun littleEndian(size: Int) = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)
}
