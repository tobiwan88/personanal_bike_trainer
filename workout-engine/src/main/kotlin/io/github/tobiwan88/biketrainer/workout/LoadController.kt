package io.github.tobiwan88.biketrainer.workout

import io.github.tobiwan88.biketrainer.domain.TrainerLoad
import io.github.tobiwan88.biketrainer.domain.TrainerTelemetry
import kotlin.math.abs
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

data class ErgProtection(
    val releaseBelowRpm: Double = 45.0,
    val recoverAtRpm: Double = 55.0,
    val recoveryTime: Duration = 2.seconds,
    val rampAboveWatts: Int = 20,
    val rampWattsPerSecond: Int = 50,
    val rampDuration: ClosedRange<Duration> = 2.seconds..4.seconds,
)

class LoadController(private val protection: ErgProtection = ErgProtection()) {
    fun next(
        state: LoadState,
        target: TrainerLoad,
        linkReady: Boolean,
        telemetry: TrainerTelemetry,
        elapsed: Duration,
    ): LoadState = when {
        !linkReady -> LoadState.LinkLost
        target is TrainerLoad.TargetPower -> nextPowerState(state, target.watts, telemetry, elapsed)
        else -> LoadState.Direct(target)
    }

    private fun nextPowerState(
        state: LoadState,
        targetWatts: Int,
        telemetry: TrainerTelemetry,
        elapsed: Duration,
    ): LoadState {
        val cadence = telemetry.cadenceRpm
        if (cadence != null && cadence < protection.releaseBelowRpm) return LoadState.CadenceProtection()

        return when (state) {
            is LoadState.CadenceProtection -> recover(state, targetWatts, telemetry, elapsed)
            is LoadState.PowerRamp -> continueRamp(state, targetWatts, elapsed)
            is LoadState.PowerHold -> approach(state.watts, targetWatts)
            is LoadState.Direct, LoadState.LinkLost -> approach(telemetry.powerWatts ?: 0, targetWatts)
        }
    }

    private fun recover(
        state: LoadState.CadenceProtection,
        targetWatts: Int,
        telemetry: TrainerTelemetry,
        elapsed: Duration,
    ): LoadState {
        val cadence = telemetry.cadenceRpm ?: 0.0
        if (cadence < protection.recoverAtRpm) return LoadState.CadenceProtection()
        val recoveredFor = state.recoveredFor + elapsed
        return if (recoveredFor < protection.recoveryTime) {
            LoadState.CadenceProtection(recoveredFor)
        } else {
            approach(telemetry.powerWatts ?: 0, targetWatts)
        }
    }

    private fun continueRamp(state: LoadState.PowerRamp, targetWatts: Int, elapsed: Duration): LoadState {
        if (isJump(state.toWatts, targetWatts)) return approach(state.load.watts, targetWatts)
        val rampElapsed = state.elapsed + elapsed
        return if (rampElapsed >= state.duration) {
            LoadState.PowerHold(targetWatts)
        } else {
            state.copy(toWatts = targetWatts, elapsed = rampElapsed)
        }
    }

    private fun approach(fromWatts: Int, targetWatts: Int): LoadState {
        if (!isJump(fromWatts, targetWatts)) return LoadState.PowerHold(targetWatts)
        val duration = (abs(targetWatts - fromWatts).toDouble() / protection.rampWattsPerSecond).seconds
        return LoadState.PowerRamp(fromWatts, targetWatts, duration.coerceIn(protection.rampDuration))
    }

    private fun isJump(fromWatts: Int, toWatts: Int) = abs(toWatts - fromWatts) > protection.rampAboveWatts
}
