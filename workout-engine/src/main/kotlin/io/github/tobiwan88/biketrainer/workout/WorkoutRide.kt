package io.github.tobiwan88.biketrainer.workout

import io.github.tobiwan88.biketrainer.domain.Trainer
import io.github.tobiwan88.biketrainer.domain.TrainerLink
import io.github.tobiwan88.biketrainer.domain.TrainerLoad
import io.github.tobiwan88.biketrainer.domain.Workout
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet

data class WorkoutRideState(
    val playback: WorkoutPlayback,
    val loadState: LoadState = LoadState.LinkLost,
)

class WorkoutRide(
    private val trainer: Trainer,
    workout: Workout,
    private val ftpWatts: Int,
    private val loadController: LoadController = LoadController(),
    private val timeSource: TimeSource = TimeSource.Monotonic,
) {
    private val mutableState = MutableStateFlow(WorkoutRideState(WorkoutPlayback(workout)))
    val state: StateFlow<WorkoutRideState> = mutableState.asStateFlow()

    suspend fun run() {
        try {
            var lastTick: TimeMark = timeSource.markNow()
            while (!state.value.playback.isFinished) {
                delay(TICK)
                val elapsed = lastTick.elapsedNow()
                lastTick += elapsed
                tick(elapsed)
            }
        } finally {
            trainer.apply(TrainerLoad.Free)
        }
    }

    fun pause() = updatePlayback(WorkoutPlayback::pause)

    fun resume() = updatePlayback(WorkoutPlayback::resume)

    fun skipStep() = updatePlayback(WorkoutPlayback::skipStep)

    fun adjustIntensity(deltaPercent: Int) = updatePlayback { it.adjustIntensity(deltaPercent) }

    private fun updatePlayback(change: (WorkoutPlayback) -> WorkoutPlayback) =
        mutableState.update { it.copy(playback = change(it.playback)) }

    private fun tick(elapsed: Duration) {
        val linkReady = trainer.link.value == TrainerLink.READY
        val telemetry = trainer.telemetry.value
        val next = mutableState.updateAndGet { current ->
            val playback = current.playback.advance(elapsed, linkReady)
            val target = playback.targetLoad(ftpWatts)
            WorkoutRideState(playback, loadController.next(current.loadState, target, linkReady, telemetry, elapsed))
        }
        trainer.apply(next.loadState.load)
    }

    private companion object {
        val TICK = 500.milliseconds
    }
}
