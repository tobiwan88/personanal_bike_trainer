package io.github.tobiwan88.velopace.device

import android.Manifest.permission.BLUETOOTH_CONNECT
import android.Manifest.permission.BLUETOOTH_SCAN
import android.content.Context
import android.content.pm.PackageManager.PERMISSION_GRANTED
import io.github.tobiwan88.velopace.gatt.BluetoothPeripheral
import io.github.tobiwan88.velopace.gatt.BluetoothScanner
import io.github.tobiwan88.velopace.ui.R
import io.github.tobiwan88.velopace.ui.component.explain
import io.github.tobiwan88.velopace.ui.home.DeviceSearch
import io.github.tobiwan88.velopace.ui.home.NearbyDevice
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** Looks for trainers and heart rate straps nearby, as the device picker shows it. */
class NearbyDeviceSearch(private val context: Context) {
    private val scanner = BluetoothScanner(context)

    fun trainers(): Flow<DeviceSearch> = search { scanner.trainers() }

    fun powerMeters(trainer: String?): Flow<DeviceSearch> = search {
        scanner.powerMeters().map { devices -> devices.filterNot { it.address == trainer } }
    }

    fun straps(): Flow<DeviceSearch> = search { scanner.heartRateMonitors() }

    private fun search(scan: () -> Flow<List<BluetoothPeripheral>>): Flow<DeviceSearch> {
        val isPermitted = listOf(BLUETOOTH_SCAN, BLUETOOTH_CONNECT)
            .all { context.checkSelfPermission(it) == PERMISSION_GRANTED }
        if (!isPermitted) return flowOf(DeviceSearch.PermissionMissing)
        return scan()
            .map<_, DeviceSearch> { found -> DeviceSearch.Searching(found.map { NearbyDevice(it.address, it.name) }) }
            .catch { emit(DeviceSearch.Failed(context.resources.explain(it, R.string.problem_bluetooth))) }
    }
}
