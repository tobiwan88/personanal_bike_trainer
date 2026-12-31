package io.github.tobiwan88.velopace.home

import android.Manifest.permission.BLUETOOTH_CONNECT
import android.Manifest.permission.BLUETOOTH_SCAN
import android.Manifest.permission.POST_NOTIFICATIONS
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tobiwan88.velopace.ui.R
import io.github.tobiwan88.velopace.ui.home.DevicePickerActions
import io.github.tobiwan88.velopace.ui.home.DevicePickerScreen
import io.github.tobiwan88.velopace.ui.home.DeviceSearch
import io.github.tobiwan88.velopace.ui.home.NearbyDevice
import kotlinx.coroutines.flow.Flow

@Composable
fun TrainerPickerRoute(viewModel: HomeViewModel, back: () -> Unit) {
    var choosingMeter by rememberSaveable { mutableStateOf(false) }
    val meter by viewModel.meterDevice.collectAsStateWithLifecycle()
    if (choosingMeter) {
        BackHandler { choosingMeter = false }
        DevicePickerRoute(
            title = stringResource(R.string.match_title),
            hint = stringResource(R.string.match_hint),
            withoutDevice = stringResource(R.string.match_off),
            search = viewModel::searchMeters,
            select = viewModel::selectMeter,
            back = { choosingMeter = false },
        )
    } else {
        DevicePickerRoute(
            title = stringResource(R.string.choose_trainer),
            hint = stringResource(R.string.search_trainer_hint),
            withoutDevice = stringResource(R.string.simulated_trainer),
            search = viewModel::searchTrainers,
            select = viewModel::selectTrainer,
            back = back,
        ) {
            TextButton({ choosingMeter = true }) {
                Text(stringResource(R.string.match_device, meter?.name ?: stringResource(R.string.match_off)))
            }
        }
    }
}

@Composable
fun StrapPickerRoute(viewModel: HomeViewModel, back: () -> Unit) = DevicePickerRoute(
    title = stringResource(R.string.choose_strap),
    hint = stringResource(R.string.search_strap_hint),
    withoutDevice = stringResource(R.string.no_strap),
    search = viewModel::searchStraps,
    select = viewModel::selectStrap,
    back = back,
)

@Composable
private fun DevicePickerRoute(
    title: String,
    hint: String,
    withoutDevice: String,
    search: () -> Flow<DeviceSearch>,
    select: (NearbyDevice?) -> Unit,
    back: () -> Unit,
    extra: @Composable () -> Unit = {},
) {
    var permissionAnswers by remember { mutableIntStateOf(0) }
    val permissionRequest = rememberLauncherForActivityResult(RequestMultiplePermissions()) { permissionAnswers++ }
    val results = remember(permissionAnswers) { search() }
    val state by results.collectAsStateWithLifecycle(DeviceSearch.Searching(emptyList()))
    DevicePickerScreen(
        title,
        hint,
        withoutDevice,
        state,
        DevicePickerActions(
            requestPermission = {
                val permissions = buildList {
                    add(BLUETOOTH_SCAN)
                    add(BLUETOOTH_CONNECT)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(POST_NOTIFICATIONS)
                }.toTypedArray()
                permissionRequest.launch(permissions)
            },
            select = select,
            back = back,
        ),
        extra,
    )
}
