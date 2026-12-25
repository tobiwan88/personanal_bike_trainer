package io.github.tobiwan88.biketrainer.ui.ride

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import io.github.tobiwan88.biketrainer.domain.StepTarget
import io.github.tobiwan88.biketrainer.domain.TrainerLink
import io.github.tobiwan88.biketrainer.domain.TrainerLoad
import io.github.tobiwan88.biketrainer.domain.TrainerTelemetry
import io.github.tobiwan88.biketrainer.domain.WorkoutStep
import io.github.tobiwan88.biketrainer.ui.R
import io.github.tobiwan88.biketrainer.ui.chart.WorkoutProfile
import io.github.tobiwan88.biketrainer.ui.component.Figure
import io.github.tobiwan88.biketrainer.ui.component.NO_VALUE
import io.github.tobiwan88.biketrainer.ui.component.QuietButton
import io.github.tobiwan88.biketrainer.ui.component.toClock
import io.github.tobiwan88.biketrainer.ui.theme.NumberStyle
import io.github.tobiwan88.biketrainer.ui.theme.TrainingZone
import io.github.tobiwan88.biketrainer.workout.LoadState
import io.github.tobiwan88.biketrainer.workout.WorkoutPlayback
import io.github.tobiwan88.biketrainer.workout.WorkoutRideState
import kotlin.math.roundToInt

@Composable
fun WorkoutRideScreen(
    ride: WorkoutRideState,
    link: TrainerLink,
    telemetry: TrainerTelemetry,
    actions: RideActions,
    workoutActions: WorkoutActions,
) {
    val playback = ride.playback
    RideLayout(
        instruction = workoutInstruction(ride, link),
        power = powerFigure(telemetry),
        figures = listOf(cadenceFigure(telemetry), heartRateFigure(telemetry)),
        plan = { chart ->
            PlanText(playback, ride.ftpWatts)
            WorkoutProfile(playback.workout, chart, playback.position)
        },
    ) {
        IntensityControls(playback.intensityPercent, workoutActions.adjustIntensity)
        if (playback.isPaused) {
            PausedControls(actions)
        } else {
            ControlRow {
                QuietButton(stringResource(R.string.pause), Modifier.weight(1f), actions.pause)
                QuietButton(stringResource(R.string.skip_step), Modifier.weight(1f), workoutActions.skipStep)
            }
        }
    }
}

@Composable
private fun workoutInstruction(ride: WorkoutRideState, link: TrainerLink): Instruction {
    rideNotice(ride, link)?.let { return it }
    if (ride.loadState is LoadState.CadenceProtection) {
        return Instruction.Notice(stringResource(R.string.spin_up), stringResource(R.string.spin_up_detail))
    }
    val step = ride.playback.step
    val target = when (val load = ride.playback.targetLoad(ride.ftpWatts)) {
        is TrainerLoad.TargetPower -> Figure(stringResource(R.string.watts, load.watts), stringResource(R.string.target))
        else -> Figure(stringResource(R.string.free), stringResource(R.string.ride_as_you_like))
    }
    val zone = TrainingZone.of(step.target)
    val timeLeft = Figure(ride.playback.stepRemaining.toClock(), stringResource(R.string.zone_time_left, stringResource(zone.label)))
    return Instruction.Ride(zone.color, timeLeft, target)
}

@Composable
private fun PlanText(playback: WorkoutPlayback, ftpWatts: Int) {
    val next = playback.workout.steps.getOrNull(playback.stepIndex + 1)
    val remaining = (playback.workout.duration - playback.position).toClock()
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        val nextText = next?.let { stringResource(R.string.next_step, it.describe(ftpWatts, playback.intensityPercent)) }
        Text(nextText ?: stringResource(R.string.last_step), style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(R.string.total_left, remaining),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

@Composable
private fun WorkoutStep.describe(ftpWatts: Int, intensityPercent: Int): String {
    val load = when (val target = target) {
        StepTarget.FreeRide -> stringResource(R.string.free)
        is StepTarget.FtpPercent ->
            stringResource(R.string.watts, (ftpWatts * target.start / 100 * intensityPercent / 100).roundToInt())
    }
    return stringResource(R.string.load_for_time, load, duration.toClock())
}

@Composable
private fun IntensityControls(intensityPercent: Int, adjust: (Int) -> Unit) = ControlRow {
    QuietButton(stringResource(R.string.less), Modifier.weight(1f)) { adjust(-5) }
    Text(
        stringResource(R.string.percent, intensityPercent),
        Modifier.weight(1f),
        textAlign = TextAlign.Center,
        style = NumberStyle,
        fontSize = 32.sp,
    )
    QuietButton(stringResource(R.string.more), Modifier.weight(1f)) { adjust(5) }
}

@Composable
internal fun powerFigure(telemetry: TrainerTelemetry) =
    Figure("${telemetry.powerWatts ?: NO_VALUE}", stringResource(R.string.your_power))

@Composable
internal fun cadenceFigure(telemetry: TrainerTelemetry) =
    Figure("${telemetry.cadenceRpm?.roundToInt() ?: NO_VALUE}", stringResource(R.string.cadence))

@Composable
internal fun heartRateFigure(telemetry: TrainerTelemetry) =
    Figure("${telemetry.heartRateBpm ?: NO_VALUE}", stringResource(R.string.bpm))
