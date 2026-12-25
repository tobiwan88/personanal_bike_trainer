package io.github.tobiwan88.biketrainer.home

import android.Manifest.permission.BLUETOOTH_CONNECT
import android.Manifest.permission.BLUETOOTH_SCAN
import android.Manifest.permission.POST_NOTIFICATIONS
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tobiwan88.biketrainer.domain.RiderSettings
import io.github.tobiwan88.biketrainer.ui.DevicePickerActions
import io.github.tobiwan88.biketrainer.ui.DevicePickerScreen
import io.github.tobiwan88.biketrainer.ui.DeviceSearch
import io.github.tobiwan88.biketrainer.ui.HomeActions
import io.github.tobiwan88.biketrainer.ui.HomeScreen
import io.github.tobiwan88.biketrainer.ui.NearbyDevice
import io.github.tobiwan88.biketrainer.ui.R
import io.github.tobiwan88.biketrainer.ui.SettingsActions
import io.github.tobiwan88.biketrainer.ui.SettingsScreen
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

@Composable
fun HomeRoute(viewModel: HomeViewModel, restartApp: () -> Unit) {
    val settingsState by viewModel.settings.collectAsStateWithLifecycle()
    val settings = when (val state = settingsState) {
        SettingsState.Loading -> return
        is SettingsState.Loaded -> state.settings
    }
    if (settings == null) return SettingsRoute(viewModel, null, restartApp)

    val destination by viewModel.destination.collectAsStateWithLifecycle()
    BackHandler(destination != HomeDestination.HOME) { viewModel.navigateTo(HomeDestination.HOME) }
    when (destination) {
        HomeDestination.HOME -> HomeContentRoute(viewModel)
        HomeDestination.SETTINGS -> SettingsRoute(viewModel, settings, restartApp)
        HomeDestination.TRAINER -> DevicePickerRoute(
            title = stringResource(R.string.trainer),
            withoutDevice = stringResource(R.string.simulated_trainer),
            search = viewModel::searchTrainers,
            select = viewModel::selectTrainer,
        )
        HomeDestination.STRAP -> DevicePickerRoute(
            title = stringResource(R.string.heart_rate_strap),
            withoutDevice = stringResource(R.string.none),
            search = viewModel::searchStraps,
            select = viewModel::selectStrap,
        )
    }
}

@Composable
private fun HomeContentRoute(viewModel: HomeViewModel) {
    val content by viewModel.content.collectAsStateWithLifecycle()
    var exportedSessionId by rememberSaveable { mutableStateOf<Long?>(null) }
    val importPicker = rememberLauncherForActivityResult(OpenDocument()) { it?.let(viewModel::importFile) }
    val fitPicker = rememberLauncherForActivityResult(CreateDocument(BINARY)) { document ->
        exportedSessionId?.let { sessionId -> document?.let { viewModel.exportSession(sessionId, it) } }
    }
    HomeScreen(
        content,
        HomeActions(
            chooseTrainer = { viewModel.navigateTo(HomeDestination.TRAINER) },
            chooseStrap = { viewModel.navigateTo(HomeDestination.STRAP) },
            openSettings = { viewModel.navigateTo(HomeDestination.SETTINGS) },
            importFile = { importPicker.launch(arrayOf("*/*")) },
            rideWorkout = viewModel::rideWorkout,
            deleteWorkout = viewModel::deleteWorkout,
            rideRoute = viewModel::rideRoute,
            deleteRoute = viewModel::deleteRoute,
            exportSession = {
                exportedSessionId = it.id
                fitPicker.launch("${it.title}.fit")
            },
            deleteSession = viewModel::deleteSession,
        ),
    )
}

@Composable
private fun SettingsRoute(viewModel: HomeViewModel, settings: RiderSettings?, restartApp: () -> Unit) {
    val exportPicker = rememberLauncherForActivityResult(CreateDocument(BINARY)) { it?.let(viewModel::exportBackup) }
    val restorePicker = rememberLauncherForActivityResult(OpenDocument()) { document ->
        document?.let { viewModel.restoreBackup(it, onStaged = restartApp) }
    }
    SettingsScreen(
        settings,
        SettingsActions(
            save = viewModel::saveSettings,
            exportBackup = { exportPicker.launch("bike-trainer-${LocalDate.now()}.db") },
            restoreBackup = { restorePicker.launch(arrayOf("*/*")) },
        ),
    )
}

@Composable
private fun DevicePickerRoute(
    title: String,
    withoutDevice: String,
    search: () -> Flow<DeviceSearch>,
    select: (NearbyDevice?) -> Unit,
) {
    var permissionAnswers by remember { mutableIntStateOf(0) }
    val permissionRequest = rememberLauncherForActivityResult(RequestMultiplePermissions()) { permissionAnswers++ }
    val results = remember(permissionAnswers) { search() }
    val state by results.collectAsStateWithLifecycle(DeviceSearch.Searching(emptyList()))
    DevicePickerScreen(
        title,
        withoutDevice,
        state,
        DevicePickerActions(
            requestPermission = {
                permissionRequest.launch(arrayOf(BLUETOOTH_SCAN, BLUETOOTH_CONNECT, POST_NOTIFICATIONS))
            },
            select = select,
        ),
    )
}

private const val BINARY = "application/octet-stream"
