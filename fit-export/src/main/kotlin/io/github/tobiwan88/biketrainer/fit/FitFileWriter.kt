package io.github.tobiwan88.biketrainer.fit

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal enum class FitType(val code: Int, val size: Int, val invalid: Long) {
    ENUM(0x00, 1, 0xFF),
    UINT8(0x02, 1, 0xFF),
    SINT16(0x83, 2, 0x7FFF),
    UINT16(0x84, 2, 0xFFFF),
    UINT32(0x86, 4, 0xFFFFFFFF),
}

internal class FitField(val number: Int, val type: FitType, val value: Long?)

internal class FitFileWriter {
    private val body = ByteArrayOutputStream()
    private val localTypes = mutableMapOf<List<Int>, Int>()

    fun write(globalMessage: Int, vararg fields: FitField) {
        val layout = listOf(globalMessage) + fields.map { it.number }
        val localType = localTypes.getOrPut(layout) {
            localTypes.size.also { writeDefinition(it, globalMessage, fields) }
        }
        body.write(localType)
        fields.forEach { body.writeLittleEndian(it.value ?: it.type.invalid, it.type.size) }
    }

    fun toByteArray(): ByteArray {
        val header = ByteBuffer.allocate(HEADER_SIZE).order(ByteOrder.LITTLE_ENDIAN)
            .put(HEADER_SIZE.toByte())
            .put(PROTOCOL_VERSION)
            .putShort(PROFILE_VERSION)
            .putInt(body.size())
            .put(".FIT".toByteArray(Charsets.US_ASCII))
        header.putShort(crc(header.array().copyOf(HEADER_SIZE - CRC_SIZE)).toShort())
        val content = header.array() + body.toByteArray()
        return content + ByteArrayOutputStream().apply { writeLittleEndian(crc(content).toLong(), CRC_SIZE) }.toByteArray()
    }

    private fun writeDefinition(localType: Int, globalMessage: Int, fields: Array<out FitField>) {
        check(localType <= MAX_LOCAL_TYPE) { "Too many message layouts" }
        body.write(DEFINITION_MESSAGE or localType)
        body.write(0)
        body.write(LITTLE_ENDIAN)
        body.writeLittleEndian(globalMessage.toLong(), 2)
        body.write(fields.size)
        fields.forEach {
            body.write(it.number)
            body.write(it.type.size)
            body.write(it.type.code)
        }
    }

    private fun ByteArrayOutputStream.writeLittleEndian(value: Long, size: Int) =
        repeat(size) { write((value shr (8 * it)).toInt() and 0xFF) }

    private fun crc(bytes: ByteArray): Int = bytes.fold(0) { crc, byte ->
        var next = crc xor (byte.toInt() and 0xFF)
        repeat(8) { next = if (next and 1 != 0) (next shr 1) xor CRC_POLYNOMIAL else next shr 1 }
        next
    }

    private companion object {
        const val HEADER_SIZE = 14
        const val CRC_SIZE = 2
        const val CRC_POLYNOMIAL = 0xA001
        const val PROTOCOL_VERSION: Byte = 0x10
        const val PROFILE_VERSION: Short = 2100
        const val DEFINITION_MESSAGE = 0x40
        const val LITTLE_ENDIAN = 0
        const val MAX_LOCAL_TYPE = 15
    }
}
