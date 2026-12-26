package io.github.tobiwan88.velopace.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class RideStatsTest {
    @Test
    fun `best efforts find the hardest stretch and only fit windows the ride lasted`() {
        val samples = samples(0 until 600) { if (it in 100 until 160) 400 else 150 }

        val bests = RideStats.of(samples, ftpWatts = 250).bestWatts

        assertEquals(400, bests[5.seconds])
        assertEquals(400, bests[1.minutes])
        assertEquals(275, bests[2.minutes])
        assertEquals(175, bests[10.minutes])
        assertNull(bests[20.minutes])
    }

    @Test
    fun `a pause counts as no power in a best effort and not as riding time`() {
        val samples = samples((0 until 30) + (60 until 90)) { 300 }

        val stats = RideStats.of(samples, ftpWatts = 250)

        assertEquals(300, stats.bestWatts[30.seconds])
        assertEquals(150, stats.bestWatts[1.minutes])
        assertEquals(58.seconds, stats.ridingTime)
    }

    @Test
    fun `the FTP estimate from a ride and from its kept best efforts agree across a pause`() {
        val samples = samples((0 until 2100) + (2400 until 3300)) { if (it in 1500 until 3000) 200 else 100 }
        val stats = RideStats.of(samples, ftpWatts = 250)

        assertEquals(
            FtpTest.TWENTY_MINUTES.estimateWatts(stats.bestWatts),
            FtpTest.TWENTY_MINUTES.estimateWatts(samples),
        )
    }

    @Test
    fun `hard seconds count power from just below sweet spot`() {
        val samples = samples(0 until 100) { if (it < 40) 220 else 219 }

        assertEquals(40, RideStats.of(samples, ftpWatts = 250).hardSeconds)
    }

    @Test
    fun `the profile shows the ride in slices as percent of FTP`() {
        val samples = samples(0 until 960) { if (it < 480) 125 else 250 }

        val profile = RideStats.of(samples, ftpWatts = 250).profile

        assertEquals(List(24) { 50 } + List(24) { 100 }, profile)
    }

    @Test
    fun `a ride without power has no efforts and no profile`() {
        val stats = RideStats.of(List(120) { RideSample(it * 1000L, heartRateBpm = 130) }, ftpWatts = 250)

        assertEquals(emptyMap(), stats.bestWatts)
        assertEquals(emptyList(), stats.profile)
        assertEquals(119.seconds, stats.ridingTime)
    }

    private fun samples(seconds: Iterable<Int>, watts: (Int) -> Int) =
        seconds.map { RideSample(it * 1000L, powerWatts = watts(it)) }
}
