package io.github.tobiwan88.velopace.trainer

import io.github.tobiwan88.velopace.domain.Trainer
import io.github.tobiwan88.velopace.domain.TrainerCapabilities
import io.github.tobiwan88.velopace.domain.TrainerLink
import io.github.tobiwan88.velopace.domain.TrainerLoad
import io.github.tobiwan88.velopace.domain.TrainerTelemetry
import io.github.tobiwan88.velopace.gatt.ReconnectBackoff
import java.io.IOException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Keeps a session with a trainer open, and releases the resistance before letting it go. */
class RemoteTrainer(
    private val connect: suspend () -> TrainerSession,
    private val backoff: ReconnectBackoff = ReconnectBackoff(),
) : Trainer {
    private val mutableLink = MutableStateFlow(TrainerLink.CONNECTING)
    override val link: StateFlow<TrainerLink> = mutableLink.asStateFlow()

    private val mutableTelemetry = MutableStateFlow(TrainerTelemetry())
    override val telemetry: StateFlow<TrainerTelemetry> = mutableTelemetry.asStateFlow()

    private val mutableCapabilities = MutableStateFlow(TrainerCapabilities())
    override val capabilities: StateFlow<TrainerCapabilities> = mutableCapabilities.asStateFlow()

    private val requestedLoad = MutableStateFlow<TrainerLoad>(TrainerLoad.Free)

    override fun apply(load: TrainerLoad) {
        if (link.value == TrainerLink.READY) requestedLoad.value = load
    }

    override suspend fun stayConnected(): Nothing {
        var retryDelay: Duration? = null
        while (true) {
            mutableLink.value = TrainerLink.CONNECTING
            try {
                openSession().use { session ->
                    try {
                        session.takeControl()
                        mutableCapabilities.value = session.capabilities
                        requestedLoad.value = TrainerLoad.Free
                        retryDelay = null
                        exchangeUntilLost(session)
                    } catch (cancellation: CancellationException) {
                        withContext(NonCancellable) { releaseBeforeDisconnect(session) }
                        throw cancellation
                    }
                }
            } catch (_: IOException) {
                // Lost or unreachable: retried below.
            } finally {
                mutableLink.value = TrainerLink.LOST
                mutableTelemetry.value = TrainerTelemetry()
            }
            retryDelay = backoff.after(retryDelay)
            delay(retryDelay)
        }
    }

    private suspend fun openSession(): TrainerSession =
        withTimeoutOrNull(CONNECT_TIMEOUT) { connect() } ?: throw IOException("Connecting timed out")

    private suspend fun exchangeUntilLost(session: TrainerSession): Nothing = coroutineScope {
        launch {
            session.telemetry.collectLatest {
                if (session.hasCompleteTelemetry) mutableTelemetry.value = it else mergeTelemetry(it)
                mutableLink.value = TrainerLink.READY
                delay(TELEMETRY_SILENCE)
                mutableTelemetry.update(TrainerTelemetry::asStandstill)
            }
        }
        requestedLoad.collect {
            session.apply(it)
            mutableCapabilities.value = session.capabilities
        }
    }

    private suspend fun releaseBeforeDisconnect(session: TrainerSession) {
        try {
            session.apply(TrainerLoad.Free)
        } catch (_: IOException) {
            return
        }
    }

    private fun mergeTelemetry(update: TrainerTelemetry) {
        val previous = mutableTelemetry.value
        mutableTelemetry.value = TrainerTelemetry(
            powerWatts = update.powerWatts ?: previous.powerWatts,
            cadenceRpm = update.cadenceRpm ?: previous.cadenceRpm,
            speedKph = update.speedKph ?: previous.speedKph,
            heartRateBpm = update.heartRateBpm ?: previous.heartRateBpm,
        )
    }

    private companion object {
        val CONNECT_TIMEOUT = 10.seconds
        val TELEMETRY_SILENCE = 4.seconds
    }
}

private fun TrainerTelemetry.asStandstill() =
    copy(powerWatts = powerWatts?.let { 0 }, cadenceRpm = cadenceRpm?.let { 0.0 }, speedKph = speedKph?.let { 0.0 })
