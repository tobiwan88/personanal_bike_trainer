package io.github.tobiwan88.velopace.fec

import kotlin.experimental.xor

/**
 * An ANT message as Tacx carries it over Bluetooth: sync, length, type, channel, a data page, checksum.
 * The checksum is the XOR of everything before it, as in ANT and in the example of Tacx's "FE-C over BLE".
 */
internal object AntMessage {
    private const val SYNC: Byte = 0xA4.toByte()
    private const val BROADCAST_DATA: Byte = 0x4E
    private const val ACKNOWLEDGED_DATA: Byte = 0x4F
    /** Ignored by the trainer. Tacx uses this one. */
    private const val CHANNEL: Byte = 0x05

    const val PAGE_SIZE = 8

    /** The channel and the page. */
    private const val LENGTH: Byte = (PAGE_SIZE + 1).toByte()
    private const val PAGE_START = 4
    private const val CHECKSUM_AT = PAGE_START + PAGE_SIZE

    /** How the profile wants commands to be sent. */
    fun acknowledged(page: ByteArray): ByteArray {
        require(page.size == PAGE_SIZE)
        val message = byteArrayOf(SYNC, LENGTH, ACKNOWLEDGED_DATA, CHANNEL) + page
        return message + checksum(message)
    }

    /** The data page of [message], or null if it is not a whole data message with a matching checksum. */
    fun pageOf(message: ByteArray): ByteArray? {
        if (message.size <= CHECKSUM_AT || message[0] != SYNC || message[1] != LENGTH) return null
        if (message[2] != BROADCAST_DATA && message[2] != ACKNOWLEDGED_DATA) return null
        if (checksum(message.copyOf(CHECKSUM_AT)) != message[CHECKSUM_AT]) return null
        return message.copyOfRange(PAGE_START, CHECKSUM_AT)
    }

    private fun checksum(bytes: ByteArray) = bytes.fold(0.toByte()) { sum, byte -> sum xor byte }
}
