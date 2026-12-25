package io.github.tobiwan88.biketrainer.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds

class RideSummaryTest {
    @Test
    fun `steady ride with a pause counts only riding time`() {
        val samples = ((0..100) + (400..500)).map { RideSample(it * 1000L, powerWatts = 200, cadenceRpm = 90.0) }

        val summary = RideSummary.of(samples)

        assertEquals(200.seconds, summary.ridingTime)
        assertEquals(200, summary.averagePowerWatts)
        assertEquals(200, summary.normalizedPowerWatts)
        assertEquals(40, summary.workKilojoules)
        assertNull(summary.averageHeartRateBpm)
    }

    @Test
    fun `normalized power weighs hard efforts above the average`() {
        val samples = (0 until 600).map { RideSample(it * 1000L, powerWatts = if (it / 60 % 2 == 0) 100 else 300) }
        val summary = RideSummary.of(samples)

        assertEquals(200, summary.averagePowerWatts)
        assertEquals(true, summary.normalizedPowerWatts!! > 220)
    }

    @Test
    fun `empty ride has no values`() {
        assertNull(RideSummary.of(emptyList()).averagePowerWatts)
    }
}
