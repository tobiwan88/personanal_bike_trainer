package io.github.tobiwan88.biketrainer.ride

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tobiwan88.biketrainer.domain.TrainerTelemetry
import io.github.tobiwan88.biketrainer.route.RouteRide
import io.github.tobiwan88.biketrainer.ui.ride.RideActions
import io.github.tobiwan88.biketrainer.ui.ride.RouteRideScreen
import io.github.tobiwan88.biketrainer.ui.ride.WorkoutActions
import io.github.tobiwan88.biketrainer.ui.ride.WorkoutRideScreen
import io.github.tobiwan88.biketrainer.workout.WorkoutRide

@Composable
fun ActiveRideRoute(activeRide: ActiveRide, stop: () -> Unit) {
    val link by activeRide.trainer.link.collectAsStateWithLifecycle()
    val telemetry by activeRide.telemetry.collectAsStateWithLifecycle(TrainerTelemetry())
    val actions = RideActions(activeRide.ride::pause, activeRide.ride::resume, stop)

    when (val ride = activeRide.ride) {
        is WorkoutRide -> {
            val state by ride.state.collectAsStateWithLifecycle()
            WorkoutRideScreen(state, link, telemetry, actions, WorkoutActions(ride::skipStep, ride::adjustIntensity))
        }
        is RouteRide -> {
            val state by ride.state.collectAsStateWithLifecycle()
            RouteRideScreen(state, link, telemetry, actions)
        }
    }
}
