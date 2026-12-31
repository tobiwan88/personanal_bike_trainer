package io.github.tobiwan88.velopace.device

import android.content.Context
import androidx.core.content.edit
import io.github.tobiwan88.velopace.ui.home.NearbyDevice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Remembered Bluetooth devices belong to this phone and stay out of the database backup. */
class DevicePreferences(context: Context) {
    val trainer = RememberedDevice(context, "trainer")
    val meter = RememberedDevice(context, "powerMeter")
    val strap = RememberedDevice(context, "strap")
}

class RememberedDevice(context: Context, private val key: String) {
    private val preferences = context.getSharedPreferences("devices", Context.MODE_PRIVATE)
    private val mutableDevice = MutableStateFlow(load())
    val device: StateFlow<NearbyDevice?> = mutableDevice.asStateFlow()

    fun remember(device: NearbyDevice?) {
        preferences.edit {
            putString("$key-address", device?.address)
            putString("$key-name", device?.name)
        }
        mutableDevice.value = device
    }

    private fun load(): NearbyDevice? {
        val address = preferences.getString("$key-address", null) ?: return null
        return NearbyDevice(address, preferences.getString("$key-name", null) ?: address)
    }
}
