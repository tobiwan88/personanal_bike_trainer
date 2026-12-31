package io.github.tobiwan88.velopace.domain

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
        assertEquals(200, summary.weightedPowerWatts)
        assertEquals(40, summary.workKilojoules)
        assertNull(summary.averageHeartRateBpm)
    }

    @Test
    fun `weighted power weighs hard efforts above the average`() {
        val samples = (0 until 600).map { RideSample(it * 1000L, powerWatts = if (it / 60 % 2 == 0) 100 else 300) }
        val summary = RideSummary.of(samples)

        assertEquals(200, summary.averagePowerWatts)
        assertEquals(true, summary.weightedPowerWatts!! > 220)
    }

    @Test
    fun `a short burst of power does not determine the load for an hour of missing readings`() {
        val ride = List(3601) { RideSample(it * 1000L, powerWatts = if (it < 30) 400 else null) }
        assertNull(RideSummary.of(ride).weightedPowerWatts)
        assertNull(RideSummary.trainingLoad(ride, 3600.seconds, 200))
    }

    @Test
    fun `a spike cannot inflate the summary or the stored load`() {
        val ride = List(3601) { RideSample(it * 1000L, powerWatts = if (it == 700) 5000 else 200) }
        val summary = RideSummary.of(ride)
        assertEquals(200, summary.weightedPowerWatts)
        assertEquals(100, summary.trainingLoad(200))
        assertEquals(100, RideSummary.trainingLoad(ride, summary.ridingTime, 200))
    }

    @Test
    fun `power windows restart after pauses and sensor gaps`() {
        val first = List(30) { RideSample(it * 1000L, powerWatts = 100) }
        val second = List(30) { RideSample((it + 31) * 1000L, powerWatts = 300) }
        val paused = second.map { it.copy(recordedAtMs = it.recordedAtMs + 60_000) }
        // Exactly two complete windows, the fourth root of the mean of 100^4 and 300^4.
        assertEquals(253, RideSummary.of(first + paused).weightedPowerWatts)
        assertEquals(253, RideSummary.of(first + second).weightedPowerWatts)
        assertEquals(253, RideSummary.of(first + RideSample(30_000) + second).weightedPowerWatts)
    }

    @Test
    fun `empty ride has no values`() {
        assertNull(RideSummary.of(emptyList()).averagePowerWatts)
    }
}
