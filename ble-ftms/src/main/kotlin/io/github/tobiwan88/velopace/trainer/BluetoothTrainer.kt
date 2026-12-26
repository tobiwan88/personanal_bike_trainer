package io.github.tobiwan88.velopace.trainer

import android.bluetooth.BluetoothManager
import android.content.Context
import io.github.tobiwan88.velopace.domain.Trainer
import io.github.tobiwan88.velopace.fec.FecSession
import io.github.tobiwan88.velopace.fec.GattFecConnection
import io.github.tobiwan88.velopace.ftms.FtmsSession
import io.github.tobiwan88.velopace.ftms.GattFtmsConnection
import io.github.tobiwan88.velopace.gatt.BluetoothException
import io.github.tobiwan88.velopace.gatt.GattClient
import io.github.tobiwan88.velopace.power.GattPowerConnection
import io.github.tobiwan88.velopace.power.PowerSession

/** The trainer at [address], spoken to in the protocol its services call for. */
fun BluetoothTrainer(context: Context, address: String, riderWeightKg: Double): Trainer =
    RemoteTrainer({ openSession(context, address, riderWeightKg) })

private suspend fun openSession(context: Context, address: String, riderWeightKg: Double): TrainerSession {
    val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
        ?: throw BluetoothException("Bluetooth is unavailable")
    val client = GattClient.connect(
        context,
        adapter.getRemoteDevice(address),
        notifying = setOf(
            GattFtmsConnection.INDOOR_BIKE_DATA,
            GattFtmsConnection.CONTROL_POINT,
            GattFecConnection.FROM_TRAINER,
            GattPowerConnection.MEASUREMENT,
        ),
    )
    var isOpen = false
    try {
        // FTMS first: it is the standard, and the one tried on a trainer. Power alone controls nothing.
        val session = GattFtmsConnection.on(client)?.let(::FtmsSession)
            ?: GattFecConnection.on(client)?.let { FecSession(it, riderWeightKg) }
            ?: GattPowerConnection.on(client)?.let(::PowerSession)
            ?: throw BluetoothException("Trainer offers neither FTMS, FE-C nor cycling power")
        isOpen = true
        return session
    } finally {
        if (!isOpen) client.close()
    }
}
