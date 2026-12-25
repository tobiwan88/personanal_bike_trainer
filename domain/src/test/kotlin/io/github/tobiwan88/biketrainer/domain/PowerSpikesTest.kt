package io.github.tobiwan88.biketrainer.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class PowerSpikesTest {
    private fun samples(watts: List<Int?>) = watts.mapIndexed { second, it -> RideSample(second * 1000L, powerWatts = it) }

    @Test
    fun `spikes of a second or two take the power around them`() {
        val power = List(20) { 150 }.toMutableList()
        power[0] = 1800
        power[7] = 2000
        power[8] = 1600
        power[19] = 900

        assertEquals(List(20) { 150 }, samples(power).powerWithoutSpikes().toList())
    }

    @Test
    fun `sprints, steps and small jumps stay`() {
        val power = List(5) { 150 } + List(5) { 800 } + List(5) { 150 } + listOf(400, 150, 150)

        assertEquals(power, samples(power).powerWithoutSpikes().toList())
    }

    @Test
    fun `no power reads as none`() {
        assertEquals(listOf(0, 0, 0), samples(listOf(null, null, null)).powerWithoutSpikes().toList())
    }

    @Test
    fun `a spike moves neither a best effort nor an FTP test`() {
        val power = MutableList(600) { 200 }
        power[300] = 3000

        val stats = RideStats.of(samples(power), ftpWatts = 200)

        assertEquals(200, stats.bestWatts[5.seconds])
        assertEquals(200, stats.bestWatts[1.minutes])
        assertEquals(150, FtpTest.RAMP.estimateWatts(samples(power)))
    }

    @Test
    fun `a ride without power has no best efforts`() {
        val stats = RideStats.of(samples(List(1800) { null }), ftpWatts = 200)

        assertEquals(emptyMap(), stats.bestWatts)
    }

    @Test
    fun `a test estimate from kept best efforts needs a long enough ride`() {
        val bests = mapOf(1.minutes to 300, 20.minutes to 200)

        assertEquals(225, FtpTest.RAMP.estimateWatts(bests, 12.minutes))
        assertEquals(190, FtpTest.TWENTY_MINUTES.estimateWatts(bests, 55.minutes))
        assertNull(FtpTest.TWENTY_MINUTES.estimateWatts(bests, 25.minutes))
        assertNull(FtpTest.RAMP.estimateWatts(emptyMap(), 25.minutes))
    }
}
