package io.github.tobiwan88.velopace.power

import android.bluetooth.BluetoothManager
import android.content.Context
import io.github.tobiwan88.velopace.domain.PowerSource
import io.github.tobiwan88.velopace.domain.Trainer
import io.github.tobiwan88.velopace.domain.TrainerLink
import io.github.tobiwan88.velopace.domain.TrainerLoad
import io.github.tobiwan88.velopace.domain.TrainerTelemetry
import io.github.tobiwan88.velopace.gatt.BluetoothException
import io.github.tobiwan88.velopace.gatt.GattClient
import io.github.tobiwan88.velopace.gatt.ReconnectBackoff
import java.io.IOException
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Subscribe only to Cycling Power. Never request resistance control from a second device. */
fun Trainer.withPowerMeter(context: Context, address: String): Trainer = PowerMatch(
    this,
    flow {
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
            ?: throw BluetoothException("Bluetooth is unavailable")
        val device = adapter.getRemoteDevice(address)
        val client = withTimeoutOrNull(10.seconds) {
            GattClient.connect(context, device, notifying = setOf(GattPowerConnection.MEASUREMENT))
        } ?: throw BluetoothException("Power meter connection timed out")
        client.use {
            val connection = GattPowerConnection.on(client) ?: throw BluetoothException("Cycling power unavailable")
            connection.measurements.mapNotNull(CyclingPowerMeasurement::parse).collect { emit(it.powerWatts) }
        }
    },
)

/** The primary trainer owns cadence, connection state and all safety releases. */
internal class PowerMatch(
    private val trainer: Trainer,
    private val readings: Flow<Int>,
    private val timeSource: TimeSource = TimeSource.Monotonic,
) : Trainer by trainer {
    private val meter = MutableStateFlow<Int?>(null)
    private val output = MutableStateFlow(TrainerTelemetry(powerSource = PowerSource.FALLBACK))
    override val telemetry = output.asStateFlow()
    private var offset = 0.0
    private var previous: TimeMark? = null

    override suspend fun stayConnected(): Nothing = coroutineScope {
        launch { monitorMeter() }
        launch {
            combine(trainer.telemetry, meter, trainer.link) { bike, watts, link ->
                if (link == TrainerLink.READY && watts != null && bike.isPedaling) {
                    bike.copy(powerWatts = watts, powerSource = PowerSource.METER)
                } else {
                    bike.copy(powerSource = PowerSource.FALLBACK)
                }
            }.collect { output.value = it }
        }
        trainer.stayConnected()
    }

    private suspend fun monitorMeter() {
        val backoff = ReconnectBackoff()
        var retry: Duration? = null
        while (true) {
            try {
                readings.collectLatest { watts ->
                    retry = null
                    meter.value = watts.takeIf { it in 0..3000 }
                    delay(3.seconds)
                    meter.value = null
                }
            } catch (_: IOException) {
                // A missing meter must never interrupt the primary trainer.
            } catch (_: SecurityException) {
                return
            } finally {
                meter.value = null
            }
            val wait = backoff.after(retry)
            retry = wait
            delay(wait)
        }
    }

    override fun apply(load: TrainerLoad) {
        val bike = trainer.telemetry.value
        val external = meter.value
        val internal = bike.powerWatts
        val ergAvailable = link.value == TrainerLink.READY && capabilities.value.targetPower
        if (load !is TrainerLoad.TargetPower || !ergAvailable ||
            external == null || internal == null || !canCorrect(bike, internal, external)
        ) {
            previous = null
            offset = 0.0
            trainer.apply(load)
            return
        }
        // Estimate the sensor difference, never the gap to target. Limit changes to 2 W/s
        // and 10% of target, even on reconnect or if the two sensors sample different ramps.
        val elapsed = previous?.elapsedNow()?.inWholeMilliseconds ?: 0L
        previous = timeSource.markNow()
        val limit = minOf(25.0, load.watts * 0.10)
        val step = elapsed.coerceIn(0, 1000) * 0.002
        val change = ((internal - external - offset) * 0.15).coerceIn(-step, step)
        offset = (offset + change).coerceIn(-limit, limit)
        trainer.apply(TrainerLoad.TargetPower(load.watts + offset.roundToInt()))
    }

    private fun canCorrect(bike: TrainerTelemetry, internal: Int, external: Int) =
        internal > 0 && external > 0 && abs(internal - external) <= 60 &&
            (bike.cadenceRpm?.let { it.isFinite() && it >= 55 } ?: bike.isPedaling)
}
