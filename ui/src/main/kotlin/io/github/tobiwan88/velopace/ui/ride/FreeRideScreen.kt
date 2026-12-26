package io.github.tobiwan88.velopace.ui.ride

import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.tobiwan88.velopace.domain.TrainerCapabilities
import io.github.tobiwan88.velopace.domain.TrainerLink
import io.github.tobiwan88.velopace.domain.TrainerTelemetry
import io.github.tobiwan88.velopace.ui.R
import io.github.tobiwan88.velopace.ui.component.ChoiceRow
import io.github.tobiwan88.velopace.ui.component.ControlStroke
import io.github.tobiwan88.velopace.ui.component.Figure
import io.github.tobiwan88.velopace.ui.component.TouchHeight
import io.github.tobiwan88.velopace.ui.component.toClock
import io.github.tobiwan88.velopace.ui.component.toDecimals
import io.github.tobiwan88.velopace.ui.theme.TrainingZone
import io.github.tobiwan88.velopace.workout.ComfortNotice
import io.github.tobiwan88.velopace.workout.FreeRideMode
import io.github.tobiwan88.velopace.workout.FreeRideState
import io.github.tobiwan88.velopace.workout.LoadState

@Composable
fun FreeRideScreen(
    ride: FreeRideState,
    link: TrainerLink,
    telemetry: TrainerTelemetry,
    actions: RideActions,
    freeRideActions: FreeRideActions,
    comfort: ComfortNotice? = null,
    capabilities: TrainerCapabilities = TrainerCapabilities(),
) {
    val isGrade = ride.mode == FreeRideMode.GRADE
    val notice = rideNotice(ride, link)
    val isSpinningUp = notice == null && !isGrade && ride.loadState is LoadState.CadenceProtection
    RideLayout(
        instruction = when {
            notice != null -> notice
            isSpinningUp -> Instruction.Notice(stringResource(R.string.spin_up), stringResource(R.string.spin_up_detail))
            else -> comfortNotice(comfort) ?: freeInstruction(ride, capabilities)
        },
        mainFigure = powerFigure(telemetry, ride.targetWatts.takeIf { !isGrade && notice == null }),
        figures = listOf(
            Figure(ride.speedKph.toDecimals(1), stringResource(R.string.speed)),
            cadenceFigure(telemetry).copy(isAlert = isSpinningUp),
            heartRateFigure(telemetry),
        ),
        plan = { PlanLine(stringResource(R.string.free_ride), ride.clock.ridden.toClock()) },
        planWeight = 0.6f,
        note = trainerNote(capabilities),
        pause = actions.pause.takeUnless { ride.clock.isPaused },
    ) { arrangement ->
        // With the controls and not in the plan's flexible space, which would squeeze it on small phones.
        if (capabilities.targetPower && capabilities.roadGrade) {
            val modes = listOf(
                FreeRideMode.GRADE to stringResource(R.string.grade),
                FreeRideMode.POWER to stringResource(R.string.fixed_watts),
            )
            val border = BorderStroke(ControlStroke, MaterialTheme.colorScheme.outline)
            ChoiceRow(modes, ride.mode, freeRideActions.select, TouchHeight, border)
        }
        if (!capabilities.isDisplayOnly) {
            AdjustRow(
                stringResource(if (isGrade) R.string.less_grade else R.string.less_watts),
                stringResource(if (isGrade) R.string.more_grade else R.string.more_watts),
                if (isGrade) {
                    stringResource(R.string.percent, ride.chosenGradePercent)
                } else {
                    stringResource(R.string.watts, ride.targetWatts)
                },
                stringResource(if (isGrade) R.string.grade_set else R.string.target),
                freeRideActions.adjust,
            )
        }
        if (ride.clock.isHalted) {
            HaltedControls(ride.clock, actions)
        } else {
            PauseAndLock(actions.pause, arrangement.lock)
        }
    }
}

@Composable
private fun freeInstruction(ride: FreeRideState, capabilities: TrainerCapabilities): Instruction {
    val distance = Figure((ride.distanceMeters / 1000).toDecimals(1), stringResource(R.string.distance_km))
    // With nothing to set, there is no grade or target to show.
    return if (capabilities.isDisplayOnly) {
        Instruction.Ride(
            TrainingZone.RECOVERY.color,
            distance,
            Figure(ride.clock.ridden.toClock(), stringResource(R.string.time_ridden)),
        )
    } else if (ride.mode == FreeRideMode.GRADE) {
        Instruction.Ride(
            TrainingZone.ofGradePercent(ride.chosenGradePercent.toDouble()).color,
            distance,
            Figure("${ride.chosenGradePercent}", stringResource(R.string.percent_grade)),
        )
    } else {
        Instruction.Ride(
            TrainingZone.ofFtpPercent(ride.targetWatts * 100.0 / ride.ftpWatts).color,
            distance,
            Figure("${ride.targetWatts}", stringResource(R.string.target_watts)),
        )
    }
}
