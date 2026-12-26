package io.github.tobiwan88.biketrainer.gatt

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.ParcelUuid
import io.github.tobiwan88.biketrainer.domain.Problem
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.runningFold
import java.util.UUID

data class BluetoothPeripheral(val address: String, val name: String)

class BluetoothScanner(private val context: Context) {
    fun trainers(): Flow<List<BluetoothPeripheral>> = scan(FITNESS_MACHINE_SERVICE)

    fun heartRateMonitors(): Flow<List<BluetoothPeripheral>> = scan(HEART_RATE_SERVICE)

    private fun scan(service: UUID): Flow<List<BluetoothPeripheral>> =
        advertisements(service).runningFold(emptyList()) { found, peripheral ->
            if (found.any { it.address == peripheral.address }) found else found + peripheral
        }

    @SuppressLint("MissingPermission")
    private fun advertisements(service: UUID): Flow<BluetoothPeripheral> = callbackFlow {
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
        val filter = ScanFilter.Builder().setServiceUuid(ParcelUuid(service)).build()
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        scanner.startScan(listOf(filter), settings, callback)
        awaitClose { scanner.stopScan(callback) }
    }
}

internal val FITNESS_MACHINE_SERVICE = bluetoothUuid(0x1826)
internal val HEART_RATE_SERVICE = bluetoothUuid(0x180D)
