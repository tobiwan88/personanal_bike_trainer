package io.github.tobiwan88.velopace.home

import io.github.tobiwan88.velopace.domain.FtpTest
import io.github.tobiwan88.velopace.domain.IntervalReview
import io.github.tobiwan88.velopace.domain.PreviousWorkout
import io.github.tobiwan88.velopace.domain.RideDifficulty
import io.github.tobiwan88.velopace.domain.RideLimiter
import io.github.tobiwan88.velopace.domain.RideSample
import io.github.tobiwan88.velopace.domain.Route
import io.github.tobiwan88.velopace.domain.Workout
import io.github.tobiwan88.velopace.domain.WorkoutComparison
import io.github.tobiwan88.velopace.workout.WorkoutBlock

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
    data object TrainingPlan : HomeDestination

    /** [id] is null for a built-in workout. Back returns to [origin]. */
    data class WorkoutPreparation(
        val id: Long?,
        val workout: Workout,
        val ftpTest: FtpTest? = null,
        val origin: HomeDestination = Overview,
    ) : HomeDestination
    data class RoutePreparation(val id: Long, val route: Route) : HomeDestination
    data class Session(
        val id: Long,
        val title: String,
        val startedAtMs: Long,
        val samples: List<RideSample>,
        val ftpWatts: Int,
        val effort: Int?,
        val estimatedFtpWatts: Int?,
        val isImported: Boolean,
        /** Set for an FTP test whose effort was not completed, so it has no estimate. */
        val uncompletedTest: FtpTest? = null,
        val note: String = "",
        val intervals: List<IntervalReview> = emptyList(),
        val difficulty: RideDifficulty? = null,
        val limiter: RideLimiter? = null,
        val previousWorkouts: List<PreviousWorkout> = emptyList(),
        val comparison: WorkoutComparison? = null,
    ) : HomeDestination
}
