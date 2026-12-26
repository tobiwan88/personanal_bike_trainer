package io.github.tobiwan88.velopace.gatt

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.os.Build
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow

/** Runs one GATT operation at a time; callers must not overlap operations. */
@SuppressLint("MissingPermission")
@Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
internal class GattClient private constructor() : BluetoothGattCallback(), AutoCloseable {
    private val completions = Channel<ByteArray>(Channel.UNLIMITED)
    private val notifications = mutableMapOf<UUID, Channel<ByteArray>>()
    private lateinit var gatt: BluetoothGatt

    fun find(service: UUID, characteristic: UUID): BluetoothGattCharacteristic? =
        gatt.getService(service)?.getCharacteristic(characteristic)

    suspend fun read(characteristic: BluetoothGattCharacteristic): ByteArray =
        complete { gatt.readCharacteristic(characteristic) }

    suspend fun write(characteristic: BluetoothGattCharacteristic, value: ByteArray) {
        // Some serial port characteristics only take writes that are not acknowledged.
        val type = if (characteristic.properties and BluetoothGattCharacteristic.PROPERTY_WRITE != 0) {
            BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        } else {
            BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        }
        complete {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gatt.writeCharacteristic(characteristic, value, type) == BluetoothStatusCodes.SUCCESS
            } else {
                characteristic.writeType = type
                characteristic.value = value
                gatt.writeCharacteristic(characteristic)
            }
        }
    }

    suspend fun subscribe(characteristic: BluetoothGattCharacteristic): Flow<ByteArray> {
        val values = notifications.getValue(characteristic.uuid)
        val descriptor = characteristic.getDescriptor(CLIENT_CONFIGURATION)
            ?: throw BluetoothException("Characteristic cannot be subscribed")
        val indicates = characteristic.properties and BluetoothGattCharacteristic.PROPERTY_INDICATE != 0
        val value = if (indicates) {
            BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
        } else {
            BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        }
        gatt.setCharacteristicNotification(characteristic, true)
        complete {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gatt.writeDescriptor(descriptor, value) == BluetoothStatusCodes.SUCCESS
            } else {
                descriptor.value = value
                gatt.writeDescriptor(descriptor)
            }
        }
        return values.receiveAsFlow()
    }

    override fun close() {
        gatt.disconnect()
        gatt.close()
        fail("Connection closed")
    }

    override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
        if (status == BluetoothGatt.GATT_SUCCESS && newState == BluetoothProfile.STATE_CONNECTED) {
            completions.trySend(NO_VALUE)
        } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
            fail("Link lost with status $status")
        }
    }

    override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) = finish(status, NO_VALUE)

    override fun onCharacteristicRead(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        value: ByteArray,
        status: Int,
    ) = finish(status, value)

    override fun onCharacteristicRead(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) =
        finish(status, characteristic.value ?: NO_VALUE)

    override fun onCharacteristicWrite(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) =
        finish(status, NO_VALUE)

    override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) =
        finish(status, NO_VALUE)

    override fun onCharacteristicChanged(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        value: ByteArray,
    ) {
        notifications[characteristic.uuid]?.trySend(value)
    }

    override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) =
        onCharacteristicChanged(gatt, characteristic, characteristic.value.copyOf())

    private suspend fun complete(start: () -> Boolean): ByteArray {
        if (!start()) throw BluetoothException("Bluetooth operation could not be started")
        return completions.receive()
    }

    private fun finish(status: Int, value: ByteArray) {
        if (status == BluetoothGatt.GATT_SUCCESS) {
            completions.trySend(value)
        } else {
            fail("Bluetooth operation failed with status $status")
        }
    }

    private fun fail(message: String) {
        val cause = BluetoothException(message)
        completions.close(cause)
        notifications.values.forEach { it.close(cause) }
    }

    companion object {
        private val CLIENT_CONFIGURATION = bluetoothUuid(0x2902)
        private val NO_VALUE = byteArrayOf()
        private const val NOTIFICATION_BUFFER = 16

        /** Notifications are only delivered for [notifying] characteristics. */
        suspend fun connect(context: Context, device: BluetoothDevice, notifying: Set<UUID>): GattClient {
            val client = GattClient()
            notifying.forEach { client.notifications[it] = Channel(NOTIFICATION_BUFFER, BufferOverflow.DROP_OLDEST) }
            client.gatt = device.connectGatt(context, false, client, BluetoothDevice.TRANSPORT_LE)
                ?: throw BluetoothException("Bluetooth is unavailable")
            try {
                client.completions.receive()
                client.complete { client.gatt.discoverServices() }
            } catch (e: BluetoothException) {
                client.close()
                throw e
            } catch (e: CancellationException) {
                client.close()
                throw e
            }
            return client
        }
    }
}

internal fun bluetoothUuid(shortUuid: Int): UUID = UUID.fromString("%08x-0000-1000-8000-00805f9b34fb".format(shortUuid))
