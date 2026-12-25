package io.github.tobiwan88.biketrainer.fit

import java.io.ByteArrayOutputStream

internal class Field(val number: Int, val baseType: Int, val size: Int)

internal val TIMESTAMP = Field(253, UINT32, 4)
internal val HEART_RATE = Field(3, UINT8, 1)
internal val CADENCE = Field(4, UINT8, 1)
internal val DISTANCE = Field(5, UINT32, 4)
internal val POWER = Field(7, UINT16, 2)

internal const val ENUM = 0x00
internal const val UINT8 = 0x02
internal const val STRING = 0x07
internal const val UINT16 = 0x84
internal const val UINT32 = 0x86

/** Builds FIT files the way other devices write them, which the app's own writer never does. */
internal class FitBytes {
    private class Layout(val fields: List<Field>, val isBigEndian: Boolean, val developerSizes: List<Int>)

    private val body = ByteArrayOutputStream()
    private val layouts = mutableMapOf<Int, Layout>()

    fun define(
        local: Int,
        global: Int,
        vararg fields: Field,
        isBigEndian: Boolean = false,
        developerSizes: List<Int> = emptyList(),
    ) = apply {
        layouts[local] = Layout(fields.toList(), isBigEndian, developerSizes)
        body.write(0x40 or local or if (developerSizes.isEmpty()) 0 else 0x20)
        body.write(0)
        body.write(if (isBigEndian) 1 else 0)
        number(global.toLong(), 2, isBigEndian)
        body.write(fields.size)
        fields.forEach {
            body.write(it.number)
            body.write(it.size)
            body.write(it.baseType)
        }
        if (developerSizes.isNotEmpty()) {
            body.write(developerSizes.size)
            developerSizes.forEachIndexed { index, size ->
                body.write(index)
                body.write(size)
                body.write(0)
            }
        }
    }

    fun data(local: Int, vararg values: Long) = apply {
        body.write(local)
        values(local, values)
    }

    fun compressed(local: Int, timestamp: Long, vararg values: Long) = apply {
        body.write(0x80 or (local shl 5) or (timestamp and 0x1F).toInt())
        values(local, values)
    }

    fun build(headerSize: Int = 14): ByteArray {
        val header = ByteArrayOutputStream()
        header.write(headerSize)
        header.write(0x20)
        header.write(0x08)
        header.write(0x08)
        repeat(4) { header.write(body.size() shr (8 * it)) }
        header.write(".FIT".toByteArray())
        if (headerSize == 14) header.write(ByteArray(2))
        val content = header.toByteArray() + body.toByteArray()
        return withCrc(content)
    }

    private fun values(local: Int, values: LongArray) {
        val layout = layouts.getValue(local)
        layout.fields.zip(values.toList()).forEach { (field, value) -> number(value, field.size, layout.isBigEndian) }
        layout.developerSizes.forEach { size -> repeat(size) { body.write(0xAB) } }
    }

    private fun number(value: Long, size: Int, isBigEndian: Boolean) = repeat(size) {
        val significance = if (isBigEndian) size - 1 - it else it
        body.write(if (significance < Long.SIZE_BYTES) (value shr (8 * significance)).toInt() else 0)
    }
}

internal fun withCrc(content: ByteArray): ByteArray {
    val crc = fitCrc(content)
    return content + byteArrayOf(crc.toByte(), (crc shr 8).toByte())
}
