package io.github.tobiwan88.biketrainer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.tobiwan88.biketrainer.domain.StepTarget
import io.github.tobiwan88.biketrainer.domain.TrainerLoad
import io.github.tobiwan88.biketrainer.domain.TrainerTelemetry
import io.github.tobiwan88.biketrainer.domain.Workout
import io.github.tobiwan88.biketrainer.domain.WorkoutStep
import io.github.tobiwan88.biketrainer.workout.LoadState
import io.github.tobiwan88.biketrainer.workout.WorkoutPlayback
import io.github.tobiwan88.biketrainer.workout.WorkoutRideState
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

data class RideActions(
    val pause: () -> Unit,
    val resume: () -> Unit,
    val skipStep: () -> Unit,
    val adjustIntensity: (deltaPercent: Int) -> Unit,
)

@Composable
fun RideScreen(ride: WorkoutRideState, telemetry: TrainerTelemetry, actions: RideActions) {
    MaterialTheme(HighContrastColors) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                Modifier.safeDrawingPadding().padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(statusText(ride), color = MaterialTheme.colorScheme.primary, fontSize = 24.sp)
                Text("${telemetry.powerWatts ?: NO_VALUE}", fontSize = 128.sp, fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                    Metric("${telemetry.cadenceRpm?.roundToInt() ?: NO_VALUE}", stringResource(R.string.cadence))
                    Metric("${telemetry.heartRateBpm ?: NO_VALUE}", stringResource(R.string.heart_rate))
                }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                    Metric(ride.playback.stepRemaining.toClock(), stringResource(R.string.remaining))
                    Metric("${ride.playback.intensityPercent} %", stringResource(R.string.intensity))
                }
                Controls(ride.playback.isPaused, actions)
            }
        }
    }
}

@Composable
private fun statusText(ride: WorkoutRideState): String = when {
    ride.playback.isFinished -> stringResource(R.string.finished)
    ride.loadState == LoadState.LinkLost -> stringResource(R.string.link_lost)
    ride.playback.isPaused -> stringResource(R.string.paused)
    ride.loadState is LoadState.CadenceProtection -> stringResource(R.string.cadence_protection)
    else -> when (val load = ride.loadState.load) {
        is TrainerLoad.TargetPower -> stringResource(R.string.target_watts, load.watts)
        else -> stringResource(R.string.free_mode)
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
private fun Controls(isPaused: Boolean, actions: RideActions) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ControlButton(R.string.less, Modifier.weight(1f)) { actions.adjustIntensity(-5) }
            ControlButton(R.string.more, Modifier.weight(1f)) { actions.adjustIntensity(5) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (isPaused) {
                ControlButton(R.string.resume, Modifier.weight(1f), actions.resume)
            } else {
                ControlButton(R.string.pause, Modifier.weight(1f), actions.pause)
            }
            ControlButton(R.string.skip, Modifier.weight(1f), actions.skipStep)
        }
    }
}

@Composable
private fun ControlButton(label: Int, modifier: Modifier, onClick: () -> Unit) {
    Button(onClick, modifier.height(72.dp)) { Text(stringResource(label), fontSize = 22.sp) }
}

private fun Duration.toClock() = toComponents { minutes, seconds, _ -> "%d:%02d".format(minutes, seconds) }

private const val NO_VALUE = "–"

private val HighContrastColors = darkColorScheme(
    background = Color.Black,
    onBackground = Color.White,
    primary = Color.Yellow,
    onPrimary = Color.Black,
)

@Preview
@Composable
private fun RideScreenPreview() {
    val workout = Workout("Preview", listOf(WorkoutStep(8.minutes, StepTarget.FtpPercent(90.0))))
    RideScreen(
        ride = WorkoutRideState(WorkoutPlayback(workout), LoadState.PowerHold(225)),
        telemetry = TrainerTelemetry(powerWatts = 223, cadenceRpm = 91.0, heartRateBpm = 148),
        actions = RideActions({}, {}, {}, {}),
    )
}
