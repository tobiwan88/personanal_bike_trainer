package io.github.tobiwan88.biketrainer.ftms

import io.github.tobiwan88.biketrainer.domain.TrainerTelemetry
import java.nio.BufferUnderflowException
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal object IndoorBikeData {
    private const val SPEED_ABSENT = 1 shl 0
    private const val AVERAGE_SPEED = 1 shl 1
    private const val CADENCE = 1 shl 2
    private const val AVERAGE_CADENCE = 1 shl 3
    private const val TOTAL_DISTANCE = 1 shl 4
    private const val RESISTANCE_LEVEL = 1 shl 5
    private const val POWER = 1 shl 6
    private const val AVERAGE_POWER = 1 shl 7
    private const val EXPENDED_ENERGY = 1 shl 8
    private const val HEART_RATE = 1 shl 9

    fun parse(packet: ByteArray): TrainerTelemetry? = try {
        ByteBuffer.wrap(packet).order(ByteOrder.LITTLE_ENDIAN).readTelemetry()
    } catch (_: BufferUnderflowException) {
        null
    }

    private fun ByteBuffer.readTelemetry(): TrainerTelemetry {
        val flags = readUInt16()
        fun has(field: Int) = flags and field != 0

        val speed = if (has(SPEED_ABSENT)) null else readUInt16() / 100.0
        if (has(AVERAGE_SPEED)) skip(2)
        val cadence = if (has(CADENCE)) readUInt16() / 2.0 else null
        if (has(AVERAGE_CADENCE)) skip(2)
        if (has(TOTAL_DISTANCE)) skip(3)
        if (has(RESISTANCE_LEVEL)) skip(2)
        val power = if (has(POWER)) short.toInt() else null
        if (has(AVERAGE_POWER)) skip(2)
        if (has(EXPENDED_ENERGY)) skip(5)
        val heartRate = if (has(HEART_RATE)) get().toInt() and 0xFF else null

        return TrainerTelemetry(power, cadence, speed, heartRate?.takeIf { it > 0 })
    }

    private fun ByteBuffer.readUInt16() = short.toInt() and 0xFFFF

    private fun ByteBuffer.skip(bytes: Int) = repeat(bytes) { get() }
}
