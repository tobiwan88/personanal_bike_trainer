package io.github.tobiwan88.velopace.ftms

import java.nio.ByteBuffer
import java.nio.ByteOrder

internal object SupportedInclinationRange {
    /** In percent. The trainer counts in tenths. */
    fun parse(value: ByteArray): ClosedFloatingPointRange<Double>? {
        if (value.size < 4) return null
        val buffer = ByteBuffer.wrap(value).order(ByteOrder.LITTLE_ENDIAN)
        return (buffer.short / 10.0..buffer.short / 10.0).takeUnless { it.isEmpty() }
    }
}
