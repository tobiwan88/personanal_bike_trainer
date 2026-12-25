package io.github.tobiwan88.biketrainer.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class WorkoutOutcomeTest {
    private val hard = StepTarget.FtpPercent(95.0)
    private val start = WorkoutOutcome(100, 10.minutes)

    private fun WorkoutOutcome.ride(time: Duration, intensity: Int = 100, isReleased: Boolean = false) =
        record(hard, time, isErgOn = true, isReleased, intensity)

    @Test
    fun `easing off counts from a minute in all`() {
        val brief = start.ride(30.seconds, intensity = 90).ride(1.minutes)

        assertEquals(0, brief.intensityDropPercent)
        assertEquals(10, brief.ride(30.seconds, intensity = 90).intensityDropPercent)
    }

    @Test
    fun `released time is neither ridden nor ridden with ERG off`() {
        val outcome = start.ride(30.seconds).ride(20.seconds, isReleased = true)

        assertEquals(30.seconds, outcome.hardRidden)
        assertEquals(Duration.ZERO, outcome.hardErgOff)
    }
}
