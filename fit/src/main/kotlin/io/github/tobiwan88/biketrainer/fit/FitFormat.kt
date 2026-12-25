package io.github.tobiwan88.biketrainer.fit

internal const val FIT_EPOCH_UNIX_SECONDS = 631_065_600L

internal fun fitCrc(bytes: ByteArray, from: Int = 0, until: Int = bytes.size): Int {
    var crc = 0
    for (index in from until until) {
        crc = crc xor (bytes[index].toInt() and 0xFF)
        repeat(8) { crc = if (crc and 1 != 0) (crc shr 1) xor CRC_POLYNOMIAL else crc shr 1 }
    }
    return crc
}

private const val CRC_POLYNOMIAL = 0xA001
