package io.github.tobiwan88.velopace.ui.ride

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.tobiwan88.velopace.domain.RideState
import io.github.tobiwan88.velopace.domain.TrainerCapabilities
import io.github.tobiwan88.velopace.domain.TrainerLink
import io.github.tobiwan88.velopace.ui.R
import io.github.tobiwan88.velopace.workout.ComfortNotice
import kotlin.time.Duration

@Composable
internal fun rideNotice(ride: RideState, link: TrainerLink): Instruction.Notice? = when {
    link != TrainerLink.READY && ride.clock.ridden == Duration.ZERO ->
        Instruction.Notice(stringResource(R.string.connecting), stringResource(R.string.connecting_detail))
    link != TrainerLink.READY && ride.clock.isPaused ->
        Instruction.Notice(stringResource(R.string.paused), stringResource(R.string.trainer_lost_paused))
    link != TrainerLink.READY ->
        Instruction.Notice(
            stringResource(R.string.trainer_lost),
            stringResource(R.string.trainer_lost_running, ride.clock.timeUntilOutagePause.inWholeSeconds),
        )
    ride.clock.isPaused -> Instruction.Notice(stringResource(R.string.paused), stringResource(R.string.paused_detail))
    ride.clock.isStandingStill && ride.clock.ridden == Duration.ZERO ->
        Instruction.Notice(stringResource(R.string.start_pedaling), stringResource(R.string.start_pedaling_detail))
    ride.clock.isStandingStill ->
        Instruction.Notice(stringResource(R.string.paused), stringResource(R.string.standstill_detail))
    else -> null
}

/** What the rider cannot expect of this trainer, or null if there is nothing to say. */
@Composable
internal fun trainerNote(capabilities: TrainerCapabilities): String? {
    val missing = when {
        capabilities.isDisplayOnly -> stringResource(R.string.trainer_display_only)
        !capabilities.targetPower -> stringResource(R.string.trainer_without_erg)
        !capabilities.roadGrade -> stringResource(R.string.trainer_without_grade)
        else -> null
    }
    val untested = stringResource(R.string.trainer_untested).takeIf { capabilities.isUntested }
    return listOfNotNull(missing, untested).joinToString("\n").ifEmpty { null }
}

/** A reminder or notice that covers the target for a few seconds. */
@Composable
internal fun comfortNotice(notice: ComfortNotice?): Instruction.Notice? = when (notice) {
    ComfortNotice.DRINK -> Instruction.Notice(stringResource(R.string.drink_now), stringResource(R.string.drink_now_detail))
    ComfortNotice.FAN -> Instruction.Notice(stringResource(R.string.fan_now), stringResource(R.string.fan_now_detail))
    ComfortNotice.HIGH_HEART_RATE ->
        Instruction.Notice(stringResource(R.string.heart_rate_high), stringResource(R.string.heart_rate_high_detail))
    null -> null
}
