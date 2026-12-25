package io.github.tobiwan88.biketrainer.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

data class NearbyDevice(val address: String, val name: String)

sealed interface DeviceSearch {
    data object PermissionMissing : DeviceSearch
    data class Searching(val found: List<NearbyDevice>) : DeviceSearch
    data class Failed(val message: String) : DeviceSearch
}

class DevicePickerActions(val requestPermission: () -> Unit, val select: (NearbyDevice?) -> Unit)

/** [withoutDevice] labels the choice that needs no Bluetooth device. */
@Composable
fun DevicePickerScreen(title: String, withoutDevice: String, search: DeviceSearch, actions: DevicePickerActions) {
    LazyColumn(Modifier.safeDrawingPadding().padding(16.dp)) {
        item {
            Text(title, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleLarge)
            EntryRow(withoutDevice, "", onClick = { actions.select(null) })
        }
        when (search) {
            DeviceSearch.PermissionMissing -> item {
                Button(actions.requestPermission) { Text(stringResource(R.string.allow_bluetooth)) }
            }
            is DeviceSearch.Failed -> item { Text(search.message) }
            is DeviceSearch.Searching -> {
                items(search.found) { EntryRow(it.name, it.address, onClick = { actions.select(it) }) }
                item { Text(stringResource(R.string.searching), Modifier.padding(top = 16.dp)) }
            }
        }
    }
}
