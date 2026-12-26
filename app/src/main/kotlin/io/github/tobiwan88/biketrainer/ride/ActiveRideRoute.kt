package io.github.tobiwan88.biketrainer.ride

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tobiwan88.biketrainer.domain.TrainerTelemetry
import io.github.tobiwan88.biketrainer.map.mapBackdrop
import io.github.tobiwan88.biketrainer.route.RouteRide
import io.github.tobiwan88.biketrainer.ui.ride.FreeRideActions
import io.github.tobiwan88.biketrainer.ui.ride.FreeRideScreen
import io.github.tobiwan88.biketrainer.ui.ride.RideActions
import io.github.tobiwan88.biketrainer.ui.ride.RouteRideScreen
import io.github.tobiwan88.biketrainer.ui.ride.WorkoutActions
import io.github.tobiwan88.biketrainer.ui.ride.WorkoutRideScreen
import io.github.tobiwan88.biketrainer.workout.FreeRide
import io.github.tobiwan88.biketrainer.workout.WorkoutRide
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay

@Composable
fun ActiveRideRoute(activeRide: ActiveRide, stop: () -> Unit) {
    val link by activeRide.trainer.link.collectAsStateWithLifecycle()
    val live by activeRide.telemetry.collectAsStateWithLifecycle(TrainerTelemetry())
    val telemetry = live.copy(powerWatts = steadyPower(live.powerWatts))
    val notice by activeRide.notice.collectAsStateWithLifecycle()
    val actions = RideActions(activeRide.ride::pause, activeRide.ride::resume, stop)

    when (val ride = activeRide.ride) {
        is WorkoutRide -> {
            val state by ride.state.collectAsStateWithLifecycle()
            val workoutActions = WorkoutActions(ride::skipStep, ride::adjustIntensity, ride::setErg)
            WorkoutRideScreen(state, link, telemetry, actions, workoutActions, notice)
        }
        is RouteRide -> {
            val state by ride.state.collectAsStateWithLifecycle()
            val map = mapBackdrop(activeRide.settings.onlineMap)
            RouteRideScreen(state, link, telemetry, actions, ride::adjustDifficulty, map, notice)
        }
        is FreeRide -> {
            val state by ride.state.collectAsStateWithLifecycle()
            FreeRideScreen(state, link, telemetry, actions, FreeRideActions(ride::select, ride::adjust), notice)
        }
    }
}

/** The average of the last three seconds. Standing still and lost signal show at once. */
@Composable
private fun steadyPower(watts: Int?): Int? {
    val latest by rememberUpdatedState(watts)
    val average by produceState(watts) {
        val window = ArrayDeque<Int>()
        while (true) {
            val now = latest
            if (now == null || now == 0) window.clear() else window.addLast(now)
            if (window.size > SMOOTHED_SECONDS) window.removeFirst()
            value = if (window.isEmpty()) now else window.average().roundToInt()
            delay(1.seconds)
        }
    }
    return if (watts == null || watts == 0) watts else average
}

private const val SMOOTHED_SECONDS = 3
