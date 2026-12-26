package io.github.tobiwan88.velopace.power

import io.github.tobiwan88.velopace.domain.TrainerCapabilities
import io.github.tobiwan88.velopace.domain.TrainerLoad
import io.github.tobiwan88.velopace.domain.TrainerTelemetry
import io.github.tobiwan88.velopace.trainer.TrainerSession
import kotlin.time.TimeSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.mapNotNull

/** A trainer or roller that only measures. There is no resistance to set or to release. */
internal class PowerSession(
    private val connection: PowerConnection,
    private val timeSource: TimeSource = TimeSource.Monotonic,
) : TrainerSession {
    override val telemetry: Flow<TrainerTelemetry> = flow {
        // Ready once subscribed: some sensors stay quiet until the pedals turn.
        emit(TrainerTelemetry())
        val cadence = CrankCadence(timeSource)
        connection.measurements.mapNotNull(CyclingPowerMeasurement::parse).collect {
            emit(TrainerTelemetry(powerWatts = it.powerWatts, cadenceRpm = it.crank?.let(cadence::next)))
        }
    }

    override val capabilities = TrainerCapabilities(targetPower = false, roadGrade = false)

    override suspend fun takeControl() = Unit

    override suspend fun apply(load: TrainerLoad) = Unit

    override fun close() = connection.close()
}
