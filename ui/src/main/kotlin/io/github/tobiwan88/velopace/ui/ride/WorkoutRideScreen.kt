package io.github.tobiwan88.velopace.ui.ride

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.tobiwan88.velopace.domain.PowerSource
import io.github.tobiwan88.velopace.domain.TrainerCapabilities
import io.github.tobiwan88.velopace.domain.TrainerLink
import io.github.tobiwan88.velopace.domain.TrainerLoad
import io.github.tobiwan88.velopace.domain.TrainerTelemetry
import io.github.tobiwan88.velopace.ui.R
import io.github.tobiwan88.velopace.ui.chart.WorkoutProfile
import io.github.tobiwan88.velopace.ui.component.ButtonShape
import io.github.tobiwan88.velopace.ui.component.ControlButton
import io.github.tobiwan88.velopace.ui.component.ControlStroke
import io.github.tobiwan88.velopace.ui.component.Figure
import io.github.tobiwan88.velopace.ui.component.HoldButton
import io.github.tobiwan88.velopace.ui.component.LineIcon
import io.github.tobiwan88.velopace.ui.component.NO_VALUE
import io.github.tobiwan88.velopace.ui.component.TouchHeight
import io.github.tobiwan88.velopace.ui.component.WrappingRow
import io.github.tobiwan88.velopace.ui.component.describe
import io.github.tobiwan88.velopace.ui.component.toClock
import io.github.tobiwan88.velopace.ui.theme.TrainingZone
import io.github.tobiwan88.velopace.workout.CadenceCoach
import io.github.tobiwan88.velopace.workout.CadenceCue
import io.github.tobiwan88.velopace.workout.ComfortNotice
import io.github.tobiwan88.velopace.workout.EaseReason
import io.github.tobiwan88.velopace.workout.LiveCoach
import io.github.tobiwan88.velopace.workout.LoadState
import io.github.tobiwan88.velopace.workout.WorkoutPlayback
import io.github.tobiwan88.velopace.workout.WorkoutRideState
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@Composable
fun WorkoutRideScreen(
    ride: WorkoutRideState,
    link: TrainerLink,
    telemetry: TrainerTelemetry,
    actions: RideActions,
    workoutActions: WorkoutActions,
    comfort: ComfortNotice? = null,
    capabilities: TrainerCapabilities = TrainerCapabilities(),
) {
    val playback = ride.playback
    val notice = rideNotice(ride, link)
    val isSpinningUp = notice == null && ride.loadState is LoadState.CadenceProtection
    val isHeld = ride.isErgOn && capabilities.targetPower
    val target = if (isHeld) ride.load else playback.targetLoad(ride.ftpWatts)
    RideLayout(
        instruction = when {
            notice != null -> notice
            isSpinningUp -> Instruction.Notice(stringResource(R.string.spin_up), stringResource(R.string.spin_up_detail))
            else -> comfortNotice(comfort) ?: stepInstruction(ride, capabilities)
        },
        mainFigure = powerFigure(telemetry, (target as? TrainerLoad.TargetPower)?.watts.takeIf { notice == null }),
        figures = listOf(
            cadenceFigure(telemetry, ride.cadenceCoach.takeIf { notice == null }, isSpinningUp),
            heartRateFigure(telemetry),
        ),
        plan = { chart, covered ->
            val reason = ride.coach.reason
            if (reason != null && notice == null && !isSpinningUp && comfort == null) {
                CoachOffer(reason, playback.intensityPercent, workoutActions.answerCoach, covered)
            } else {
                val remaining = (playback.workout.duration - playback.position).toClock()
                PlanLine(nextStepText(ride), stringResource(R.string.total_left, remaining))
                WorkoutProfile(playback.workout, chart, playback.position)
            }
        },
        note = trainerNote(capabilities),
        pause = actions.pause.takeUnless { playback.clock.isPaused },
    ) { arrangement ->
        val erg: @Composable RowScope.() -> Unit = {
            if (capabilities.targetPower) ErgSwitch(ride.isErgOn, workoutActions.setErg)
        }
        val lock: @Composable RowScope.() -> Unit = { LockButton(arrangement.lock) }
        AdjustRow(
            stringResource(R.string.less),
            stringResource(R.string.more),
            stringResource(R.string.percent, playback.intensityPercent),
            stringResource(R.string.intensity),
            adjust = { workoutActions.adjustIntensity(it * 5) },
        ) { if (arrangement.isLandscape) lock() }
        // Upright these two get a row of their own; landscape has no height for it.
        if (!arrangement.isLandscape) {
            ControlRow {
                erg()
                lock()
            }
        }
        HaltableControls(playback.clock, actions, extra = { if (arrangement.isLandscape) erg() }) {
            ControlRow {
                PauseButton(actions.pause)
                if (arrangement.isLandscape) erg()
                SkipButton(workoutActions.skipStep)
            }
        }
    }
}

@Composable
private fun CoachOffer(reason: EaseReason, percent: Int, answer: (Boolean) -> Unit, modifier: Modifier) {
    val armed = isPastDoubleTap()
    Column(modifier) {
        Text(
            stringResource(if (reason == EaseReason.POWER) R.string.coach_power else R.string.coach_cadence),
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.titleMedium,
            autoSize = TextAutoSize.StepBased(11.sp, 16.sp),
            maxLines = 1,
        )
        ControlRow {
            ControlButton(stringResource(R.string.coach_reduce, percent - LiveCoach.REDUCTION), Modifier.weight(1f)) {
                if (armed) answer(true)
            }
            ControlButton(stringResource(R.string.coach_keep, percent), Modifier.weight(1f)) {
                if (armed) answer(false)
            }
        }
    }
}

/** Says how ERG stands, and the switch beside it says that a tap changes that. */
@Composable
private fun RowScope.ErgSwitch(isOn: Boolean, setErg: (Boolean) -> Unit) {
    // Only switching back on is guarded: getting relief must never need a second try.
    val isArmed = key(isOn) { isPastDoubleTap() }
    val colors = MaterialTheme.colorScheme
    WrappingRow(
        Modifier
            .weight(1f)
            .heightIn(min = TouchHeight)
            .clip(ButtonShape)
            .border(ControlStroke, colors.outline, ButtonShape)
            .toggleable(isOn, role = Role.Switch) { if (!it || isArmed) setErg(it) }
            .padding(4.dp),
    ) {
        Text(stringResource(if (isOn) R.string.erg_on else R.string.erg_off), style = MaterialTheme.typography.titleLarge)
        val track = SwitchDefaults.colors(uncheckedTrackColor = colors.background)
        Switch(checked = isOn, onCheckedChange = null, colors = track)
    }
}

@Composable
private fun RowScope.SkipButton(skip: () -> Unit) {
    val description = stringResource(R.string.hold_to_skip)
    HoldButton(Modifier.weight(1f).semantics { contentDescription = description }, skip) {
        WrappingRow(Modifier.clearAndSetSemantics {}) {
            LineIcon(R.drawable.ic_skip)
            Text(stringResource(R.string.hold), style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
private fun stepInstruction(ride: WorkoutRideState, capabilities: TrainerCapabilities): Instruction {
    val playback = ride.playback
    // Rounded up, so that the last beeps sound at 3, 2 and 1.
    val remaining = (playback.stepRemaining + 999.milliseconds).inWholeSeconds.seconds
    val timeLeft = remaining.toClock()
    val isEnding = remaining <= COUNTDOWN_NOTICE
    val isLastSeconds = remaining <= COUNTDOWN_ALERT
    val upNext = playback.workout.steps.getOrNull(playback.stepIndex + 1)
        ?.let { stringResource(R.string.up_next, it.target.describe(ride.riderFtpWatts())) }
        ?: stringResource(R.string.finishing)
    return when (val target = ride.playback.targetLoad(ride.ftpWatts)) {
        is TrainerLoad.TargetPower -> {
            val zone = TrainingZone.of(playback.step.target)
            val label = stringResource(zone.label)
            val counted = playback.repetition?.let { "$label ${it.number}/${it.total}" } ?: label
            Instruction.Ride(
                zone.color,
                Figure(timeLeft, if (isEnding) upNext else counted, isLastSeconds),
                // Without ERG on this trainer there is nothing that was switched off.
                Figure(
                    "${target.watts}",
                    stringResource(
                        if (ride.isErgOn || !capabilities.targetPower) R.string.target_watts else R.string.target_erg_off,
                    ),
                ),
            )
        }
        else -> Instruction.Ride(
            TrainingZone.RECOVERY.color,
            Figure(timeLeft, if (isEnding) upNext else stringResource(R.string.free_ride), isLastSeconds),
            Figure(stringResource(R.string.free), stringResource(R.string.no_target)),
        )
    }
}

@Composable
private fun nextStepText(ride: WorkoutRideState): String {
    val playback = ride.playback
    val next = playback.workout.steps.getOrNull(playback.stepIndex + 1) ?: return stringResource(R.string.last_step)
    return stringResource(R.string.next_step, next.target.describe(ride.riderFtpWatts()), next.duration.toClock())
}

private fun WorkoutRideState.riderFtpWatts() = ftpWatts * playback.intensityPercent / 100

private val COUNTDOWN_NOTICE = 10.seconds
private val COUNTDOWN_ALERT = 3.seconds

@Composable
internal fun powerFigure(telemetry: TrainerTelemetry, targetWatts: Int? = null): Figure {
    val watts = telemetry.powerWatts
    val unit = stringResource(
        when (telemetry.powerSource) {
            PowerSource.TRAINER -> R.string.your_power
            PowerSource.METER -> R.string.match_meter_watts
            PowerSource.FALLBACK -> R.string.match_trainer_watts
        },
    )
    val label = if (watts != null && targetWatts != null) {
        stringResource(R.string.power_off_target, unit, watts - targetWatts)
    } else {
        unit
    }
    return Figure("${watts ?: NO_VALUE}", label)
}

@Composable
internal fun cadenceFigure(telemetry: TrainerTelemetry, coach: CadenceCoach? = null, spinningUp: Boolean = false): Figure {
    val rpm = telemetry.cadenceRpm?.takeIf { it in 0.0..250.0 }
    val target = coach?.target?.takeIf { rpm != null && rpm > 0 && !spinningUp }
    val cue = coach?.cue?.takeIf { target != null }
    val label = when {
        target == null -> stringResource(R.string.cadence)
        cue == CadenceCue.FASTER -> stringResource(R.string.cadence_faster, target)
        cue == CadenceCue.SLOWER -> stringResource(R.string.cadence_slower, target)
        else -> stringResource(R.string.cadence_range, target - 5, target + 5)
    }
    return Figure("${rpm?.roundToInt() ?: NO_VALUE}", label, isAlert = spinningUp || cue != null)
}

@Composable
internal fun heartRateFigure(telemetry: TrainerTelemetry) =
    Figure("${telemetry.heartRateBpm ?: NO_VALUE}", stringResource(R.string.bpm))
