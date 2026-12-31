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
import kotlin.time.TimeMark
import kotlin.time.TimeSource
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
    private val timeSource: TimeSource = TimeSource.Monotonic,
) : Trainer {
    private val mutableLink = MutableStateFlow(TrainerLink.CONNECTING)
    override val link: StateFlow<TrainerLink> = mutableLink.asStateFlow()

    private val mutableTelemetry = MutableStateFlow(TrainerTelemetry())
    override val telemetry: StateFlow<TrainerTelemetry> = mutableTelemetry.asStateFlow()

    private val mutableCapabilities = MutableStateFlow(TrainerCapabilities())
    override val capabilities: StateFlow<TrainerCapabilities> = mutableCapabilities.asStateFlow()

    override var lossReason: String? = null
        private set

    private val requestedLoad = MutableStateFlow<TrainerLoad>(TrainerLoad.Free)

    /** Counted here, as each connection gets a new session. */
    private var targetRefusals = 0
    private var refusedWatts = 0

    /** Asking on would only move the resistance up and down. */
    private val isTargetGivenUp get() = targetRefusals >= MAX_TARGET_REFUSALS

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
                        publishCapabilities(session)
                        requestedLoad.value = TrainerLoad.Free
                        // A false positive of the compiler: the backoff reads it after a lost link.
                        @Suppress("ASSIGNED_VALUE_IS_NEVER_READ")
                        retryDelay = null
                        try {
                            exchangeUntilLost(session)
                        } catch (loss: IOException) {
                            // The link may well be up, and the ride may end before the next connection releases.
                            withContext(NonCancellable) { releaseBeforeDisconnect(session) }
                            throw loss
                        }
                    } catch (failure: Throwable) {
                        // An IOException is retried: the exchange has released already, and without control there is no load.
                        if (failure !is IOException) withContext(NonCancellable) { releaseBeforeDisconnect(session) }
                        throw failure
                    }
                }
            } catch (loss: IOException) {
                // Lost or unreachable: retried below.
                lossReason = loss.message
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
            var lastPower: TimeMark? = null
            var lastCadence: TimeMark? = null
            session.telemetry.collectLatest { packet ->
                if (packet.powerWatts != null) lastPower = timeSource.markNow()
                if (packet.cadenceRpm != null) lastCadence = timeSource.markNow()
                if (session.hasCompleteTelemetry) {
                    mutableTelemetry.value = packet
                    mutableLink.value = TrainerLink.READY
                    delay(TELEMETRY_SILENCE)
                } else {
                    mergeTelemetry(packet, lastPower.remaining(), lastCadence.remaining())
                }
                mutableTelemetry.update(TrainerTelemetry::asStandstill)
            }
        }
        requestedLoad.collect {
            apply(session, it)
            publishCapabilities(session)
        }
    }

    private suspend fun apply(session: TrainerSession, requested: TrainerLoad) {
        val load = if (isTargetGivenUp && requested is TrainerLoad.TargetPower) TrainerLoad.Free else requested
        try {
            session.apply(load)
        } catch (refusal: TargetRefusedException) {
            targetRefusals++
            if (load is TrainerLoad.TargetPower) refusedWatts = load.watts
            throw refusal
        }
        // Lower targets are steps on the way up to the refused one, and a release is accepted anyway.
        val isOtherCommand = load is TrainerLoad.RoadGrade ||
            load is TrainerLoad.TargetPower && load.watts >= refusedWatts
        if (isOtherCommand && !isTargetGivenUp) targetRefusals = 0
    }

    private fun publishCapabilities(session: TrainerSession) {
        val offered = session.capabilities
        mutableCapabilities.value = if (isTargetGivenUp) offered.copy(targetPower = false) else offered
    }

    private suspend fun releaseBeforeDisconnect(session: TrainerSession) {
        try {
            session.apply(TrainerLoad.Free)
        } catch (_: IOException) {
            return
        }
    }

    private fun TimeMark?.remaining() = this?.let { TELEMETRY_SILENCE - it.elapsedNow() } ?: Duration.ZERO

    /** Partial FTMS packets must not keep another field alive when its sensor stops reporting.
     * Each new packet cancels these timers and uses the original measurement times.
     */
    private suspend fun mergeTelemetry(update: TrainerTelemetry, powerLeft: Duration, cadenceLeft: Duration) = coroutineScope {
        val previous = mutableTelemetry.value
        val merged = TrainerTelemetry(
            powerWatts = update.powerWatts ?: previous.powerWatts.takeIf { powerLeft.isPositive() },
            cadenceRpm = update.cadenceRpm ?: previous.cadenceRpm.takeIf { cadenceLeft.isPositive() },
            speedKph = update.speedKph ?: previous.speedKph,
            heartRateBpm = update.heartRateBpm ?: previous.heartRateBpm,
        )
        mutableTelemetry.value = merged
        mutableLink.value = TrainerLink.READY
        if (update.powerWatts == null && merged.powerWatts != null) {
            launch {
                delay(powerLeft)
                mutableTelemetry.update { it.copy(powerWatts = null) }
            }
        }
        if (update.cadenceRpm == null && merged.cadenceRpm != null) {
            launch {
                delay(cadenceLeft)
                mutableTelemetry.update { it.copy(cadenceRpm = null) }
            }
        }
        delay(TELEMETRY_SILENCE)
    }

    private companion object {
        val CONNECT_TIMEOUT = 10.seconds
        val TELEMETRY_SILENCE = 4.seconds
        const val MAX_TARGET_REFUSALS = 3
    }
}

private fun TrainerTelemetry.asStandstill() =
    copy(powerWatts = powerWatts?.let { 0 }, cadenceRpm = cadenceRpm?.let { 0.0 }, speedKph = speedKph?.let { 0.0 })
