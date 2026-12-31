package io.github.tobiwan88.velopace.ui.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.tobiwan88.velopace.ui.R
import io.github.tobiwan88.velopace.ui.component.Page
import io.github.tobiwan88.velopace.ui.component.PrimaryButton

data class NearbyDevice(val address: String, val name: String)

sealed interface DeviceSearch {
    data object PermissionMissing : DeviceSearch
    data class Searching(val found: List<NearbyDevice>) : DeviceSearch
    data class Failed(val message: String) : DeviceSearch
}

class DevicePickerActions(val requestPermission: () -> Unit, val select: (NearbyDevice?) -> Unit, val back: () -> Unit)

/** [withoutDevice] labels the choice that needs no Bluetooth device. */
@Composable
fun DevicePickerScreen(title: String, hint: String, withoutDevice: String, search: DeviceSearch, actions: DevicePickerActions, extra: @Composable () -> Unit = {}) =
    Page(title, actions.back) {
        extra()
        when (search) {
            DeviceSearch.PermissionMissing -> {
                Text(stringResource(R.string.bluetooth_reason))
                PrimaryButton(stringResource(R.string.allow_bluetooth), Modifier.fillMaxWidth(), onClick = actions.requestPermission)
            }
            is DeviceSearch.Failed -> Text(search.message, color = MaterialTheme.colorScheme.error)
            is DeviceSearch.Searching -> {
                LinearProgressIndicator(Modifier.fillMaxWidth(), trackColor = MaterialTheme.colorScheme.outlineVariant)
                Text(hint)
            }
        }
        Column {
            (search as? DeviceSearch.Searching)?.found?.forEach { EntryRow(it.name, it.address, { actions.select(it) }) }
            EntryRow(withoutDevice, "", { actions.select(null) })
        }
    }
