package io.github.tobiwan88.biketrainer.ftms

import io.github.tobiwan88.biketrainer.domain.TrainerLoad
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

internal object ControlPoint {
    private const val SET_TARGET_POWER: Byte = 0x05
    private const val SET_INDOOR_BIKE_SIMULATION: Byte = 0x11
    private const val RESPONSE: Byte = 0x80.toByte()
    private const val SUCCESS: Byte = 0x01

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

    fun isSuccess(request: ByteArray, response: ByteArray) =
        response.size >= 3 && response[0] == RESPONSE && response[1] == request[0] && response[2] == SUCCESS

    private fun simulateGrade(percent: Double): ByteArray = littleEndian(7)
        .put(SET_INDOOR_BIKE_SIMULATION)
        .putShort(NO_WIND)
        .putShort((percent * 100).roundToInt().toShort())
        .put(ROLLING_RESISTANCE_0_0040)
        .put(WIND_RESISTANCE_0_51)
        .array()

    private fun littleEndian(size: Int) = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)
}
