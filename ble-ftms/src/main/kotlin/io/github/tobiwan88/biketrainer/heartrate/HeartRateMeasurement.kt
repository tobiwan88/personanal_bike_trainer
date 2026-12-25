package io.github.tobiwan88.biketrainer.heartrate

internal object HeartRateMeasurement {
    private const val SIXTEEN_BIT_VALUE = 1 shl 0
    private const val CONTACT_DETECTED = 1 shl 1
    private const val CONTACT_SUPPORTED = 1 shl 2

    fun parse(packet: ByteArray): Int? {
        val bytes = packet.map { it.toInt() and 0xFF }
        val flags = bytes.getOrNull(0) ?: return null
        if (flags and CONTACT_SUPPORTED != 0 && flags and CONTACT_DETECTED == 0) return null
        val low = bytes.getOrNull(1) ?: return null
        val high = if (flags and SIXTEEN_BIT_VALUE != 0) bytes.getOrNull(2) ?: return null else 0
        return (high * 256 + low).takeIf { it > 0 }
    }
}
