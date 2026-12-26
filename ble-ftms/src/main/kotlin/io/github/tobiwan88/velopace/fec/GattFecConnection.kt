package io.github.tobiwan88.velopace.fec

import android.bluetooth.BluetoothGattCharacteristic
import io.github.tobiwan88.velopace.gatt.GattClient
import io.github.tobiwan88.velopace.gatt.TACX_FEC_SERVICE
import java.util.UUID
import kotlinx.coroutines.flow.Flow

/** Tacx's serial port service: the trainer notifies on one characteristic and reads the other. */
internal class GattFecConnection private constructor(
    private val client: GattClient,
    private val toTrainer: BluetoothGattCharacteristic,
    override val messages: Flow<ByteArray>,
) : FecConnection {
    override suspend fun write(message: ByteArray) = client.write(toTrainer, message)

    override fun close() = client.close()

    companion object {
        val FROM_TRAINER: UUID = UUID.fromString("6e40fec2-b5a3-f393-e0a9-e50e24dcca9e")
        private val TO_TRAINER = UUID.fromString("6e40fec3-b5a3-f393-e0a9-e50e24dcca9e")

        /** Null if the device has no FE-C service. */
        suspend fun on(client: GattClient): GattFecConnection? {
            val toTrainer = client.find(TACX_FEC_SERVICE, TO_TRAINER) ?: return null
            val fromTrainer = client.find(TACX_FEC_SERVICE, FROM_TRAINER) ?: return null
            return GattFecConnection(client, toTrainer, client.subscribe(fromTrainer))
        }
    }
}
