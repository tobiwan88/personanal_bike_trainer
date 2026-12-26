package io.github.tobiwan88.velopace.home

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tobiwan88.velopace.domain.RiderSettings
import io.github.tobiwan88.velopace.health.HealthConnect
import io.github.tobiwan88.velopace.training.WorkoutIntensity
import io.github.tobiwan88.velopace.ui.home.AnalysisRequest
import io.github.tobiwan88.velopace.ui.home.ExportableRides
import io.github.tobiwan88.velopace.ui.home.HealthActions
import io.github.tobiwan88.velopace.ui.home.IntensitySetting
import io.github.tobiwan88.velopace.ui.home.SessionEntry
import io.github.tobiwan88.velopace.ui.home.SettingsActions
import io.github.tobiwan88.velopace.ui.home.SettingsScreen
import java.time.LocalDate

@Composable
fun SettingsRoute(
    viewModel: HomeViewModel,
    settings: RiderSettings,
    intensity: WorkoutIntensity?,
    rides: List<SessionEntry>,
    restartApp: () -> Unit,
) {
    // The page saves back the intensity it opened with, so it waits until that is known.
    if (intensity == null) return
    val exportPicker = rememberLauncherForActivityResult(CreateDocument(BINARY_FILE)) { it?.let(viewModel::exportBackup) }
    val exportAnalysis = rememberAnalysisExport(viewModel)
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
            exportAnalysis = exportAnalysis,
        ),
        IntensitySetting(intensity.chosen, intensity.comeback),
        health,
        sources,
        { viewModel.sources[it].fetch(settings) },
        ExportableRides(rides),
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

@Composable
private fun rememberAnalysisExport(viewModel: HomeViewModel): (AnalysisRequest) -> Unit {
    // Kept while the system's file picker is in front.
    var chosen by rememberSaveable { mutableStateOf<AnalysisRequest?>(null) }
    val picker = rememberLauncherForActivityResult(CreateDocument("application/zip")) { document ->
        val request = chosen
        if (document != null && request != null) viewModel.exportAnalysis(request, document)
    }
    return {
        chosen = it
        picker.launch("velopace-analysis-${LocalDate.now()}.zip")
    }
}

/** Also offered during onboarding. */
@Composable
fun rememberRestore(viewModel: HomeViewModel, restartApp: () -> Unit): () -> Unit {
    val picker = rememberLauncherForActivityResult(OpenDocument()) { document ->
        document?.let { viewModel.restoreBackup(it, onStaged = restartApp) }
    }
    return { picker.launch(arrayOf("*/*")) }
}
