package io.github.tobiwan88.biketrainer.home

import io.github.tobiwan88.biketrainer.domain.FtpTest
import io.github.tobiwan88.biketrainer.domain.RideSample
import io.github.tobiwan88.biketrainer.domain.Route
import io.github.tobiwan88.biketrainer.domain.Workout
import io.github.tobiwan88.biketrainer.workout.WorkoutBlock

sealed interface HomeDestination {
    data object Overview : HomeDestination
    data object Workouts : HomeDestination
    /** [id] is null until a new workout is saved. Back returns to [origin]. */
    data class Editor(
        val id: Long?,
        val name: String,
        val blocks: List<WorkoutBlock>,
        val origin: HomeDestination,
        val isChanged: Boolean = false,
    ) : HomeDestination

    data object TrainerPicker : HomeDestination
    data object StrapPicker : HomeDestination
    data object Settings : HomeDestination
    data object Progress : HomeDestination

    /** [id] is null for a built-in workout. */
    data class WorkoutPlan(
        val id: Long?,
        val workout: Workout,
        val ftpTest: FtpTest? = null,
        val isFromList: Boolean = false,
    ) : HomeDestination
    data class RoutePlan(val id: Long, val route: Route) : HomeDestination
    data class Session(
        val id: Long,
        val title: String,
        val startedAt: String,
        val samples: List<RideSample>,
        val ftpWatts: Int,
        val effort: Int?,
        val estimatedFtpWatts: Int?,
        val isImported: Boolean,
    ) : HomeDestination
}
