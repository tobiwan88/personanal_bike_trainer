package io.github.tobiwan88.biketrainer.workout.plan

import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes
import kotlin.time.DurationUnit

class CriticalPowerTest {
    private val all = CriticalPower.WINDOWS

    private fun model(power: Int, reserve: Int, windows: List<kotlin.time.Duration> = all) =
        windows.associateWith { (power + reserve / it.toDouble(DurationUnit.SECONDS)).roundToInt() }

    @Test
    fun `finds the model behind all-out efforts of different lengths`() {
        val fit = CriticalPower.fit(model(power = 240, reserve = 18_000))!!

        assertEquals(240, fit.watts)
        assertEquals(18_000.0, fit.reserveJoules.toDouble(), absoluteTolerance = 500.0)
    }

    @Test
    fun `needs efforts of three lengths`() {
        assertNull(CriticalPower.fit(model(240, 18_000, all.take(2))))
        assertNull(CriticalPower.fit(emptyMap()))
    }

    @Test
    fun `refuses efforts that do not look all out`() {
        // Steady riding: the same power over every length leaves nothing above it.
        assertNull(CriticalPower.fit(all.associateWith { 200 }))
        // One length far off the others.
        assertNull(CriticalPower.fit(model(240, 18_000) + (5.minutes to 200)))
        // The last minutes of a ramp test fall off in a straight line, not along the model.
        assertNull(CriticalPower.fit(mapOf(2.minutes to 292, 5.minutes to 270, 10.minutes to 232)))
        // More above it than riders have.
        assertNull(CriticalPower.fit(model(150, 60_000)))
    }
}
