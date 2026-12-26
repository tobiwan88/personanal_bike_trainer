package io.github.tobiwan88.velopace.power

import java.nio.BufferUnderflowException
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** The count of crank turns and when the last one happened, in 1/1024 s. Both wrap around at 65536. */
internal data class CrankData(val revolutions: Int, val lastEventTime: Int)

/** Cycling Power Measurement (0x2A63) as far as it is used here. */
internal data class CyclingPowerMeasurement(val powerWatts: Int, val crank: CrankData?) {
    companion object {
        private const val PEDAL_BALANCE = 1 shl 0
        private const val ACCUMULATED_TORQUE = 1 shl 2
        private const val WHEEL_REVOLUTIONS = 1 shl 4
        private const val CRANK_REVOLUTIONS = 1 shl 5

        fun parse(packet: ByteArray): CyclingPowerMeasurement? = try {
            ByteBuffer.wrap(packet).order(ByteOrder.LITTLE_ENDIAN).read()
        } catch (_: BufferUnderflowException) {
            null
        }

        private fun ByteBuffer.read(): CyclingPowerMeasurement {
            val flags = readUInt16()
            fun has(field: Int) = flags and field != 0

            val watts = short.toInt().coerceAtLeast(0)
            if (has(PEDAL_BALANCE)) get()
            if (has(ACCUMULATED_TORQUE)) short
            if (has(WHEEL_REVOLUTIONS)) repeat(3) { short }
            val crank = if (has(CRANK_REVOLUTIONS)) CrankData(readUInt16(), readUInt16()) else null
            return CyclingPowerMeasurement(watts, crank)
        }

        private fun ByteBuffer.readUInt16() = short.toInt() and 0xFFFF
    }
}
