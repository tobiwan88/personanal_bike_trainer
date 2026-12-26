package io.github.tobiwan88.biketrainer.home

import android.Manifest.permission.BLUETOOTH_CONNECT
import android.Manifest.permission.BLUETOOTH_SCAN
import android.Manifest.permission.POST_NOTIFICATIONS
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tobiwan88.biketrainer.domain.RiderSettings
import io.github.tobiwan88.biketrainer.health.HealthConnect
import io.github.tobiwan88.biketrainer.map.mapBackdrop
import io.github.tobiwan88.biketrainer.ui.R
import io.github.tobiwan88.biketrainer.ui.component.workoutTitle
import io.github.tobiwan88.biketrainer.ui.detail.FolderChoice
import io.github.tobiwan88.biketrainer.ui.detail.PlanActions
import io.github.tobiwan88.biketrainer.ui.detail.RoutePlanScreen
import io.github.tobiwan88.biketrainer.ui.detail.SessionActions
import io.github.tobiwan88.biketrainer.ui.detail.SessionScreen
import io.github.tobiwan88.biketrainer.ui.detail.WorkoutPlanScreen
import io.github.tobiwan88.biketrainer.ui.editor.EditorActions
import io.github.tobiwan88.biketrainer.ui.editor.WorkoutEditorScreen
import io.github.tobiwan88.biketrainer.ui.home.DevicePickerActions
import io.github.tobiwan88.biketrainer.ui.home.DevicePickerScreen
import io.github.tobiwan88.biketrainer.ui.home.DeviceSearch
import io.github.tobiwan88.biketrainer.ui.home.HealthActions
import io.github.tobiwan88.biketrainer.ui.home.HomeActions
import io.github.tobiwan88.biketrainer.ui.home.HomeContent
import io.github.tobiwan88.biketrainer.ui.home.HomeScreen
import io.github.tobiwan88.biketrainer.ui.home.IntensitySetting
import io.github.tobiwan88.biketrainer.ui.home.NearbyDevice
import io.github.tobiwan88.biketrainer.ui.home.OnboardingActions
import io.github.tobiwan88.biketrainer.ui.home.OnboardingScreen
import io.github.tobiwan88.biketrainer.ui.home.SettingsActions
import io.github.tobiwan88.biketrainer.ui.home.SettingsScreen
import io.github.tobiwan88.biketrainer.ui.home.WorkoutListActions
import io.github.tobiwan88.biketrainer.ui.home.WorkoutListScreen
import io.github.tobiwan88.biketrainer.ui.plan.PlanScreen
import io.github.tobiwan88.biketrainer.ui.plan.PlanScreenActions
import io.github.tobiwan88.biketrainer.ui.progress.ProgressScreen
import kotlinx.coroutines.flow.Flow
import java.text.DateFormat
import java.time.LocalDate
import java.util.Date

@Composable
fun HomeRoute(viewModel: HomeViewModel, restartApp: () -> Unit) {
    LifecycleResumeEffect(viewModel) {
        viewModel.refreshHealth()
        onPauseOrDispose {}
    }
    val settingsState by viewModel.settings.collectAsStateWithLifecycle()
    val settings = when (val state = settingsState) {
        SettingsState.Loading -> return
        is SettingsState.Loaded -> state.settings
    }
    val destination by viewModel.destination.collectAsStateWithLifecycle()
    val content by viewModel.content.collectAsStateWithLifecycle()
    val intensity by viewModel.intensity.collectAsStateWithLifecycle()
    val toOverview = { viewModel.navigateTo(HomeDestination.Overview) }
    // Keeps what was typed during onboarding while a device is chosen.
    val onboarding = rememberSaveableStateHolder()
    BackHandler(destination != HomeDestination.Overview) {
        viewModel.navigateTo((destination as? HomeDestination.WorkoutPlan)?.origin ?: HomeDestination.Overview)
    }

    if (settings == null) {
        when (destination) {
            HomeDestination.TrainerPicker -> TrainerPickerRoute(viewModel, toOverview)
            HomeDestination.StrapPicker -> StrapPickerRoute(viewModel, toOverview)
            else -> onboarding.SaveableStateProvider("onboarding") { OnboardingRoute(viewModel, restartApp) }
        }
        return
    }

    when (val current = destination) {
        HomeDestination.Overview -> OverviewRoute(viewModel, content, settings)
        HomeDestination.Workouts -> WorkoutListRoute(viewModel, content, toOverview)
        is HomeDestination.Editor -> WorkoutEditorScreen(
            current.name,
            current.blocks,
            current.isChanged,
            EditorActions(
                change = { name, blocks ->
                    viewModel.navigateTo(current.copy(name = name, blocks = blocks, isChanged = true))
                },
                save = { viewModel.saveWorkout(current) },
                back = { viewModel.navigateTo(current.origin) },
            ),
        )
        HomeDestination.Settings -> SettingsRoute(viewModel, settings, restartApp)
        HomeDestination.Progress -> ProgressRoute(viewModel, toOverview)
        HomeDestination.Plan -> PlanRoute(viewModel, toOverview)
        HomeDestination.TrainerPicker -> TrainerPickerRoute(viewModel, toOverview)
        HomeDestination.StrapPicker -> StrapPickerRoute(viewModel, toOverview)
        is HomeDestination.WorkoutPlan -> WorkoutPlanScreen(
            current.workout,
            settings.ftpWatts,
            content.trainerName,
            PlanActions(
                start = { viewModel.rideWorkout(current, settings) },
                delete = current.id?.let { id -> { viewModel.deleteWorkout(id) } },
                edit = { viewModel.editWorkout(current) }.takeIf { current.ftpTest == null },
                back = { viewModel.navigateTo(current.origin) },
            ),
            if (current.ftpTest == null) intensity.today else 100,
            current.id?.let { id ->
                val folder = content.workouts.find { it.id == id }?.folder
                FolderChoice(folder, content.folders) { viewModel.moveWorkout(id, it) }
            },
        )
        is HomeDestination.RoutePlan -> RoutePlanScreen(
            current.route,
            settings.trainerDifficultyPercent,
            content.trainerName,
            PlanActions(
                start = { viewModel.rideRoute(current, settings) },
                delete = { viewModel.deleteRoute(current.id) },
                back = toOverview,
            ),
            mapBackdrop(settings.onlineMap),
        )
        is HomeDestination.Session -> SessionRoute(viewModel, current, toOverview)
    }
}

@Composable
private fun OverviewRoute(viewModel: HomeViewModel, content: HomeContent, settings: RiderSettings) {
    val importFiles = rememberImport(viewModel)
    HomeScreen(
        content,
        HomeActions(
            chooseTrainer = { viewModel.navigateTo(HomeDestination.TrainerPicker) },
            chooseStrap = { viewModel.navigateTo(HomeDestination.StrapPicker) },
            openSettings = { viewModel.navigateTo(HomeDestination.Settings) },
            importFile = importFiles,
            openWorkout = viewModel::openWorkout,
            reportCondition = viewModel::reportCondition,
            openWorkouts = { viewModel.navigateTo(HomeDestination.Workouts) },
            openRoute = viewModel::openRoute,
            openSession = viewModel::openSession,
            startFreeRide = { viewModel.startFreeRide(settings) },
            openProgress = { viewModel.navigateTo(HomeDestination.Progress) },
            openPlan = { viewModel.navigateTo(HomeDestination.Plan) },
            acceptProposal = viewModel::acceptProposal,
            declineProposal = viewModel::declineProposal,
        ),
    )
}

@Composable
private fun ProgressRoute(viewModel: HomeViewModel, back: () -> Unit) {
    val progress by viewModel.progress.collectAsStateWithLifecycle()
    ProgressScreen(progress, back)
}

@Composable
private fun PlanRoute(viewModel: HomeViewModel, back: () -> Unit) {
    val content by viewModel.planContent.collectAsStateWithLifecycle()
    content?.let {
        PlanScreen(it, PlanScreenActions(viewModel::startPlan, viewModel::stopPlan, viewModel::openWorkout, back))
    }
}

@Composable
private fun rememberImport(viewModel: HomeViewModel): () -> Unit {
    val picker = rememberLauncherForActivityResult(OpenMultipleDocuments()) {
        if (it.isNotEmpty()) viewModel.importFiles(it)
    }
    return { picker.launch(arrayOf("*/*")) }
}

@Composable
private fun WorkoutListRoute(viewModel: HomeViewModel, content: HomeContent, back: () -> Unit) {
    val importFiles = rememberImport(viewModel)
    WorkoutListScreen(
        content,
        WorkoutListActions(
            open = viewModel::openWorkout,
            create = viewModel::newWorkout,
            importFile = importFiles,
            renameFolder = viewModel::renameFolder,
            back = back,
        ),
    )
}

@Composable
private fun SessionRoute(viewModel: HomeViewModel, session: HomeDestination.Session, back: () -> Unit) {
    val fitPicker = rememberLauncherForActivityResult(CreateDocument(BINARY)) { document ->
        document?.let { viewModel.exportSession(session.id, it) }
    }
    val intensity by viewModel.intensity.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val ftpWatts = (settings as? SettingsState.Loaded)?.settings?.ftpWatts
    val estimate = session.estimatedFtpWatts
    // Formatted here, so that a change of language shows at once.
    val startedAt = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
        .format(Date(session.startedAtMs))
    val resources = LocalResources.current
    SessionScreen(
        session.title,
        startedAt,
        session.samples,
        session.ftpWatts,
        session.effort,
        session.estimatedFtpWatts,
        session.isImported,
        SessionActions(
            rate = { viewModel.rate(session, it) },
            useFtp = viewModel::useFtp,
            exportFit = { fitPicker.launch("${resources.workoutTitle(session.title)}.fit") }.takeUnless { session.isImported },
            delete = { viewModel.deleteSession(session.id) },
            back = back,
        ),
        endsIntensityPercent = intensity.chosen.takeIf {
            it > 100 && estimate != null && ftpWatts != null && estimate > ftpWatts
        },
    )
}

@Composable
private fun OnboardingRoute(viewModel: HomeViewModel, restartApp: () -> Unit) {
    val trainer by viewModel.trainerDevice.collectAsStateWithLifecycle()
    val strap by viewModel.strapDevice.collectAsStateWithLifecycle()
    OnboardingScreen(
        trainer?.name,
        strap?.name,
        OnboardingActions(
            chooseTrainer = { viewModel.navigateTo(HomeDestination.TrainerPicker) },
            chooseStrap = { viewModel.navigateTo(HomeDestination.StrapPicker) },
            restoreBackup = rememberRestore(viewModel, restartApp),
            finish = viewModel::finishOnboarding,
        ),
    )
}

@Composable
private fun rememberRestore(viewModel: HomeViewModel, restartApp: () -> Unit): () -> Unit {
    val picker = rememberLauncherForActivityResult(OpenDocument()) { document ->
        document?.let { viewModel.restoreBackup(it, onStaged = restartApp) }
    }
    return { picker.launch(arrayOf("*/*")) }
}

@Composable
private fun SettingsRoute(viewModel: HomeViewModel, settings: RiderSettings, restartApp: () -> Unit) {
    val exportPicker = rememberLauncherForActivityResult(CreateDocument(BINARY)) { it?.let(viewModel::exportBackup) }
    val intensity by viewModel.intensity.collectAsStateWithLifecycle()
    val health by viewModel.healthSetting.collectAsStateWithLifecycle()
    SettingsScreen(
        settings,
        SettingsActions(
            save = viewModel::saveSettings,
            exportBackup = { exportPicker.launch("bike-trainer-${LocalDate.now()}.db") },
            restoreBackup = rememberRestore(viewModel, restartApp),
            back = { viewModel.navigateTo(HomeDestination.Overview) },
            endComeback = viewModel::endComeback,
            health = rememberHealthActions(viewModel),
        ),
        IntensitySetting(intensity.chosen, intensity.comeback),
        health,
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
private fun TrainerPickerRoute(viewModel: HomeViewModel, back: () -> Unit) = DevicePickerRoute(
    title = stringResource(R.string.choose_trainer),
    hint = stringResource(R.string.search_trainer_hint),
    withoutDevice = stringResource(R.string.simulated_trainer),
    search = viewModel::searchTrainers,
    select = viewModel::selectTrainer,
    back = back,
)

@Composable
private fun StrapPickerRoute(viewModel: HomeViewModel, back: () -> Unit) = DevicePickerRoute(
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
                permissionRequest.launch(arrayOf(BLUETOOTH_SCAN, BLUETOOTH_CONNECT, POST_NOTIFICATIONS))
            },
            select = select,
            back = back,
        ),
    )
}

private const val BINARY = "application/octet-stream"
