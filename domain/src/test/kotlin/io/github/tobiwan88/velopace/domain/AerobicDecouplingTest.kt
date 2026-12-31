package io.github.tobiwan88.velopace.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class AerobicDecouplingTest {
    private val steady = List(25 * 60) { second ->
        val hr = when {
            second < 300 -> 80
            second < 900 -> 120
            else -> 132
        }
        RideSample(second * 1000L, powerWatts = 150, heartRateBpm = hr)
    }

    @Test
    fun `compares equal halves after warm-up with positive drift for rising pulse`() {
        val result = assertNotNull(aerobicDecoupling(steady, 200))
        assertEquals(20, result.minutes)
        assertEquals(1.25, result.firstRatio, 0.001)
        assertEquals(150.0 / 132, result.secondRatio, 0.001)
        assertEquals(9.09, result.percent, 0.01)
        assertEquals(0.0, aerobicDecoupling(steady.map { it.copy(heartRateBpm = 120) }, 200)?.percent)
    }

    @Test
    fun `no score across a pause, missing measurement or incomplete block`() {
        assertNull(aerobicDecoupling(steady.dropLast(1), 200))
        assertNull(aerobicDecoupling(steady.map { it.copy(heartRateBpm = null) }, 200))
        val first = steady.take(900)
        val last = steady.drop(901)
        assertNull(aerobicDecoupling(first + steady[900].copy(powerWatts = null) + last, 200))
        assertNull(aerobicDecoupling(first + steady[900].copy(heartRateBpm = 0) + last, 200))
        assertNull(aerobicDecoupling(first + steady.drop(900).map { it.copy(recordedAtMs = it.recordedAtMs + 9000L) }, 200))
    }

    @Test
    fun `exclude hard and alternating efforts even with the same average power`() {
        assertNull(aerobicDecoupling(steady, 150))
        for (length in listOf(15, 60, 300)) {
            val intervals = steady.mapIndexed { i, sample ->
                sample.copy(powerWatts = if (i / length % 2 == 0) 100 else 160)
            }
            assertNull(aerobicDecoupling(intervals, 200))
        }
    }

    @Test
    fun `select the longer steady segment after an interruption`() {
        val longer = List(24 * 60) { RideSample((it + 1600) * 1000L, 130, heartRateBpm = 130) }
        val result = assertNotNull(aerobicDecoupling(steady + longer, 200))
        assertEquals(24, result.minutes)
        assertEquals(0.0, result.percent)
    }
}
