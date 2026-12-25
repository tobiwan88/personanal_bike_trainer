package io.github.tobiwan88.biketrainer.domain

import kotlinx.coroutines.flow.StateFlow

interface Trainer {
    val link: StateFlow<TrainerLink>
    val telemetry: StateFlow<TrainerTelemetry>

    fun apply(load: TrainerLoad)

    suspend fun stayConnected(): Nothing
}

enum class TrainerLink { CONNECTING, READY, LOST }

sealed interface TrainerLoad {
    data object Free : TrainerLoad
    data class TargetPower(val watts: Int) : TrainerLoad
    data class RoadGrade(val percent: Double) : TrainerLoad
}

data class TrainerTelemetry(
    val powerWatts: Int? = null,
    val cadenceRpm: Double? = null,
    val speedKph: Double? = null,
    val heartRateBpm: Int? = null,
)
