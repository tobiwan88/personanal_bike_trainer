package io.github.tobiwan88.biketrainer.fit

import io.github.tobiwan88.biketrainer.domain.RideSample
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class FitActivityTest {
    private val rideWithPause = (0..60).filter { it !in 20..40 }.map {
        RideSample(
            recordedAtMs = 1_766_600_000_000 + it * 1000,
            powerWatts = 200,
            cadenceRpm = 90.0,
            heartRateBpm = if (it < 10) null else 140,
            speedKph = 36.0,
            distanceMeters = it * 10.0,
            gradePercent = -1.5,
        )
    }

    @Test
    fun `file has a valid header and size`() {
        val file = FitActivity.encode(rideWithPause, ftpWatts = 250, isVirtualRoute = true)
        val header = ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN)

        assertEquals(14, header.get(0).toInt())
        assertEquals(".FIT", String(file, 8, 4, Charsets.US_ASCII))
        assertEquals(file.size - 14 - 2, header.getInt(4))
    }

    @Test
    fun `crc over the whole file including its checksum is zero`() {
        val file = FitActivity.encode(rideWithPause, ftpWatts = 250, isVirtualRoute = true)
        val remainder = file.fold(0) { crc, byte ->
            (0 until 8).fold(crc xor (byte.toInt() and 0xFF)) { value, _ ->
                if (value and 1 != 0) (value shr 1) xor 0xA001 else value shr 1
            }
        }

        assertEquals(0, remainder)
    }

    @Test
    fun `empty ride cannot be exported`() {
        assertFailsWith<IllegalArgumentException> { FitActivity.encode(emptyList(), 250, false) }
    }
}
