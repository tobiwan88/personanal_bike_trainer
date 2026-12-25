package io.github.tobiwan88.biketrainer.ftms

import io.github.tobiwan88.biketrainer.domain.Trainer
import io.github.tobiwan88.biketrainer.domain.TrainerLink
import io.github.tobiwan88.biketrainer.domain.TrainerLoad
import io.github.tobiwan88.biketrainer.domain.TrainerTelemetry
import io.github.tobiwan88.biketrainer.gatt.ReconnectBackoff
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
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

class FtmsTrainer(
    private val transport: FtmsTransport,
    private val backoff: ReconnectBackoff = ReconnectBackoff(),
) : Trainer {
    private val mutableLink = MutableStateFlow(TrainerLink.CONNECTING)
    override val link: StateFlow<TrainerLink> = mutableLink.asStateFlow()

    private val mutableTelemetry = MutableStateFlow(TrainerTelemetry())
    override val telemetry: StateFlow<TrainerTelemetry> = mutableTelemetry.asStateFlow()

    private var supportedPowerWatts = ANY_POWER
    private val requestedLoad = MutableStateFlow<TrainerLoad>(TrainerLoad.Free)

    override fun apply(load: TrainerLoad) {
        if (link.value == TrainerLink.READY) requestedLoad.value = load
    }

    override suspend fun stayConnected(): Nothing {
        var retryDelay: Duration? = null
        while (true) {
            mutableLink.value = TrainerLink.CONNECTING
            try {
                connect().use { connection ->
                    takeControl(connection)
                    retryDelay = null
                    exchangeUntilLost(connection)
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

    private suspend fun connect(): FtmsConnection =
        withTimeoutOrNull(CONNECT_TIMEOUT) { transport.connect() } ?: throw FtmsException("Connecting timed out")

    private suspend fun takeControl(connection: FtmsConnection) {
        supportedPowerWatts = readSupportedPower(connection)
        connection.request(ControlPoint.requestControl)
        connection.request(ControlPoint.startOrResume)
        connection.request(ControlPoint.setLoad(TrainerLoad.Free))
        requestedLoad.value = TrainerLoad.Free
    }

    private suspend fun readSupportedPower(connection: FtmsConnection): IntRange {
        val range = withTimeoutOrNull(RESPONSE_TIMEOUT) { connection.readSupportedPowerRange() }
        return range?.let(SupportedPowerRange::parse) ?: ANY_POWER
    }

    private fun limitToSupported(load: TrainerLoad) =
        if (load is TrainerLoad.TargetPower) load.copy(watts = load.watts.coerceIn(supportedPowerWatts)) else load

    private suspend fun exchangeUntilLost(connection: FtmsConnection) {
        try {
            coroutineScope {
                launch {
                    connection.indoorBikeData.mapNotNull(IndoorBikeData::parse).collectLatest {
                        mergeTelemetry(it)
                        mutableLink.value = TrainerLink.READY
                        delay(TELEMETRY_SILENCE)
                        mutableTelemetry.update(TrainerTelemetry::asStandstill)
                    }
                }
                requestedLoad.collect { connection.request(ControlPoint.setLoad(limitToSupported(it))) }
            }
        } catch (cancellation: CancellationException) {
            withContext(NonCancellable) { releaseBeforeDisconnect(connection) }
            throw cancellation
        }
    }

    private suspend fun releaseBeforeDisconnect(connection: FtmsConnection) {
        try {
            connection.request(ControlPoint.setLoad(TrainerLoad.Free))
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

    /** Not cancellable, so that a release never overlaps with a request still in flight. */
    private suspend fun FtmsConnection.request(request: ByteArray) {
        val response = withContext(NonCancellable) {
            withTimeoutOrNull(RESPONSE_TIMEOUT) { requestControlPoint(request) }
        } ?: throw FtmsException("Control point response timed out")
        if (!ControlPoint.isSuccess(request, response)) throw FtmsException("Control point request was rejected")
    }

    private companion object {
        val CONNECT_TIMEOUT = 10.seconds
        val RESPONSE_TIMEOUT = 3.seconds
        val TELEMETRY_SILENCE = 4.seconds
        val ANY_POWER = 0..Short.MAX_VALUE
    }
}

private fun TrainerTelemetry.asStandstill() =
    copy(powerWatts = powerWatts?.let { 0 }, cadenceRpm = cadenceRpm?.let { 0.0 }, speedKph = speedKph?.let { 0.0 })
