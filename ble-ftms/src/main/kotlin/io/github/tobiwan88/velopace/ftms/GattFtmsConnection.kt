package io.github.tobiwan88.velopace.ftms

import android.bluetooth.BluetoothGattCharacteristic
import io.github.tobiwan88.velopace.gatt.FITNESS_MACHINE_SERVICE
import io.github.tobiwan88.velopace.gatt.GattClient
import io.github.tobiwan88.velopace.gatt.bluetoothUuid
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

internal class GattFtmsConnection private constructor(
    private val client: GattClient,
    private val controlPoint: BluetoothGattCharacteristic,
    private val controlPointResponses: Flow<ByteArray>,
    override val indoorBikeData: Flow<ByteArray>,
) : FtmsConnection {
    override suspend fun readSupportedPowerRange(): ByteArray? = read(SUPPORTED_POWER_RANGE)

    override suspend fun readSupportedInclinationRange(): ByteArray? = read(SUPPORTED_INCLINATION_RANGE)

    private suspend fun read(characteristic: UUID): ByteArray? =
        client.find(FITNESS_MACHINE_SERVICE, characteristic)?.let { client.read(it) }

    override suspend fun requestControlPoint(request: ByteArray): ByteArray {
        client.write(controlPoint, request)
        return controlPointResponses.first()
    }

    override fun close() = client.close()

    companion object {
        val INDOOR_BIKE_DATA: UUID = bluetoothUuid(0x2AD2)
        val CONTROL_POINT: UUID = bluetoothUuid(0x2AD9)
        private val SUPPORTED_INCLINATION_RANGE = bluetoothUuid(0x2AD5)
        private val SUPPORTED_POWER_RANGE = bluetoothUuid(0x2AD8)

        /** Null if the device does not offer FTMS control. */
        suspend fun on(client: GattClient): GattFtmsConnection? {
            val controlPoint = client.find(FITNESS_MACHINE_SERVICE, CONTROL_POINT) ?: return null
            val data = client.find(FITNESS_MACHINE_SERVICE, INDOOR_BIKE_DATA) ?: return null
            val responses = client.subscribe(controlPoint)
            return GattFtmsConnection(client, controlPoint, responses, client.subscribe(data))
        }
    }
}
