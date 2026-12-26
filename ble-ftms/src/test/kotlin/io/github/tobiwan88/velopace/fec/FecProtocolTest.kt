package io.github.tobiwan88.velopace.fec

import io.github.tobiwan88.velopace.domain.TrainerTelemetry
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull

internal fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

class FecProtocolTest {
    /** The general data message printed in Tacx's "FE-C over BLE" how-to. */
    private val fromTacx = bytes(0xA4, 0x09, 0x4E, 0x05, 0x10, 0x19, 0x04, 0x00, 0x00, 0x00, 0xFF, 0x24, 0x30)

    @Test
    fun `the message of Tacx's how-to is read`() {
        assertContentEquals(bytes(0x10, 0x19, 0x04, 0x00, 0x00, 0x00, 0xFF, 0x24), AntMessage.pageOf(fromTacx))
    }

    @Test
    fun `a command is an acknowledged message with an XOR checksum`() {
        assertContentEquals(
            bytes(0xA4, 0x09, 0x4F, 0x05, 0x31, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF, 0x20, 0x03, 0x0A),
            AntMessage.acknowledged(FecPages.targetPower(200)),
        )
    }

    @Test
    fun `broken messages are ignored`() {
        val wrongChecksum = fromTacx.copyOf().also { it[12] = 0x31 }
        val wrongSync = fromTacx.copyOf().also { it[0] = 0x00 }
        val wrongLength = fromTacx.copyOf().also { it[1] = 0x08 }
        val notData = fromTacx.copyOf().also { it[2] = 0x40 }

        listOf(wrongChecksum, wrongSync, wrongLength, notData, fromTacx.copyOf(12), bytes(0xA4), bytes())
            .forEach { assertNull(AntMessage.pageOf(it)) }
    }

    @Test
    fun `grade is offset by minus 200 percent and sent with the rolling resistance`() {
        assertContentEquals(bytes(0x33, 0xFF, 0xFF, 0xFF, 0xFF, 0x20, 0x4E, 0x50), FecPages.trackResistance(0.0))
        assertContentEquals(bytes(0x33, 0xFF, 0xFF, 0xFF, 0xFF, 0x26, 0x4D, 0x50), FecPages.trackResistance(-2.5))
    }

    @Test
    fun `control pages follow the profile`() {
        assertContentEquals(bytes(0x30, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF, 0x00), FecPages.basicResistanceOff())
        assertContentEquals(bytes(0x32, 0xFF, 0xFF, 0xFF, 0xFF, 0x33, 0x7F, 0x64), FecPages.windResistance())
        assertContentEquals(bytes(0x37, 0x4C, 0x1D, 0xFF, 0xFF, 0xFF, 0xFF, 0x00), FecPages.userConfiguration(75.0))
        assertContentEquals(bytes(0x46, 0xFF, 0xFF, 0xFF, 0xFF, 0x04, 0x36, 0x01), FecPages.request(FecPages.CAPABILITIES))
    }

    @Test
    fun `power spans one and a half bytes and ignores the status bits`() {
        val page = bytes(0x19, 0x01, 0x5A, 0x00, 0x00, 0x2C, 0x71, 0x30)

        assertEquals(TrainerTelemetry(powerWatts = 300, cadenceRpm = 90.0), FecPages.trainer(page))
    }

    @Test
    fun `unknown values stay unknown`() {
        assertEquals(TrainerTelemetry(), FecPages.trainer(bytes(0x19, 0x01, 0xFF, 0x00, 0x00, 0xFF, 0x0F, 0x30)))
        assertEquals(TrainerTelemetry(), FecPages.general(bytes(0x10, 0x19, 0x04, 0x00, 0xFF, 0xFF, 0xFF, 0x24)))
    }

    @Test
    fun `speed comes in millimetres per second`() {
        val page = bytes(0x10, 0x19, 0x04, 0x00, 0x10, 0x27, 0x8C, 0x24)

        assertEquals(TrainerTelemetry(speedKph = 36.0, heartRateBpm = 140), FecPages.general(page))
    }
}
