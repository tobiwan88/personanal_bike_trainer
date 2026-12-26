package io.github.tobiwan88.velopace.ftms

import io.github.tobiwan88.velopace.domain.TrainerLoad
import io.github.tobiwan88.velopace.domain.TrainerTelemetry
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FtmsProtocolTest {
    @Test
    fun `target power is encoded little endian`() {
        assertContentEquals(bytes(0x05, 0xFA, 0x00), ControlPoint.setLoad(TrainerLoad.TargetPower(250)))
    }

    @Test
    fun `grade is encoded in signed hundredths of a percent`() {
        assertContentEquals(
            bytes(0x11, 0x00, 0x00, 0x06, 0xFF, 0x28, 0x33),
            ControlPoint.setLoad(TrainerLoad.RoadGrade(-2.5)),
        )
    }

    @Test
    fun `free mode simulates a flat road`() {
        assertContentEquals(
            ControlPoint.setLoad(TrainerLoad.RoadGrade(0.0)),
            ControlPoint.setLoad(TrainerLoad.Free),
        )
    }

    @Test
    fun `only a response to the same request carries its result`() {
        val request = ControlPoint.requestControl

        assertEquals(ControlPoint.SUCCESS, ControlPoint.resultOf(request, bytes(0x80, 0x00, 0x01)))
        assertEquals(ControlPoint.CONTROL_NOT_PERMITTED, ControlPoint.resultOf(request, bytes(0x80, 0x00, 0x05)))
        assertNull(ControlPoint.resultOf(request, bytes(0x80, 0x05, 0x01)))
        assertNull(ControlPoint.resultOf(request, bytes(0x80, 0x00)))
    }

    @Test
    fun `speed cadence and power are parsed`() {
        val packet = bytes(0x44, 0x00, 0xB8, 0x0B, 0xB4, 0x00, 0xC8, 0x00)

        assertEquals(TrainerTelemetry(powerWatts = 200, cadenceRpm = 90.0, speedKph = 30.0), IndoorBikeData.parse(packet))
    }

    @Test
    fun `unused optional fields are skipped before heart rate`() {
        val packet = bytes(
            0xFF, 0x03, // all fields through heart rate, speed absent
            0x00, 0x00,
            0xA0, 0x00,
            0x00, 0x00,
            0x00, 0x00, 0x00,
            0x00, 0x00,
            0x96, 0x00,
            0x00, 0x00,
            0x00, 0x00, 0x00, 0x00, 0x00,
            0x8C,
        )

        assertEquals(TrainerTelemetry(powerWatts = 150, cadenceRpm = 80.0, heartRateBpm = 140), IndoorBikeData.parse(packet))
    }

    @Test
    fun `truncated packet is ignored`() {
        assertNull(IndoorBikeData.parse(bytes(0x44, 0x00, 0xB8)))
    }

    private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }
}
