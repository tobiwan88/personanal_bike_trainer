package io.github.tobiwan88.biketrainer.ui.ride

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.tobiwan88.biketrainer.domain.TrainerLink
import io.github.tobiwan88.biketrainer.domain.TrainerLoad
import io.github.tobiwan88.biketrainer.domain.TrainerTelemetry
import io.github.tobiwan88.biketrainer.ui.R
import io.github.tobiwan88.biketrainer.ui.chart.WorkoutProfile
import io.github.tobiwan88.biketrainer.ui.component.Figure
import io.github.tobiwan88.biketrainer.ui.component.HoldButton
import io.github.tobiwan88.biketrainer.ui.component.NO_VALUE
import io.github.tobiwan88.biketrainer.ui.component.QuietButton
import io.github.tobiwan88.biketrainer.ui.component.describe
import io.github.tobiwan88.biketrainer.ui.component.toClock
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
    val notice = rideNotice(ride, link)
    val isSpinningUp = notice == null && ride.loadState is LoadState.CadenceProtection
    RideLayout(
        instruction = when {
            notice != null -> notice
            isSpinningUp -> Instruction.Notice(stringResource(R.string.spin_up), stringResource(R.string.spin_up_detail))
            else -> stepInstruction(ride)
        },
        mainFigure = powerFigure(telemetry, (ride.load as? TrainerLoad.TargetPower)?.watts.takeIf { notice == null }),
        figures = listOf(
            cadenceFigure(telemetry).copy(isAlert = isSpinningUp),
            heartRateFigure(telemetry),
        ),
        plan = { chart ->
            val remaining = (playback.workout.duration - playback.position).toClock()
            PlanLine(nextStepText(playback, ride.ftpWatts), stringResource(R.string.total_left, remaining))
            WorkoutProfile(playback.workout, chart, playback.position)
        },
    ) {
        IntensityControls(playback.intensityPercent, workoutActions.adjustIntensity)
        if (playback.clock.isHalted) {
            HaltedControls(playback.clock, actions)
        } else {
            ControlRow {
                QuietButton(stringResource(R.string.pause), Modifier.weight(PRIMARY_WEIGHT), actions.pause)
                HoldButton(stringResource(R.string.hold_to_skip), Modifier.weight(1f), workoutActions.skipStep)
            }
        }
    }
}

@Composable
private fun stepInstruction(ride: WorkoutRideState): Instruction {
    val timeLeft = ride.playback.stepRemaining.toClock()
    return when (val target = ride.playback.targetLoad(ride.ftpWatts)) {
        is TrainerLoad.TargetPower -> {
            val zone = TrainingZone.ofFtpPercent(target.watts * 100.0 / ride.ftpWatts)
            val label = stringResource(zone.label)
            val counted = ride.playback.repetition?.let { "$label ${it.number}/${it.total}" } ?: label
            Instruction.Ride(
                zone.color,
                Figure(timeLeft, counted),
                Figure("${target.watts}", stringResource(R.string.target_watts)),
            )
        }
        else -> Instruction.Ride(
            TrainingZone.RECOVERY.color,
            Figure(timeLeft, stringResource(R.string.ride_as_you_like)),
            Figure(stringResource(R.string.free), stringResource(R.string.no_target)),
        )
    }
}

@Composable
private fun nextStepText(playback: WorkoutPlayback, ftpWatts: Int): String {
    val next = playback.workout.steps.getOrNull(playback.stepIndex + 1) ?: return stringResource(R.string.last_step)
    val riderFtpWatts = ftpWatts * playback.intensityPercent / 100
    return stringResource(R.string.next_step, next.target.describe(riderFtpWatts), next.duration.toClock())
}

@Composable
private fun IntensityControls(intensityPercent: Int, adjust: (Int) -> Unit) = ControlRow {
    QuietButton(stringResource(R.string.less), Modifier.weight(1f)) { adjust(-5) }
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(R.string.percent, intensityPercent), style = MaterialTheme.typography.headlineSmall)
        Text(
            stringResource(R.string.intensity),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
    }
    QuietButton(stringResource(R.string.more), Modifier.weight(1f)) { adjust(5) }
}

@Composable
internal fun powerFigure(telemetry: TrainerTelemetry, targetWatts: Int? = null): Figure {
    val watts = telemetry.powerWatts
    val unit = stringResource(R.string.your_power)
    val label = if (watts != null && targetWatts != null) {
        stringResource(R.string.power_off_target, unit, watts - targetWatts)
    } else {
        unit
    }
    return Figure("${watts ?: NO_VALUE}", label)
}

@Composable
internal fun cadenceFigure(telemetry: TrainerTelemetry) =
    Figure("${telemetry.cadenceRpm?.roundToInt() ?: NO_VALUE}", stringResource(R.string.cadence))

@Composable
internal fun heartRateFigure(telemetry: TrainerTelemetry) =
    Figure("${telemetry.heartRateBpm ?: NO_VALUE}", stringResource(R.string.bpm))
