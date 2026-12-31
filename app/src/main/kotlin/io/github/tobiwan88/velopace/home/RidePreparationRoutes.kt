package io.github.tobiwan88.velopace.home

import androidx.compose.runtime.Composable
import io.github.tobiwan88.velopace.domain.RiderSettings
import io.github.tobiwan88.velopace.map.mapBackdrop
import io.github.tobiwan88.velopace.training.WorkoutIntensity
import io.github.tobiwan88.velopace.ui.detail.FolderChoice
import io.github.tobiwan88.velopace.ui.detail.RidePreparationActions
import io.github.tobiwan88.velopace.ui.detail.RoutePreparationScreen
import io.github.tobiwan88.velopace.ui.detail.WorkoutPreparationScreen
import io.github.tobiwan88.velopace.ui.home.HomeContent

@Composable
fun WorkoutPreparationRoute(
    viewModel: HomeViewModel,
    preparation: HomeDestination.WorkoutPreparation,
    content: HomeContent,
    settings: RiderSettings,
    intensity: WorkoutIntensity,
) {
    WorkoutPreparationScreen(
        preparation.workout,
        settings.ftpWatts,
        content.trainerName,
        RidePreparationActions(
            start = { viewModel.rideWorkout(preparation, settings) },
            delete = preparation.id?.let { id -> { viewModel.deleteWorkout(id) } },
            edit = { viewModel.editWorkout(preparation) }.takeIf { preparation.ftpTest == null },
            back = { viewModel.navigateTo(preparation.origin) },
        ),
        intensity.startingPercent(preparation.ftpTest),
        preparation.id?.let { id ->
            val folder = content.workouts.find { it.id == id }?.folder
            FolderChoice(folder, content.folders) { viewModel.moveWorkout(id, it) }
        },
        startWithCadence = if (preparation.ftpTest == null) {
            { plan -> viewModel.rideWorkout(preparation, settings, plan) }
        } else {
            null
        },
    )
}

@Composable
fun RoutePreparationRoute(
    viewModel: HomeViewModel,
    preparation: HomeDestination.RoutePreparation,
    content: HomeContent,
    settings: RiderSettings,
    back: () -> Unit,
) {
    RoutePreparationScreen(
        preparation.route,
        settings.trainerDifficultyPercent,
        content.trainerName,
        RidePreparationActions(
            start = { viewModel.rideRoute(preparation, settings) },
            delete = { viewModel.deleteRoute(preparation.id) },
            back = back,
        ),
        mapBackdrop(settings),
    )
}
