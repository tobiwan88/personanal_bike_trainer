package io.github.tobiwan88.biketrainer.ui.component

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources
import io.github.tobiwan88.biketrainer.domain.FtpTest
import io.github.tobiwan88.biketrainer.ui.R
import io.github.tobiwan88.biketrainer.workout.FreeRide
import io.github.tobiwan88.biketrainer.workout.plan.WorkoutCatalogue

/**
 * [title] in the rider's language if the app gave it. Workouts and rides keep their English names when
 * stored, so that history and plan recognise them in every language. Other titles are the rider's own.
 */
fun Resources.workoutTitle(title: String): String {
    if (title !in BuiltInTitles) return title
    Named[title]?.let { return getString(it) }
    for ((pattern, text) in Patterns) {
        pattern.matchEntire(title)?.let { return getString(text, it.groupValues[1]) }
    }
    // Tempo and VO₂max read the same in German.
    return title
}

@Composable
internal fun workoutTitle(title: String): String = LocalResources.current.workoutTitle(title)

private val BuiltInTitles: Set<String> by lazy {
    val tests = FtpTest.entries.map { WorkoutCatalogue.ftpTest(it).name }
    (WorkoutCatalogue.workouts.map { it.workout.name } + tests + FreeRide.TITLE).toSet()
}

private val Named = mapOf(
    FreeRide.TITLE to R.string.free_ride,
    "FTP ramp test" to R.string.workout_ramp_test,
    "FTP 20 minute test" to R.string.workout_twenty_minute_test,
    "Short recovery spin" to R.string.workout_short_recovery,
    "Recovery spin" to R.string.workout_recovery,
    "Rolling endurance" to R.string.workout_rolling_endurance,
)

private val Patterns = listOf(
    Regex("Endurance (.+)") to R.string.workout_endurance,
    Regex("Sweet spot (.+)") to R.string.workout_sweet_spot,
    Regex("Threshold (.+)") to R.string.workout_threshold,
    Regex("Over-unders (.+)") to R.string.workout_over_unders,
    Regex("Long intervals (.+)") to R.string.workout_long_intervals,
    Regex("30/15 × (\\d+) sets") to R.string.workout_short_intervals,
)
