package io.github.tobiwan88.biketrainer.route

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class VirtualBikeTest {
    private val bike = VirtualBike(riderWeightKg = 75.0)

    @Test
    fun `steady speeds match everyday riding`() {
        assertEquals(33.5, steadyKph(powerWatts = 200, gradePercent = 0.0), 1.0)
        assertEquals(12.5, steadyKph(powerWatts = 250, gradePercent = 8.0), 1.0)
    }

    @Test
    fun `heavier riders climb slower with the same power`() {
        val heavy = VirtualBike(riderWeightKg = 95.0).nextSpeed(3.0, 250, 8.0, 5.minutes)

        assertTrue(heavy < bike.nextSpeed(3.0, 250, 8.0, 5.minutes))
    }

    @Test
    fun `bike rolls downhill without power and stops uphill`() {
        assertTrue(bike.nextSpeed(5.0, 0, -5.0, 10.seconds) > 5.0)
        assertEquals(0.0, bike.nextSpeed(5.0, 0, 8.0, 30.seconds))
    }

    private fun steadyKph(powerWatts: Int, gradePercent: Double) =
        bike.nextSpeed(5.0, powerWatts, gradePercent, 10.minutes) * 3.6
}
