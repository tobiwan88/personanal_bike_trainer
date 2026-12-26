package io.github.tobiwan88.velopace.home

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tobiwan88.velopace.domain.RiderSettings
import io.github.tobiwan88.velopace.health.HealthConnect
import io.github.tobiwan88.velopace.training.WorkoutIntensity
import io.github.tobiwan88.velopace.ui.home.HealthActions
import io.github.tobiwan88.velopace.ui.home.IntensitySetting
import io.github.tobiwan88.velopace.ui.home.SettingsActions
import io.github.tobiwan88.velopace.ui.home.SettingsScreen
import java.time.LocalDate

@Composable
fun SettingsRoute(
    viewModel: HomeViewModel,
    settings: RiderSettings,
    intensity: WorkoutIntensity?,
    restartApp: () -> Unit,
) {
    // The page saves back the intensity it opened with, so it waits until that is known.
    if (intensity == null) return
    val exportPicker = rememberLauncherForActivityResult(CreateDocument(BINARY_FILE)) { it?.let(viewModel::exportBackup) }
    val health by viewModel.healthSetting.collectAsStateWithLifecycle()
    val sources = viewModel.sources.map { it.state.collectAsStateWithLifecycle().value }
    SettingsScreen(
        settings,
        SettingsActions(
            save = viewModel::saveSettings,
            exportBackup = { exportPicker.launch("velopace-${LocalDate.now()}.db") },
            restoreBackup = rememberRestore(viewModel, restartApp),
            back = { viewModel.navigateTo(HomeDestination.Overview) },
            endComeback = viewModel::endComeback,
            health = rememberHealthActions(viewModel),
        ),
        IntensitySetting(intensity.chosen, intensity.comeback),
        health,
        sources,
        { viewModel.sources[it].fetch(settings) },
    )
}

@Composable
private fun rememberHealthActions(viewModel: HomeViewModel): HealthActions {
    val context = LocalContext.current
    val request = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) {
        viewModel.healthPermissionsAnswered()
    }
    val ask = { request.launch(HealthConnect.PERMISSIONS) }
    return HealthActions(
        turnOn = ask,
        turnOff = viewModel::turnHealthConnectOff,
        allow = ask,
        manage = { context.startActivity(HealthConnect.manageIntent(context)) },
    )
}

/** Also offered during onboarding. */
@Composable
fun rememberRestore(viewModel: HomeViewModel, restartApp: () -> Unit): () -> Unit {
    val picker = rememberLauncherForActivityResult(OpenDocument()) { document ->
        document?.let { viewModel.restoreBackup(it, onStaged = restartApp) }
    }
    return { picker.launch(arrayOf("*/*")) }
}
