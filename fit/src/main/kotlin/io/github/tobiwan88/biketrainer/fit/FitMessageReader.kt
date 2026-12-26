package io.github.tobiwan88.biketrainer.fit

import io.github.tobiwan88.biketrainer.domain.Explained
import io.github.tobiwan88.biketrainer.domain.Problem
import java.io.IOException

class FitException(override val problem: Problem, message: String) : IOException(message), Explained

/** One data message with its numeric fields; fields without a valid value are absent. */
internal class FitMessage(val globalNumber: Int, private val fields: Map<Int, Long>, val timestamp: Long?) {
    operator fun get(field: Int): Long? = fields[field]
}

/** Decodes the record stream of a FIT file, which may hold several files appended to each other. */
internal class FitMessageReader(private val bytes: ByteArray) {
    private class Field(val number: Int, val size: Int, val baseType: Int)

    private class Definition(val globalNumber: Int, val isBigEndian: Boolean, val fields: List<Field>, val developerBytes: Int)

    private var position = 0
    private var end = 0
    private val definitions = arrayOfNulls<Definition>(LOCAL_TYPES)
    private var lastTimestamp: Long? = null

    fun forEachMessage(handle: (FitMessage) -> Unit) {
        var fileStart = 0
        do {
            readHeader(fileStart)
            while (position < end) readRecord()?.let(handle)
            fileStart = end + CRC_SIZE
        } while (isFitHeader(fileStart))
    }

    private fun isFitHeader(start: Int): Boolean {
        if (bytes.size - start < SHORT_HEADER_SIZE) return false
        val size = byteAt(start)
        return (size == SHORT_HEADER_SIZE || size == LONG_HEADER_SIZE) &&
            String(bytes, start + 8, 4, Charsets.US_ASCII) == ".FIT"
    }

    private fun readHeader(start: Int) {
        if (!isFitHeader(start)) throw FitException(Problem.FIT_NOT_FIT, "Not a .fit file")
        val headerSize = byteAt(start)
        val dataSize = littleEndian(start + 4, 4)
        val dataEnd = start + headerSize + dataSize
        // A device that lost power leaves the size at zero or never writes the rest.
        if (dataSize == 0L || dataEnd + CRC_SIZE > bytes.size) throw FitException(Problem.FIT_CUT_OFF, "The .fit file is cut off")
        end = dataEnd.toInt()
        if (fitCrc(bytes, start, end).toLong() != littleEndian(end, CRC_SIZE)) throw FitException(Problem.FIT_DAMAGED, "The .fit file is damaged")
        position = start + headerSize
        definitions.fill(null)
        lastTimestamp = null
    }

    private fun readRecord(): FitMessage? {
        val header = byteAt(take(1))
        return when {
            header and COMPRESSED_HEADER != 0 -> readData((header shr 5) and 0x03, header and 0x1F)
            header and DEFINITION_HEADER != 0 -> {
                readDefinition(header and 0x0F, hasDeveloperFields = header and DEVELOPER_DATA != 0)
                null
            }
            else -> readData(header and 0x0F, timeOffset = null)
        }
    }

    private fun readDefinition(localType: Int, hasDeveloperFields: Boolean) {
        take(1)
        val isBigEndian = byteAt(take(1)) == 1
        val globalNumber = number(take(2), 2, isBigEndian).toInt()
        val fields = List(byteAt(take(1))) {
            val start = take(FIELD_DEFINITION_SIZE)
            Field(byteAt(start), byteAt(start + 1), byteAt(start + 2))
        }
        var developerBytes = 0
        if (hasDeveloperFields) {
            repeat(byteAt(take(1))) { developerBytes += byteAt(take(FIELD_DEFINITION_SIZE) + 1) }
        }
        definitions[localType] = Definition(globalNumber, isBigEndian, fields, developerBytes)
    }

    private fun readData(localType: Int, timeOffset: Int?): FitMessage {
        val definition = definitions[localType] ?: throw FitException(Problem.FIT_DAMAGED, "The .fit file is damaged")
        val values = mutableMapOf<Int, Long>()
        for (field in definition.fields) {
            val start = take(field.size)
            value(start, field, definition.isBigEndian)?.let { values[field.number] = it }
        }
        take(definition.developerBytes)
        val timestamp = values[TIMESTAMP_FIELD] ?: timeOffset?.let(::expand)
        timestamp?.let { lastTimestamp = it }
        return FitMessage(definition.globalNumber, values, timestamp)
    }

    /** A compressed header only carries the lowest five bits of the time. */
    private fun expand(timeOffset: Int): Long? = lastTimestamp?.let {
        it + ((timeOffset - it) and 0x1F)
    }

    /** Null for strings, floats, arrays and the value each type reserves for "not set". */
    private fun value(start: Int, field: Field, isBigEndian: Boolean): Long? {
        val type = INTEGER_TYPES[field.baseType and 0x1F] ?: return null
        if (field.size != type.size) return null
        val raw = number(start, type.size, isBigEndian)
        if (raw == type.invalid) return null
        val unused = Long.SIZE_BITS - 8 * type.size
        return if (type.isSigned) raw shl unused shr unused else raw
    }

    private fun take(count: Int): Int {
        if (count > end - position) throw FitException(Problem.FIT_DAMAGED, "The .fit file is damaged")
        return position.also { position += count }
    }

    private fun byteAt(index: Int): Int = bytes[index].toInt() and 0xFF

    private fun littleEndian(start: Int, size: Int) = number(start, size, isBigEndian = false)

    private fun number(start: Int, size: Int, isBigEndian: Boolean): Long =
        (0 until size).fold(0L) { number, index ->
            val significance = if (isBigEndian) size - 1 - index else index
            number or (byteAt(start + index).toLong() shl (8 * significance))
        }

    private class IntegerType(val size: Int, val invalid: Long, val isSigned: Boolean = false)

    private companion object {
        const val SHORT_HEADER_SIZE = 12
        const val LONG_HEADER_SIZE = 14
        const val CRC_SIZE = 2
        const val LOCAL_TYPES = 16
        const val FIELD_DEFINITION_SIZE = 3
        const val COMPRESSED_HEADER = 0x80
        const val DEFINITION_HEADER = 0x40
        const val DEVELOPER_DATA = 0x20
        const val TIMESTAMP_FIELD = 253

        /** By base type number: enum, sint8, uint8, sint16, uint16, sint32, uint32 and their zero-invalid kin. */
        val INTEGER_TYPES = mapOf(
            0x00 to IntegerType(1, 0xFF),
            0x01 to IntegerType(1, 0x7F, isSigned = true),
            0x02 to IntegerType(1, 0xFF),
            0x03 to IntegerType(2, 0x7FFF, isSigned = true),
            0x04 to IntegerType(2, 0xFFFF),
            0x05 to IntegerType(4, 0x7FFFFFFF, isSigned = true),
            0x06 to IntegerType(4, 0xFFFFFFFF),
            0x0A to IntegerType(1, 0),
            0x0B to IntegerType(2, 0),
            0x0C to IntegerType(4, 0),
            0x0D to IntegerType(1, 0xFF),
        )
    }
}
