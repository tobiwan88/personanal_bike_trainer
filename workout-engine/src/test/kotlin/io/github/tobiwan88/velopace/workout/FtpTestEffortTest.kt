package io.github.tobiwan88.velopace.workout

import io.github.tobiwan88.velopace.domain.FtpTest
import io.github.tobiwan88.velopace.workout.plan.WorkoutCatalogue
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class FtpTestEffortTest {
    /** A test as ridden, second by second. */
    private class RiddenTest(test: FtpTest) {
        var playback = WorkoutPlayback(WorkoutCatalogue.ftpTest(test))
        var effort = FtpTestEffort.of(test)

        val isCompleted get() = effort.isCompleted

        fun ride(time: Duration, isPedaling: Boolean = true) = apply {
            repeat(time.inWholeSeconds.toInt()) {
                val before = playback
                playback = playback.advance(1.seconds, linkReady = true, isPedaling)
                effort = effort.record(before.position, playback, 1.seconds, isMet = true)
            }
        }

        fun pause(time: Duration = 1.seconds) = apply {
            playback = playback.pause()
            ride(time)
            playback = playback.resume()
        }

        fun skip() = apply {
            effort = effort.skip(playback)
            playback = playback.skipStep()
        }
    }

    private fun twentyMinutes() = RiddenTest(FtpTest.TWENTY_MINUTES)

    private fun ramp() = RiddenTest(FtpTest.RAMP)

    @Test
    fun `the 20 minute effort is complete once ridden to its end`() {
        assertFalse(twentyMinutes().ride(50.minutes - 1.seconds).isCompleted)
        assertTrue(twentyMinutes().ride(50.minutes).isCompleted)
    }

    @Test
    fun `a pause or a stop inside the effort spoils it, a short coast does not`() {
        assertFalse(twentyMinutes().ride(40.minutes).pause().ride(15.minutes).isCompleted)
        assertFalse(twentyMinutes().ride(40.minutes).ride(20.seconds, isPedaling = false).ride(15.minutes).isCompleted)
        assertTrue(twentyMinutes().ride(40.minutes).ride(6.seconds, isPedaling = false).ride(15.minutes).isCompleted)
    }

    @Test
    fun `pauses and skips before and after the effort do not matter`() {
        val test = twentyMinutes().ride(16.minutes).pause().skip()

        assertTrue(test.skip().ride(20.minutes).pause().skip().isCompleted)
    }

    @Test
    fun `skipping into or out of the effort spoils it`() {
        assertFalse(twentyMinutes().ride(45.minutes).skip().ride(10.minutes).isCompleted)
        assertFalse(twentyMinutes().ride(30.minutes).skip().ride(5.minutes).isCompleted)
    }

    @Test
    fun `after eight steps the first stop or pause of more than five seconds ends the ramp`() {
        assertFalse(ramp().ride(14.minutes).ride(6.seconds, isPedaling = false).effort.isOver)
        assertFalse(ramp().ride(14.minutes).pause().effort.isOver)

        val stopped = ramp().ride(14.minutes).ride(9.seconds, isPedaling = false)

        assertTrue(stopped.effort.isOver)
        assertTrue(stopped.ride(1.minutes).pause().skip().isCompleted)
        assertTrue(ramp().ride(14.minutes).pause(6.seconds).effort.isOver)
    }

    @Test
    fun `a ramp needs eight steps, after which stopping is how it ends`() {
        assertFalse(ramp().ride(13.minutes - 1.seconds).isCompleted)
        assertTrue(ramp().ride(13.minutes).isCompleted)
        assertTrue(ramp().ride(15.minutes).ride(1.minutes, isPedaling = false).pause().isCompleted)
        assertFalse(ramp().ride(8.minutes).pause().ride(10.minutes).isCompleted)
        assertFalse(ramp().ride(15.minutes).skip().isCompleted)
    }
}
