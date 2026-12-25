package io.github.tobiwan88.biketrainer.heartrate

import android.bluetooth.BluetoothManager
import android.content.Context
import io.github.tobiwan88.biketrainer.gatt.BluetoothException
import io.github.tobiwan88.biketrainer.gatt.GattClient
import io.github.tobiwan88.biketrainer.gatt.HEART_RATE_SERVICE
import io.github.tobiwan88.biketrainer.gatt.ReconnectBackoff
import io.github.tobiwan88.biketrainer.gatt.bluetoothUuid
import java.io.IOException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withTimeoutOrNull

class HeartRateStrap(
    private val context: Context,
    private val address: String,
    private val backoff: ReconnectBackoff = ReconnectBackoff(),
) {
    private val mutableHeartRate = MutableStateFlow<Int?>(null)
    val heartRateBpm: StateFlow<Int?> = mutableHeartRate.asStateFlow()

    suspend fun stayConnected(): Nothing {
        var retryDelay: Duration? = null
        while (true) {
            try {
                connect().use { client ->
                    val measurement = client.find(HEART_RATE_SERVICE, HEART_RATE_MEASUREMENT)
                        ?: throw BluetoothException("Device does not measure heart rate")
                    val measurements = client.subscribe(measurement)
                    retryDelay = null
                    measurements.collectLatest {
                        mutableHeartRate.value = HeartRateMeasurement.parse(it)
                        delay(MEASUREMENT_SILENCE)
                        mutableHeartRate.value = null
                    }
                }
            } catch (_: IOException) {
                // Lost or unreachable: retried below.
            } finally {
                mutableHeartRate.value = null
            }
            retryDelay = backoff.after(retryDelay)
            delay(retryDelay)
        }
    }

    private suspend fun connect(): GattClient = withTimeoutOrNull(CONNECT_TIMEOUT) {
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
            ?: throw BluetoothException("Bluetooth is unavailable")
        GattClient.connect(context, adapter.getRemoteDevice(address), notifying = setOf(HEART_RATE_MEASUREMENT))
    } ?: throw BluetoothException("Connecting timed out")

    private companion object {
        val HEART_RATE_MEASUREMENT = bluetoothUuid(0x2A37)
        val CONNECT_TIMEOUT = 10.seconds
        val MEASUREMENT_SILENCE = 5.seconds
    }
}
