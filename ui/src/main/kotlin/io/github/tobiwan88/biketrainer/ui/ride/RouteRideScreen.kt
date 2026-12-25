package io.github.tobiwan88.biketrainer.ui.ride

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.tobiwan88.biketrainer.domain.TrainerLink
import io.github.tobiwan88.biketrainer.domain.TrainerTelemetry
import io.github.tobiwan88.biketrainer.route.RouteRideState
import io.github.tobiwan88.biketrainer.ui.R
import io.github.tobiwan88.biketrainer.ui.chart.ElevationProfile
import io.github.tobiwan88.biketrainer.ui.component.Figure
import io.github.tobiwan88.biketrainer.ui.component.QuietButton
import io.github.tobiwan88.biketrainer.ui.component.toClock
import io.github.tobiwan88.biketrainer.ui.component.toDecimals
import io.github.tobiwan88.biketrainer.ui.theme.TrainingZone

@Composable
fun RouteRideScreen(ride: RouteRideState, link: TrainerLink, telemetry: TrainerTelemetry, actions: RideActions) {
    val instruction = rideNotice(ride, link) ?: Instruction.Ride(
        TrainingZone.ofGradePercent(ride.gradePercent).color,
        left = Figure((ride.remainingMeters / 1000).toDecimals(1), stringResource(R.string.km_to_go)),
        right = Figure(ride.gradePercent.toDecimals(1), stringResource(R.string.percent_grade)),
    )
    RideLayout(
        instruction = instruction,
        mainFigure = powerFigure(telemetry),
        figures = listOf(
            Figure(ride.speedKph.toDecimals(1), stringResource(R.string.speed)),
            cadenceFigure(telemetry),
            heartRateFigure(telemetry),
        ),
        plan = { chart ->
            val climb = ride.route.ascentMetersAfter(ride.distanceMeters).toDecimals(0)
            PlanLine(ride.route.name, stringResource(R.string.climb_left, climb, ride.clock.ridden.toClock()))
            ElevationProfile(ride.route, chart, ride.distanceMeters)
        },
    ) {
        if (ride.clock.isHalted) {
            HaltedControls(ride.clock, actions)
        } else {
            ControlRow { QuietButton(stringResource(R.string.pause), Modifier.weight(1f), actions.pause) }
        }
    }
}
