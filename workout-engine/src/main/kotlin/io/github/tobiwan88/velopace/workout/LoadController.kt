package io.github.tobiwan88.velopace.workout

import io.github.tobiwan88.velopace.domain.TrainerLoad
import io.github.tobiwan88.velopace.domain.TrainerTelemetry
import kotlin.math.abs
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

data class ErgProtection(
    val releaseBelowRpm: Double = 45.0,
    val recoverAtRpm: Double = 55.0,
    val recoveryTime: Duration = 2.seconds,
    val struggleTime: Duration = 2.seconds,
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
        val cadence = telemetry.validCadence
        if (cadence != null && cadence < protection.releaseBelowRpm) return LoadState.CadenceProtection()

        return when (state) {
            is LoadState.CadenceProtection -> recover(state, targetWatts, telemetry, elapsed)
            is LoadState.PowerRamp -> continueRamp(state, targetWatts, elapsed)
            is LoadState.PowerHold -> guardHold(state, targetWatts, telemetry, elapsed)
            is LoadState.Direct, LoadState.LinkLost -> approach(telemetry.powerWatts ?: 0, targetWatts)
        }
    }

    /** A slow deliberate drill at full power should not trip protection. First ease a sustained
     * shortfall in the low-cadence band. Below the release threshold always let go immediately.
     */
    private fun guardHold(state: LoadState.PowerHold, targetWatts: Int, telemetry: TrainerTelemetry, elapsed: Duration): LoadState {
        val cadence = telemetry.validCadence
        val power = telemetry.powerWatts
        val struggling = cadence != null && cadence < protection.recoverAtRpm &&
            power != null && power in 0 until targetWatts * 9 / 10
        if (!struggling || elapsed > 1.seconds) {
            return approach(state.watts, targetWatts)
        }
        val duration = state.strugglingFor + elapsed
        if (duration >= protection.struggleTime) {
            return LoadState.CadenceProtection(reliefWatts = minOf(state.watts, targetWatts) * 3 / 4)
        }
        return state.copy(watts = minOf(state.watts, targetWatts), strugglingFor = duration)
    }

    private fun recover(
        state: LoadState.CadenceProtection,
        targetWatts: Int,
        telemetry: TrainerTelemetry,
        elapsed: Duration,
    ): LoadState {
        val cadence = telemetry.validCadence ?: return recoverWithoutCadence(state, targetWatts, telemetry, elapsed)
        val relief = state.reliefWatts?.coerceAtMost(targetWatts)
        val recoveredFor = if (cadence >= protection.recoverAtRpm && elapsed <= 1.seconds) state.recoveredFor + elapsed else Duration.ZERO
        return if (recoveredFor < protection.recoveryTime) {
            LoadState.CadenceProtection(recoveredFor, relief)
        } else {
            approach((telemetry.powerWatts ?: 0).coerceIn(0, targetWatts), targetWatts)
        }
    }

    /** A disconnected cadence sensor must not lock a rider out of ERG forever. Require
     * continued positive power under free resistance before ramping back from measured watts.
     */
    private fun recoverWithoutCadence(
        state: LoadState.CadenceProtection,
        targetWatts: Int,
        telemetry: TrainerTelemetry,
        elapsed: Duration,
    ): LoadState {
        val watts = telemetry.powerWatts ?: return LoadState.CadenceProtection()
        if (telemetry.cadenceRpm != null || watts <= 0 || elapsed > 1.seconds) return LoadState.CadenceProtection()
        val pedalling = state.powerOnlyFor + elapsed
        return if (pedalling >= 5.seconds) {
            approach(watts.coerceAtMost(targetWatts), targetWatts)
        } else {
            LoadState.CadenceProtection(powerOnlyFor = pedalling)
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
