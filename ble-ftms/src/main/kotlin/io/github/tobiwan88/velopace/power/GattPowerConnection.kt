package io.github.tobiwan88.velopace.power

import io.github.tobiwan88.velopace.gatt.CYCLING_POWER_SERVICE
import io.github.tobiwan88.velopace.gatt.GattClient
import io.github.tobiwan88.velopace.gatt.bluetoothUuid
import java.util.UUID
import kotlinx.coroutines.flow.Flow

internal class GattPowerConnection private constructor(
    private val client: GattClient,
    override val measurements: Flow<ByteArray>,
) : PowerConnection {
    override fun close() = client.close()

    companion object {
        val MEASUREMENT: UUID = bluetoothUuid(0x2A63)

        /** Null if the device does not measure power. */
        suspend fun on(client: GattClient): GattPowerConnection? {
            val measurement = client.find(CYCLING_POWER_SERVICE, MEASUREMENT) ?: return null
            return GattPowerConnection(client, client.subscribe(measurement))
        }
    }
}
