package io.github.tobiwan88.velopace.gatt

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.ParcelUuid
import io.github.tobiwan88.velopace.domain.Problem
import java.util.UUID
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.runningFold

data class BluetoothPeripheral(val address: String, val name: String)

class BluetoothScanner(private val context: Context) {
    /** Also power meters, as trainers that only measure look the same. */
    fun trainers(): Flow<List<BluetoothPeripheral>> = scan(
        offering(FITNESS_MACHINE_SERVICE),
        withDataFor(FITNESS_MACHINE_SERVICE),
        offering(TACX_FEC_SERVICE),
        offering(CYCLING_POWER_SERVICE),
    )

    fun powerMeters(): Flow<List<BluetoothPeripheral>> = scan(offering(CYCLING_POWER_SERVICE))

    fun heartRateMonitors(): Flow<List<BluetoothPeripheral>> = scan(offering(HEART_RATE_SERVICE))

    private fun offering(service: UUID) = ScanFilter.Builder().setServiceUuid(ParcelUuid(service)).build()

    /** Some trainers only name a service in its advertised data, with whatever that data says. */
    private fun withDataFor(service: UUID) =
        ScanFilter.Builder().setServiceData(ParcelUuid(service), byteArrayOf(0), byteArrayOf(0)).build()

    /** Devices that match any of the [filters]. */
    private fun scan(vararg filters: ScanFilter): Flow<List<BluetoothPeripheral>> =
        advertisements(filters.toList()).runningFold(emptyList()) { found, peripheral ->
            if (found.any { it.address == peripheral.address }) found else found + peripheral
        }

    @SuppressLint("MissingPermission")
    private fun advertisements(filters: List<ScanFilter>): Flow<BluetoothPeripheral> = callbackFlow {
        val scanner = context.getSystemService(BluetoothManager::class.java)?.adapter?.bluetoothLeScanner
            ?: throw BluetoothException("Bluetooth is turned off", Problem.BLUETOOTH_OFF)
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val name = result.scanRecord?.deviceName ?: result.device.name ?: result.device.address
                trySend(BluetoothPeripheral(result.device.address, name))
            }

            override fun onScanFailed(errorCode: Int) {
                close(BluetoothException("Scan failed with code $errorCode", Problem.BLUETOOTH_SCAN_FAILED, errorCode))
            }
        }
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        scanner.startScan(filters, settings, callback)
        awaitClose { scanner.stopScan(callback) }
    }
}

internal val FITNESS_MACHINE_SERVICE = bluetoothUuid(0x1826)
internal val CYCLING_POWER_SERVICE = bluetoothUuid(0x1818)
internal val HEART_RATE_SERVICE = bluetoothUuid(0x180D)
internal val TACX_FEC_SERVICE: UUID = UUID.fromString("6e40fec1-b5a3-f393-e0a9-e50e24dcca9e")
