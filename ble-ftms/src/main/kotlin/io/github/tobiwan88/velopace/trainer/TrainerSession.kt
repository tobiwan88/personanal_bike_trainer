package io.github.tobiwan88.velopace.trainer

import io.github.tobiwan88.velopace.domain.TrainerCapabilities
import io.github.tobiwan88.velopace.domain.TrainerLoad
import io.github.tobiwan88.velopace.domain.TrainerTelemetry
import java.io.IOException
import kotlinx.coroutines.flow.Flow

/** One connection to a trainer, in whatever protocol it speaks. */
interface TrainerSession : AutoCloseable {
    /** Never completes; throws [IOException] when the link is lost. */
    val telemetry: Flow<TrainerTelemetry>

    /** Each [telemetry] value holds all the trainer reports, so a missing one is unknown and not unchanged. */
    val hasCompleteTelemetry: Boolean get() = false

    /** Known once [takeControl] returned, and may shrink when the trainer refuses something. */
    val capabilities: TrainerCapabilities

    /** Takes control and releases the resistance, the release as early as the protocol allows. */
    suspend fun takeControl()

    /**
     * Releases the resistance where the trainer cannot or will not set [load].
     * Not cancellable while a request is in flight, so that a release never overlaps with one.
     */
    suspend fun apply(load: TrainerLoad)
}

/** The trainer did not take a target power. Thrown by [TrainerSession.apply], to be taken over again. */
internal class TargetRefusedException : IOException("The target power was refused")
