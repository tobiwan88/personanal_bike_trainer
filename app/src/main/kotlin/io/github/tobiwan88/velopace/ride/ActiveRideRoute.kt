package io.github.tobiwan88.velopace.ride

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tobiwan88.velopace.domain.TrainerTelemetry
import io.github.tobiwan88.velopace.map.mapBackdrop
import io.github.tobiwan88.velopace.route.RouteRide
import io.github.tobiwan88.velopace.ui.ride.FreeRideActions
import io.github.tobiwan88.velopace.ui.ride.FreeRideScreen
import io.github.tobiwan88.velopace.ui.ride.RideActions
import io.github.tobiwan88.velopace.ui.ride.RouteRideScreen
import io.github.tobiwan88.velopace.ui.ride.WorkoutActions
import io.github.tobiwan88.velopace.ui.ride.WorkoutRideScreen
import io.github.tobiwan88.velopace.workout.FreeRide
import io.github.tobiwan88.velopace.workout.WorkoutRide
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay

@Composable
fun ActiveRideRoute(activeRide: ActiveRide, stop: () -> Unit) {
    val link by activeRide.trainer.link.collectAsStateWithLifecycle()
    val live by activeRide.telemetry.collectAsStateWithLifecycle(TrainerTelemetry())
    val telemetry = live.copy(powerWatts = key(live.powerSource) { steadyPower(live.powerWatts) })
    val notice by activeRide.notice.collectAsStateWithLifecycle()
    val capabilities by activeRide.trainer.capabilities.collectAsStateWithLifecycle()
    val actions = RideActions(activeRide.ride::pause, activeRide.ride::resume, stop)

    when (val ride = activeRide.ride) {
        is WorkoutRide -> {
            val state by ride.state.collectAsStateWithLifecycle()
            val workoutActions = WorkoutActions(ride::skipStep, ride::adjustIntensity, ride::setErg, ride::answerCoach)
            WorkoutRideScreen(state, link, telemetry, actions, workoutActions, notice, capabilities)
        }
        is RouteRide -> {
            val state by ride.state.collectAsStateWithLifecycle()
            val map = mapBackdrop(activeRide.settings)
            RouteRideScreen(state, link, telemetry, actions, ride::adjustDifficulty, map, notice, capabilities)
        }
        is FreeRide -> {
            val state by ride.state.collectAsStateWithLifecycle()
            val freeRideActions = FreeRideActions(ride::select, ride::adjust)
            FreeRideScreen(state, link, telemetry, actions, freeRideActions, notice, capabilities)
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
