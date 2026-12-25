package io.github.tobiwan88.biketrainer.heartrate

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class HeartRateMeasurementTest {
    @Test
    fun `eight and sixteen bit values are parsed`() {
        assertEquals(150, HeartRateMeasurement.parse(byteArrayOf(0x00, 150.toByte())))
        assertEquals(150, HeartRateMeasurement.parse(byteArrayOf(0x01, 150.toByte(), 0x00)))
    }

    @Test
    fun `missing skin contact or truncated packet gives no value`() {
        assertNull(HeartRateMeasurement.parse(byteArrayOf(0x04, 150.toByte())))
        assertNull(HeartRateMeasurement.parse(byteArrayOf(0x01, 150.toByte())))
        assertNull(HeartRateMeasurement.parse(byteArrayOf()))
    }
}
