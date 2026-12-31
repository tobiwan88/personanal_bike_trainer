package io.github.tobiwan88.velopace.home

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import io.github.tobiwan88.velopace.domain.RiderSettings
import io.github.tobiwan88.velopace.training.WorkoutIntensity
import io.github.tobiwan88.velopace.ui.editor.EditorActions
import io.github.tobiwan88.velopace.ui.editor.WorkoutEditorScreen
import io.github.tobiwan88.velopace.ui.home.HomeActions
import io.github.tobiwan88.velopace.ui.home.HomeContent
import io.github.tobiwan88.velopace.ui.home.HomeScreen
import io.github.tobiwan88.velopace.ui.home.OnboardingActions
import io.github.tobiwan88.velopace.ui.home.OnboardingScreen
import io.github.tobiwan88.velopace.ui.home.WorkoutListActions
import io.github.tobiwan88.velopace.ui.home.WorkoutListScreen
import io.github.tobiwan88.velopace.ui.plan.TrainingPlanActions
import io.github.tobiwan88.velopace.ui.plan.TrainingPlanContent
import io.github.tobiwan88.velopace.ui.plan.TrainingPlanScreen
import io.github.tobiwan88.velopace.ui.progress.ProgressScreen

@Composable
fun HomeRoute(viewModel: HomeViewModel, restartApp: () -> Unit) {
    val lifecycle = LocalLifecycleOwner.current
    LaunchedEffect(viewModel, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { viewModel.keepHealthCurrent() }
    }
    val settingsState by viewModel.settings.collectAsStateWithLifecycle()
    val settings = when (val state = settingsState) {
        SettingsState.Loading -> return
        is SettingsState.Loaded -> state.settings
    }
    val destination by viewModel.destination.collectAsStateWithLifecycle()
    val content by viewModel.content.collectAsStateWithLifecycle()
    val training by viewModel.training.collectAsStateWithLifecycle()
    val intensity = training?.intensity
    val toOverview = { viewModel.navigateTo(HomeDestination.Overview) }
    // Keeps what was typed during onboarding while a device is chosen.
    val onboarding = rememberSaveableStateHolder()
    BackHandler(destination != HomeDestination.Overview) {
        viewModel.navigateTo((destination as? HomeDestination.WorkoutPreparation)?.origin ?: HomeDestination.Overview)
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
        is HomeDestination.Editor -> EditorRoute(viewModel, current)
        HomeDestination.Settings -> SettingsRoute(viewModel, settings, intensity, content.sessions, restartApp)
        HomeDestination.Progress -> ProgressRoute(viewModel, toOverview)
        HomeDestination.TrainingPlan -> TrainingPlanRoute(viewModel, training?.plan?.copy(routes = content.routes.orEmpty()), toOverview)
        HomeDestination.TrainerPicker -> TrainerPickerRoute(viewModel, toOverview)
        HomeDestination.StrapPicker -> StrapPickerRoute(viewModel, toOverview)
        is HomeDestination.WorkoutPreparation ->
            WorkoutPreparationRoute(viewModel, current, content, settings, intensity ?: WorkoutIntensity())
        is HomeDestination.RoutePreparation ->
            RoutePreparationRoute(viewModel, current, content, settings, toOverview)
        is HomeDestination.Session -> SessionRoute(viewModel, current, training, toOverview)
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
            saveCalendar = viewModel::saveCalendar,
            openWorkouts = { viewModel.navigateTo(HomeDestination.Workouts) },
            openRoute = viewModel::openRoute,
            openSession = viewModel::openSession,
            startFreeRide = { viewModel.startFreeRide(settings) },
            openProgress = { viewModel.navigateTo(HomeDestination.Progress) },
            openTrainingPlan = { viewModel.navigateTo(HomeDestination.TrainingPlan) },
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
private fun TrainingPlanRoute(viewModel: HomeViewModel, content: TrainingPlanContent?, back: () -> Unit) {
    content?.let {
        val actions = TrainingPlanActions(
            start = viewModel::startTrainingPlan,
            stop = viewModel::stopTrainingPlan,
            saveCalendar = viewModel::saveCalendar,
            openWorkout = viewModel::openWorkout,
            back = back,
        )
        TrainingPlanScreen(it, actions)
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
private fun EditorRoute(viewModel: HomeViewModel, editor: HomeDestination.Editor) {
    WorkoutEditorScreen(
        editor.name,
        editor.blocks,
        editor.isChanged,
        EditorActions(
            change = { name, blocks ->
                viewModel.navigateTo(editor.copy(name = name, blocks = blocks, isChanged = true))
            },
            save = { viewModel.saveWorkout(editor) },
            back = { viewModel.navigateTo(editor.origin) },
        ),
    )
}

/** The type under which the system saves a backup or a .fit file without changing its name. */
internal const val BINARY_FILE = "application/octet-stream"
