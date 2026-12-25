package io.github.tobiwan88.biketrainer.ui.ride

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
        left = Figure(stringResource(R.string.kilometers, (ride.remainingMeters / 1000).toDecimals(1)), stringResource(R.string.to_go)),
        right = Figure(stringResource(R.string.grade_percent, ride.gradePercent.toDecimals(1)), stringResource(R.string.grade)),
    )
    RideLayout(
        instruction = instruction,
        power = powerFigure(telemetry),
        figures = listOf(
            Figure(ride.speedKph.toDecimals(1), stringResource(R.string.speed)),
            cadenceFigure(telemetry),
            heartRateFigure(telemetry),
        ),
        plan = { chart ->
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Text(ride.route.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    ride.clock.ridden.toClock(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            ElevationProfile(ride.route, chart, ride.distanceMeters)
        },
    ) {
        if (ride.clock.isPaused) {
            PausedControls(actions)
        } else {
            ControlRow { QuietButton(stringResource(R.string.pause), Modifier.weight(1f), actions.pause) }
        }
    }
}
