package io.github.tobiwan88.velopace.domain

import kotlinx.coroutines.flow.StateFlow

interface Trainer {
    val link: StateFlow<TrainerLink>
    val telemetry: StateFlow<TrainerTelemetry>
    val capabilities: StateFlow<TrainerCapabilities>

    /** Why the link was last lost, as far as known. Never names a device. */
    val lossReason: String? get() = null

    /** A load the trainer cannot set releases the resistance instead. */
    fun apply(load: TrainerLoad)

    suspend fun stayConnected(): Nothing
}

enum class TrainerLink { CONNECTING, READY, LOST }

/** Everything, until a connection finds that the trainer refuses or lacks something. */
data class TrainerCapabilities(
    val targetPower: Boolean = true,
    val roadGrade: Boolean = true,
    /** Spoken to in a protocol that has not been tried on real hardware. */
    val isUntested: Boolean = false,
) {
    val isDisplayOnly: Boolean get() = !targetPower && !roadGrade
}

sealed interface TrainerLoad {
    data object Free : TrainerLoad
    data class TargetPower(val watts: Int) : TrainerLoad
    data class RoadGrade(val percent: Double) : TrainerLoad
}

enum class PowerSource { TRAINER, METER, FALLBACK }

data class TrainerTelemetry(
    val powerWatts: Int? = null,
    val cadenceRpm: Double? = null,
    val speedKph: Double? = null,
    val heartRateBpm: Int? = null,
    val powerSource: PowerSource = PowerSource.TRAINER,
) {
    /** Power stands in for trainers that report no cadence. */
    val isPedaling: Boolean get() = cadenceRpm?.let { it > 0 } ?: ((powerWatts ?: 0) > 0)
}
