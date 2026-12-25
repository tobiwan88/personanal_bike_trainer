package io.github.tobiwan88.biketrainer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.tobiwan88.biketrainer.domain.RideState
import io.github.tobiwan88.biketrainer.domain.StepTarget
import io.github.tobiwan88.biketrainer.domain.TrainerLink
import io.github.tobiwan88.biketrainer.domain.TrainerLoad
import io.github.tobiwan88.biketrainer.domain.TrainerTelemetry
import io.github.tobiwan88.biketrainer.domain.Workout
import io.github.tobiwan88.biketrainer.domain.WorkoutStep
import io.github.tobiwan88.biketrainer.route.RouteRideState
import io.github.tobiwan88.biketrainer.workout.LoadState
import io.github.tobiwan88.biketrainer.workout.WorkoutPlayback
import io.github.tobiwan88.biketrainer.workout.WorkoutRideState
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

class RideActions(val pause: () -> Unit, val resume: () -> Unit, val stop: () -> Unit)

class WorkoutActions(val skipStep: () -> Unit, val adjustIntensity: (deltaPercent: Int) -> Unit)

@Composable
fun WorkoutRideScreen(
    ride: WorkoutRideState,
    link: TrainerLink,
    telemetry: TrainerTelemetry,
    actions: RideActions,
    workoutActions: WorkoutActions,
) = RideLayout(
    status = when {
        ride.loadState is LoadState.CadenceProtection && link == TrainerLink.READY && !ride.playback.isPaused ->
            stringResource(R.string.cadence_protection)
        else -> rideStatus(ride, link)
    },
    telemetry = telemetry,
    details = {
        Metric(ride.playback.stepRemaining.toClock(), stringResource(R.string.remaining))
        Metric("${ride.playback.intensityPercent} %", stringResource(R.string.intensity))
    },
) {
    ButtonRow {
        ControlButton(R.string.less, Modifier.weight(1f)) { workoutActions.adjustIntensity(-5) }
        ControlButton(R.string.more, Modifier.weight(1f)) { workoutActions.adjustIntensity(5) }
    }
    ButtonRow {
        RideButtons(ride.clock.isPaused, actions) {
            ControlButton(R.string.skip, Modifier.weight(1f), workoutActions.skipStep)
        }
    }
}

@Composable
fun RouteRideScreen(ride: RouteRideState, link: TrainerLink, telemetry: TrainerTelemetry, actions: RideActions) =
    RideLayout(
        status = rideStatus(ride, link),
        telemetry = telemetry,
        details = {
            Metric("%.1f".format(ride.speedKph), stringResource(R.string.speed))
            Metric("%.1f %%".format(ride.gradePercent), stringResource(R.string.grade))
        },
    ) {
        Metric("%.2f km".format(ride.remainingMeters / 1000), stringResource(R.string.remaining))
        ButtonRow { RideButtons(ride.clock.isPaused, actions) }
    }

@Composable
private fun RideLayout(
    status: String,
    telemetry: TrainerTelemetry,
    details: @Composable () -> Unit,
    controls: @Composable () -> Unit,
) {
    Column(
        Modifier.safeDrawingPadding().padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(status, color = MaterialTheme.colorScheme.primary, fontSize = 24.sp)
        Text("${telemetry.powerWatts ?: NO_VALUE}", fontSize = 128.sp, fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
            Metric("${telemetry.cadenceRpm?.roundToInt() ?: NO_VALUE}", stringResource(R.string.cadence))
            Metric("${telemetry.heartRateBpm ?: NO_VALUE}", stringResource(R.string.heart_rate))
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) { details() }
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) { controls() }
    }
}

@Composable
private fun rideStatus(ride: RideState, link: TrainerLink): String = when {
    ride.isFinished -> stringResource(R.string.finished)
    link != TrainerLink.READY -> stringResource(R.string.connecting)
    ride.clock.isPaused -> stringResource(R.string.paused)
    else -> when (val load = ride.load) {
        is TrainerLoad.TargetPower -> stringResource(R.string.target_watts, load.watts)
        is TrainerLoad.RoadGrade -> ""
        TrainerLoad.Free -> stringResource(R.string.free_mode)
    }
}

@Composable
private fun Metric(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 56.sp, fontWeight = FontWeight.Bold)
        Text(label, fontSize = 18.sp)
    }
}

@Composable
private fun ButtonRow(content: @Composable RowScope.() -> Unit) =
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), content = content)

@Composable
private fun RowScope.RideButtons(
    isPaused: Boolean,
    actions: RideActions,
    whileRiding: @Composable () -> Unit = {},
) {
    if (isPaused) {
        ControlButton(R.string.resume, Modifier.weight(1f), actions.resume)
        ControlButton(R.string.stop, Modifier.weight(1f), actions.stop)
    } else {
        ControlButton(R.string.pause, Modifier.weight(1f), actions.pause)
        whileRiding()
    }
}

@Composable
private fun ControlButton(label: Int, modifier: Modifier, onClick: () -> Unit) {
    Button(onClick, modifier.height(72.dp)) { Text(stringResource(label), fontSize = 22.sp) }
}

private fun Duration.toClock() = toComponents { minutes, seconds, _ -> "%d:%02d".format(minutes, seconds) }

private const val NO_VALUE = "–"

@Preview
@Composable
private fun WorkoutRideScreenPreview() = BikeTrainerTheme {
    val workout = Workout("Preview", listOf(WorkoutStep(8.minutes, StepTarget.FtpPercent(90.0))))
    WorkoutRideScreen(
        ride = WorkoutRideState(WorkoutPlayback(workout), LoadState.PowerHold(225)),
        link = TrainerLink.READY,
        telemetry = TrainerTelemetry(powerWatts = 223, cadenceRpm = 91.0, heartRateBpm = 148),
        actions = RideActions({}, {}, {}),
        workoutActions = WorkoutActions({}, {}),
    )
}
