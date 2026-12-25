package io.github.tobiwan88.biketrainer.ftms

import java.nio.ByteBuffer
import java.nio.ByteOrder

internal object SupportedPowerRange {
    fun parse(value: ByteArray): IntRange? {
        if (value.size < 4) return null
        val buffer = ByteBuffer.wrap(value).order(ByteOrder.LITTLE_ENDIAN)
        return (buffer.short.toInt()..buffer.short.toInt()).takeUnless { it.isEmpty() }
    }
}
