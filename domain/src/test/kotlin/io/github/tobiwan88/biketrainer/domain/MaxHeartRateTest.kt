package io.github.tobiwan88.biketrainer.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class MaxHeartRateTest {
    private val rider = RiderSettings(ftpWatts = 250, weightKg = 75.0)

    @Test
    fun `without age or maximum there is no reference`() {
        assertNull(rider.maxHeartRate(2027))
    }

    @Test
    fun `the maximum is estimated from the age unless the rider knows it`() {
        assertEquals(180, rider.copy(birthYear = 1987).maxHeartRate(2027))
        assertEquals(195, rider.copy(birthYear = 1987, maxHeartRateBpm = 195).maxHeartRate(2027))
    }

    @Test
    fun `an impossible maximum is refused`() {
        assertFailsWith<InputException> { rider.copy(maxHeartRateBpm = 90) }
    }
}
