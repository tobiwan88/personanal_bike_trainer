package io.github.tobiwan88.biketrainer.ftms

import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.content.Context
import io.github.tobiwan88.biketrainer.gatt.BluetoothException
import io.github.tobiwan88.biketrainer.gatt.FITNESS_MACHINE_SERVICE
import io.github.tobiwan88.biketrainer.gatt.GattClient
import io.github.tobiwan88.biketrainer.gatt.bluetoothUuid
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

class GattFtmsTransport(private val context: Context, private val address: String) : FtmsTransport {
    override suspend fun connect(): FtmsConnection {
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
            ?: throw BluetoothException("Bluetooth is unavailable")
        val client = GattClient.connect(
            context,
            adapter.getRemoteDevice(address),
            notifying = setOf(INDOOR_BIKE_DATA, CONTROL_POINT),
        )
        return try {
            open(client)
        } catch (e: BluetoothException) {
            client.close()
            throw e
        } catch (e: CancellationException) {
            client.close()
            throw e
        }
    }

    private suspend fun open(client: GattClient): FtmsConnection {
        val controlPoint = client.require(CONTROL_POINT)
        return GattFtmsConnection(
            client = client,
            controlPoint = controlPoint,
            controlPointResponses = client.subscribe(controlPoint),
            indoorBikeData = client.subscribe(client.require(INDOOR_BIKE_DATA)),
        )
    }

    private fun GattClient.require(characteristic: UUID) =
        find(FITNESS_MACHINE_SERVICE, characteristic) ?: throw BluetoothException("Trainer does not support FTMS control")
}

private class GattFtmsConnection(
    private val client: GattClient,
    private val controlPoint: BluetoothGattCharacteristic,
    private val controlPointResponses: Flow<ByteArray>,
    override val indoorBikeData: Flow<ByteArray>,
) : FtmsConnection {
    override suspend fun readSupportedPowerRange(): ByteArray? =
        client.find(FITNESS_MACHINE_SERVICE, SUPPORTED_POWER_RANGE)?.let { client.read(it) }

    override suspend fun requestControlPoint(request: ByteArray): ByteArray {
        client.write(controlPoint, request)
        return controlPointResponses.first()
    }

    override fun close() = client.close()
}

private val INDOOR_BIKE_DATA = bluetoothUuid(0x2AD2)
private val SUPPORTED_POWER_RANGE = bluetoothUuid(0x2AD8)
private val CONTROL_POINT = bluetoothUuid(0x2AD9)
