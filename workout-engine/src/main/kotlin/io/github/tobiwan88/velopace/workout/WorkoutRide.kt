package io.github.tobiwan88.velopace.workout

import io.github.tobiwan88.velopace.domain.FtpTest
import io.github.tobiwan88.velopace.domain.Ride
import io.github.tobiwan88.velopace.domain.RideClock
import io.github.tobiwan88.velopace.domain.RideState
import io.github.tobiwan88.velopace.domain.Trainer
import io.github.tobiwan88.velopace.domain.TrainerLoad
import io.github.tobiwan88.velopace.domain.Workout
import io.github.tobiwan88.velopace.domain.WorkoutOutcome
import io.github.tobiwan88.velopace.domain.driveRide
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
    /** Null unless the ride is an FTP test. */
    val testEffort: FtpTestEffort? = null,
    val coach: LiveCoach = LiveCoach(),
    val cadenceCoach: CadenceCoach? = null,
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
    ftpTest: FtpTest? = null,
    cadencePlan: CadencePlan? = null,
) : Ride {
    private val mutableState = MutableStateFlow(
        WorkoutRideState(
            WorkoutPlayback(workout, intensityPercent = intensityPercent),
            ftpWatts,
            testEffort = ftpTest?.let(FtpTestEffort::of),
            cadenceCoach = if (ftpTest == null) cadencePlan?.let { CadenceCoach(it) } else null,
        ),
    )
    override val state: StateFlow<WorkoutRideState> = mutableState.asStateFlow()

    private val pacedTarget = PacedTarget(ftpWatts)

    override suspend fun run() = trainer.driveRide(timeSource, ::tick)

    override fun pause() = updatePlayback(WorkoutPlayback::pause)

    override fun resume() = updatePlayback(WorkoutPlayback::resume)

    fun skipStep() = mutableState.update {
        it.copy(coach = it.coach.interrupt(), playback = it.playback.skipStep(), testEffort = it.testEffort?.skip(it.playback))
    }

    fun adjustIntensity(deltaPercent: Int) = updatePlayback { it.adjustIntensity(deltaPercent) }

    fun setErg(isOn: Boolean) = mutableState.update { it.copy(isErgOn = isOn, coach = it.coach.interrupt()) }

    fun answerCoach(accept: Boolean) = mutableState.update { it.answerCoach(accept) }

    private fun updatePlayback(change: (WorkoutPlayback) -> WorkoutPlayback) =
        mutableState.update { it.copy(playback = change(it.playback), coach = it.coach.interrupt()) }

    private fun tick(elapsed: Duration, linkReady: Boolean): Boolean {
        val telemetry = trainer.telemetry.value
        val canHoldTarget = trainer.capabilities.value.targetPower
        val isPacedMet = pacedTarget.isMet(state.value.playback, telemetry.powerWatts, elapsed)
        val next = mutableState.updateAndGet { current ->
            val playback = current.playback.advance(elapsed, linkReady, telemetry.isPedaling)
            val isHeld = current.isErgOn && canHoldTarget
            val target = if (isHeld) playback.targetLoad(ftpWatts) else TrainerLoad.Free
            val loadState = loadController.next(current.loadState, target, linkReady, telemetry, elapsed)
            val isErgRidden = loadState !is LoadState.CadenceProtection && loadState != LoadState.LinkLost
            val isRidden = if (canHoldTarget) isErgRidden else isPacedMet
            val outcome = current.outcome.record(
                current.playback.step.target,
                playback.position - current.playback.position,
                // A trainer without ERG says nothing about what the rider chose.
                isErgOff = !current.isErgOn && canHoldTarget,
                isRidden = isRidden,
                intensityPercent = playback.intensityPercent,
            )
            val testEffort = current.testEffort?.record(
                current.playback.position,
                playback,
                elapsed,
                isMet = if (isHeld) isErgRidden else isPacedMet == true,
            )
            val coach = current.coach.observe(current, playback, loadState, telemetry, elapsed)
            val cadenceCoach = current.cadenceCoach?.observe(playback, loadState, telemetry, elapsed)
            current.copy(playback = playback, loadState = loadState, outcome = outcome, testEffort = testEffort, coach = coach, cadenceCoach = cadenceCoach)
        }
        trainer.apply(next.load)
        return next.isFinished
    }
}
