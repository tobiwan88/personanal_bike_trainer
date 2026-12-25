package io.github.tobiwan88.biketrainer.domain

import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first

interface Ride {
    val state: StateFlow<RideState>

    suspend fun run()

    fun pause()

    fun resume()
}

interface RideState {
    val clock: RideClock
    val load: TrainerLoad
    val isFinished: Boolean
    val speedKph: Double? get() = null
    val distanceMeters: Double? get() = null
    val gradePercent: Double? get() = null
}

/** Calls [tick] regularly from the first connection until it returns true, then releases the trainer. */
suspend fun Trainer.driveRide(timeSource: TimeSource, tick: (elapsed: Duration, linkReady: Boolean) -> Boolean) {
    try {
        link.first { it == TrainerLink.READY }
        var lastTick: TimeMark = timeSource.markNow()
        do {
            delay(TICK)
            val elapsed = lastTick.elapsedNow()
            lastTick += elapsed
            val isFinished = tick(elapsed, link.value == TrainerLink.READY)
        } while (!isFinished)
    } finally {
        apply(TrainerLoad.Free)
    }
}

private val TICK = 500.milliseconds
