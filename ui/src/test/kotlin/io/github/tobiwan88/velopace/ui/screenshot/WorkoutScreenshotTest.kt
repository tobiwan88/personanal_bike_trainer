package io.github.tobiwan88.velopace.ui.screenshot

import androidx.compose.runtime.Composable
import io.github.tobiwan88.velopace.ui.R
import io.github.tobiwan88.velopace.ui.detail.FolderChoice
import io.github.tobiwan88.velopace.ui.detail.RidePreparationActions
import io.github.tobiwan88.velopace.ui.detail.RoutePreparationScreen
import io.github.tobiwan88.velopace.ui.detail.WorkoutPreparationScreen
import io.github.tobiwan88.velopace.ui.editor.EditorActions
import io.github.tobiwan88.velopace.ui.editor.WorkoutEditorScreen
import io.github.tobiwan88.velopace.ui.home.HomeContent
import io.github.tobiwan88.velopace.ui.home.WorkoutEntry
import io.github.tobiwan88.velopace.ui.home.WorkoutListActions
import io.github.tobiwan88.velopace.ui.home.WorkoutListScreen
import io.github.tobiwan88.velopace.workout.plan.WorkoutCatalogue
import io.github.tobiwan88.velopace.workout.plan.WorkoutKind
import io.github.tobiwan88.velopace.workout.toBlocks
import kotlin.test.Test

open class WorkoutScreenshotTest : ScreenshotTest() {
    @Test fun workoutPlanEased() = capture("plan-workout-eased") {
        val actions = RidePreparationActions({}, {}, {}, edit = {})
        WorkoutPreparationScreen(intervals, ftpWatts = 250, trainerName = "DIRETO XR 0412", actions, intensityPercent = 95)
    }

    @Test fun workoutList() = capture("workout-list") {
        val entries = WorkoutCatalogue.workouts.map { WorkoutEntry(null, it.workout, kind = it.kind) }
        WorkoutListScreen(HomeContent(workouts = entries), listActions)
    }

    private val listActions = WorkoutListActions({}, {}, {}, { _, _ -> }, {})

    private val ownWorkouts = listOf(
        WorkoutEntry(1, intervals),
        WorkoutEntry(2, sweetSpot, folder = "Winter"),
        WorkoutEntry(3, intervals.copy(name = "Openers before the race"), folder = "Race week"),
    )

    private val folders = FolderChoice("Winter", listOf("Race week", "Winter")) {}

    @Test fun workoutListFolders() = capture("workout-list-folders") {
        WorkoutListScreen(HomeContent(workouts = ownWorkouts), listActions)
    }

    @Test fun editFolder() = capture("folder-edit", tap = text(R.string.edit), dialog = true) {
        WorkoutListScreen(HomeContent(workouts = ownWorkouts), listActions)
    }

    @Test fun ownWorkoutPlan() = capture("plan-workout-own") { OwnWorkoutPlan() }

    @Test fun chooseFolder() = capture("folder-choose", tap = "Winter", dialog = true) { OwnWorkoutPlan() }

    @Composable
    private fun OwnWorkoutPlan() = WorkoutPreparationScreen(
        sweetSpot,
        ftpWatts = 250,
        trainerName = "DIRETO XR 0412",
        RidePreparationActions({}, {}, {}, edit = {}),
        folder = folders,
    )

    private val overUnders = WorkoutCatalogue.of(WorkoutKind.THRESHOLD).last { it.workout.name.startsWith("Over") }.workout

    @Test fun overUndersPlan() = capture("plan-over-unders") {
        WorkoutPreparationScreen(overUnders, ftpWatts = 250, trainerName = null, RidePreparationActions({}, null, {}, edit = {}))
    }

    @Test fun overUndersEditor() = capture("workout-editor-over-unders") {
        WorkoutEditorScreen("Over-unders", overUnders.toBlocks(), false, EditorActions({ _, _ -> }, {}, {}))
    }

    @Test fun workoutEditor() = capture("workout-editor") {
        WorkoutEditorScreen("Tuesday 4 × 4", WorkoutCatalogue.pick(WorkoutKind.VO2_MAX, 45).toBlocks(), false, EditorActions({ _, _ -> }, {}, {}))
    }

    @Test fun workoutEditorEmpty() = capture("workout-editor-new") {
        WorkoutEditorScreen("", emptyList(), false, EditorActions({ _, _ -> }, {}, {}))
    }

    @Test fun workoutPlan() = capture("plan-workout") {
        WorkoutPreparationScreen(intervals, ftpWatts = 250, trainerName = "DIRETO XR 0412", RidePreparationActions({}, {}, {}, edit = {}))
    }

    @Test fun routePlan() = capture("plan-route") {
        RoutePreparationScreen(route, trainerDifficultyPercent = 50, trainerName = "DIRETO XR 0412", RidePreparationActions({}, {}, {}))
    }

    @Test fun routePlanMap() = capture("plan-route-map") {
        RoutePreparationScreen(route, trainerDifficultyPercent = 50, trainerName = null, RidePreparationActions({}, {}, {}), fakeMap)
    }
}

/** The same screens in German, where words are longer. */
class GermanWorkoutScreenshotTest : WorkoutScreenshotTest() {
    override val language = GERMAN
}
