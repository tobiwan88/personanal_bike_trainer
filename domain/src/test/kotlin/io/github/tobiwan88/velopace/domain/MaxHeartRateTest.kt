package io.github.tobiwan88.velopace.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class MaxHeartRateTest {
    private val rider = RiderSettings(ftpWatts = 250, weightKg = 75.0)

    @Test
    fun `the reference uses a known maximum before age and stays unknown without either`() {
        assertNull(rider.maxHeartRate(2027))
        assertEquals(180, rider.copy(birthYear = 1987).maxHeartRate(2027))
        assertEquals(195, rider.copy(birthYear = 1987, maxHeartRateBpm = 195).maxHeartRate(2027))
    }

    @Test
    fun `an impossible maximum is refused`() {
        assertFailsWith<InputException> { rider.copy(maxHeartRateBpm = 90) }
    }
}
