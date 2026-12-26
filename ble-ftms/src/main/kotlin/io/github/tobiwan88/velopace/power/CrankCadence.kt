package io.github.tobiwan88.velopace.power

import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/** Cadence from one crank count to the next. Null until the crank has been seen to turn. */
internal class CrankCadence(private val timeSource: TimeSource) {
    private var previous: CrankData? = null
    private var lastTurn: TimeMark? = null
    private var rpm: Double? = null

    fun next(crank: CrankData): Double? {
        val before = previous
        previous = crank
        if (before == null) return null
        val turns = (crank.revolutions - before.revolutions) and 0xFFFF
        val ticks = (crank.lastEventTime - before.lastEventTime) and 0xFFFF
        val hasStood = lastTurn?.let { it.elapsedNow() > STANDSTILL } ?: false
        if (turns == 0 || ticks == 0) {
            if (hasStood) rpm = 0.0
            return rpm
        }
        lastTurn = timeSource.markNow()
        // After a stop the event time may have wrapped around, so the first turn only starts over.
        if (!hasStood) rpm = (turns * 60.0 * TICKS_PER_SECOND / ticks).takeIf { it <= FASTEST_RPM } ?: rpm
        return rpm
    }

    private companion object {
        const val TICKS_PER_SECOND = 1024
        const val FASTEST_RPM = 250
        val STANDSTILL = 3.seconds
    }
}
