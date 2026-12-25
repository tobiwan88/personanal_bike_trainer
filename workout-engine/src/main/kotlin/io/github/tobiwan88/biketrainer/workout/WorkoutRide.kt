package io.github.tobiwan88.biketrainer.workout

import io.github.tobiwan88.biketrainer.domain.Ride
import io.github.tobiwan88.biketrainer.domain.RideClock
import io.github.tobiwan88.biketrainer.domain.RideState
import io.github.tobiwan88.biketrainer.domain.Trainer
import io.github.tobiwan88.biketrainer.domain.TrainerLoad
import io.github.tobiwan88.biketrainer.domain.Workout
import io.github.tobiwan88.biketrainer.domain.WorkoutOutcome
import io.github.tobiwan88.biketrainer.domain.driveRide
import kotlin.time.Duration
import kotlin.time.TimeSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet

data class WorkoutRideState(
    val playback: WorkoutPlayback,
    val ftpWatts: Int,
    val loadState: LoadState = LoadState.LinkLost,
    /** Switched off, the resistance is released while the plan carries on. */
    val isErgOn: Boolean = true,
    val outcome: WorkoutOutcome = WorkoutOutcome.of(playback.workout, playback.intensityPercent),
) : RideState {
    override val clock: RideClock get() = playback.clock
    override val load: TrainerLoad get() = loadState.load
    override val isFinished: Boolean get() = playback.isFinished
}

class WorkoutRide(
    private val trainer: Trainer,
    workout: Workout,
    private val ftpWatts: Int,
    private val loadController: LoadController = LoadController(),
    private val timeSource: TimeSource = TimeSource.Monotonic,
    intensityPercent: Int = 100,
) : Ride {
    private val mutableState =
        MutableStateFlow(WorkoutRideState(WorkoutPlayback(workout, intensityPercent = intensityPercent), ftpWatts))
    override val state: StateFlow<WorkoutRideState> = mutableState.asStateFlow()

    override suspend fun run() = trainer.driveRide(timeSource, ::tick)

    override fun pause() = updatePlayback(WorkoutPlayback::pause)

    override fun resume() = updatePlayback(WorkoutPlayback::resume)

    fun skipStep() = updatePlayback(WorkoutPlayback::skipStep)

    fun adjustIntensity(deltaPercent: Int) = updatePlayback { it.adjustIntensity(deltaPercent) }

    fun setErg(isOn: Boolean) = mutableState.update { it.copy(isErgOn = isOn) }

    private fun updatePlayback(change: (WorkoutPlayback) -> WorkoutPlayback) =
        mutableState.update { it.copy(playback = change(it.playback)) }

    private fun tick(elapsed: Duration, linkReady: Boolean): Boolean {
        val telemetry = trainer.telemetry.value
        val next = mutableState.updateAndGet { current ->
            val playback = current.playback.advance(elapsed, linkReady, telemetry.isPedaling)
            val target = if (current.isErgOn) playback.targetLoad(ftpWatts) else TrainerLoad.Free
            val loadState = loadController.next(current.loadState, target, linkReady, telemetry, elapsed)
            val outcome = current.outcome.record(
                current.playback.step.target,
                playback.position - current.playback.position,
                current.isErgOn,
                isReleased = loadState is LoadState.CadenceProtection || loadState == LoadState.LinkLost,
                intensityPercent = playback.intensityPercent,
            )
            current.copy(playback = playback, loadState = loadState, outcome = outcome)
        }
        trainer.apply(next.load)
        return next.isFinished
    }
}
