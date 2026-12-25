package io.github.tobiwan88.biketrainer.workout

import io.github.tobiwan88.biketrainer.domain.TrainerLoad
import kotlin.math.roundToInt
import kotlin.time.Duration

sealed interface LoadState {
    val load: TrainerLoad

    data object LinkLost : LoadState {
        override val load = TrainerLoad.Free
    }

    data class Direct(override val load: TrainerLoad) : LoadState

    data class PowerRamp(
        val fromWatts: Int,
        val toWatts: Int,
        val duration: Duration,
        val elapsed: Duration = Duration.ZERO,
    ) : LoadState {
        override val load: TrainerLoad.TargetPower
            get() = TrainerLoad.TargetPower((fromWatts + (toWatts - fromWatts) * (elapsed / duration)).roundToInt())
    }

    data class PowerHold(val watts: Int) : LoadState {
        override val load = TrainerLoad.TargetPower(watts)
    }

    data class CadenceProtection(val recoveredFor: Duration = Duration.ZERO) : LoadState {
        override val load = TrainerLoad.Free
    }
}
