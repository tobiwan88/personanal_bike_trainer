package io.github.tobiwan88.biketrainer.ui.ride

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.tobiwan88.biketrainer.domain.RideState
import io.github.tobiwan88.biketrainer.domain.TrainerLink
import io.github.tobiwan88.biketrainer.ui.R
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
