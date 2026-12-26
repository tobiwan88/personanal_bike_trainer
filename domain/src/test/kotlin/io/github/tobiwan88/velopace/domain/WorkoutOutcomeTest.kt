package io.github.tobiwan88.velopace.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class WorkoutOutcomeTest {
    private val hard = StepTarget.FtpPercent(95.0)
    private val start = WorkoutOutcome(100, 10.minutes)

    private fun WorkoutOutcome.ride(time: Duration, intensity: Int = 100, isReleased: Boolean = false) =
        record(hard, time, isErgOff = false, isRidden = !isReleased, intensity)

    @Test
    fun `easing off counts from a minute in all`() {
        val brief = start.ride(30.seconds, intensity = 90).ride(1.minutes)

        assertEquals(0, brief.intensityDropPercent)
        assertEquals(10, brief.ride(30.seconds, intensity = 90).intensityDropPercent)
    }

    @Test
    fun `a workout is done with three quarters of its hard work`() {
        assertFalse(WorkoutOutcome.isHardWorkDone(10.minutes, ridden = 7.minutes, ergOff = Duration.ZERO))
        assertTrue(WorkoutOutcome.isHardWorkDone(10.minutes, ridden = 7.minutes, ergOff = 30.seconds))
    }

    @Test
    fun `time nothing tells about leaves the outcome unmeasured from a minute on`() {
        val brief = start.record(hard, 59.seconds, isErgOff = false, isRidden = null, 100)

        assertTrue(brief.isMeasured)
        assertFalse(brief.record(hard, 1.seconds, isErgOff = false, isRidden = null, 100).isMeasured)
    }

    @Test
    fun `released time is neither ridden nor ridden with ERG off`() {
        val outcome = start.ride(30.seconds).ride(20.seconds, isReleased = true)

        assertEquals(30.seconds, outcome.hardRidden)
        assertEquals(Duration.ZERO, outcome.hardErgOff)
    }
}
