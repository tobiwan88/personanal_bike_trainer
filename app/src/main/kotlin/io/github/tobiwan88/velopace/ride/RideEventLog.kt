package io.github.tobiwan88.velopace.ride

import io.github.tobiwan88.velopace.domain.RideClock
import io.github.tobiwan88.velopace.domain.RideEvent
import io.github.tobiwan88.velopace.domain.RideEventType
import io.github.tobiwan88.velopace.domain.RideEventType.ERG_OFF
import io.github.tobiwan88.velopace.domain.RideEventType.ERG_ON
import io.github.tobiwan88.velopace.domain.RideEventType.INTENSITY_CHANGED
import io.github.tobiwan88.velopace.domain.RideEventType.PAUSED
import io.github.tobiwan88.velopace.domain.RideEventType.RESUMED
import io.github.tobiwan88.velopace.domain.RideEventType.ROAD_GRADE_UNAVAILABLE
import io.github.tobiwan88.velopace.domain.RideEventType.STEP_SKIPPED
import io.github.tobiwan88.velopace.domain.RideEventType.STEP_STARTED
import io.github.tobiwan88.velopace.domain.RideEventType.STRAP_BACK
import io.github.tobiwan88.velopace.domain.RideEventType.STRAP_LOST
import io.github.tobiwan88.velopace.domain.RideEventType.TARGET_POWER_UNAVAILABLE
import io.github.tobiwan88.velopace.domain.RideEventType.TEST_EFFORT_ENDED
import io.github.tobiwan88.velopace.domain.RideEventType.TRAINER_BACK
import io.github.tobiwan88.velopace.domain.RideEventType.TRAINER_LOST
import io.github.tobiwan88.velopace.domain.RideState
import io.github.tobiwan88.velopace.domain.StepTarget
import io.github.tobiwan88.velopace.domain.TrainerCapabilities
import io.github.tobiwan88.velopace.domain.TrainerLink
import io.github.tobiwan88.velopace.workout.WorkoutRideState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.transform

/** What the log looks at, as it is at one moment of a ride. */
data class RideMoment(
    val state: RideState,
    val link: TrainerLink,
    val capabilities: TrainerCapabilities = TrainerCapabilities(),
    val isStrapConnected: Boolean = false,
    val trainerLossReason: String? = null,
    val strapLossReason: String? = null,
)

/** An event of the current moment, to be filled in. */
private typealias Stamp = (RideEventType) -> RideEvent

/** Tells what happened from one moment of a ride to the next. It only watches and never steers. */
class RideEventLog(private val now: () -> Long = System::currentTimeMillis) {
    private var previous: RideMoment? = null
    private var isTrainerLost = false
    private var isStrapLost = false
    private var isTargetPowerRefused = false
    private var isRoadGradeRefused = false

    fun eventsAt(moment: RideMoment): List<RideEvent> {
        val before = previous
        previous = moment
        val atMs = now()
        fun event(type: RideEventType) = RideEvent(type, atMs, moment.state.clock.ridden)
        return buildList {
            addTrainerLink(::event, before, moment)
            addStrapLink(::event, before, moment)
            addControl(::event, moment.capabilities)
            addPause(::event, before?.state?.clock?.isPaused ?: false, moment.state.clock)
            val workout = moment.state as? WorkoutRideState
            if (workout != null) addWorkout(::event, before?.state as? WorkoutRideState, workout)
        }
    }

    private fun MutableList<RideEvent>.addTrainerLink(event: Stamp, before: RideMoment?, moment: RideMoment) {
        val isReady = moment.link == TrainerLink.READY
        if (before?.link == TrainerLink.READY && !isReady) {
            isTrainerLost = true
            add(event(TRAINER_LOST).copy(reason = moment.trainerLossReason))
        } else if (isTrainerLost && isReady) {
            isTrainerLost = false
            add(event(TRAINER_BACK))
        }
    }

    private fun MutableList<RideEvent>.addStrapLink(event: Stamp, before: RideMoment?, moment: RideMoment) {
        if (before?.isStrapConnected == true && !moment.isStrapConnected) {
            isStrapLost = true
            add(event(STRAP_LOST).copy(reason = moment.strapLossReason))
        } else if (isStrapLost && moment.isStrapConnected) {
            isStrapLost = false
            add(event(STRAP_BACK))
        }
    }

    private fun MutableList<RideEvent>.addControl(event: Stamp, capabilities: TrainerCapabilities) {
        // Every new session assumes full capabilities again, so their return tells nothing.
        if (!capabilities.targetPower && !isTargetPowerRefused) {
            isTargetPowerRefused = true
            add(event(TARGET_POWER_UNAVAILABLE))
        }
        if (!capabilities.roadGrade && !isRoadGradeRefused) {
            isRoadGradeRefused = true
            add(event(ROAD_GRADE_UNAVAILABLE))
        }
    }

    private fun MutableList<RideEvent>.addPause(event: Stamp, wasPaused: Boolean, clock: RideClock) {
        if (wasPaused == clock.isPaused) return
        if (clock.isPaused) {
            val reason = if (clock.linkOutage > RideClock.LINK_OUTAGE_GRACE) "link_lost" else "rider"
            add(event(PAUSED).copy(reason = reason))
        } else {
            add(event(RESUMED))
        }
    }

    private fun MutableList<RideEvent>.addWorkout(event: Stamp, was: WorkoutRideState?, isNow: WorkoutRideState) {
        val playback = isNow.playback
        if (was != null) {
            // The position only runs ahead of the riding time when a step is skipped.
            if (playback.position - was.playback.position > isNow.clock.ridden - was.clock.ridden) {
                add(event(STEP_SKIPPED).copy(step = was.playback.stepIndex + 1))
            }
            if (was.isErgOn != isNow.isErgOn) {
                add(event(if (isNow.isErgOn) ERG_ON else ERG_OFF))
            }
            if (was.playback.intensityPercent != playback.intensityPercent) {
                add(event(INTENSITY_CHANGED).copy(intensityPercent = playback.intensityPercent))
            }
        }
        if (was?.testEffort?.isOver != true && isNow.testEffort?.isOver == true) {
            add(event(TEST_EFFORT_ENDED))
        }
        if (was?.playback?.stepIndex != playback.stepIndex) {
            val target = playback.step.target as? StepTarget.FtpPercent
            add(
                event(STEP_STARTED).copy(
                    step = playback.stepIndex + 1,
                    targetStartPercent = target?.start,
                    targetEndPercent = target?.end,
                    intensityPercent = playback.intensityPercent,
                ),
            )
        }
    }
}

fun ActiveRide.events(): Flow<RideEvent> {
    val log = RideEventLog()
    return combine(
        ride.state,
        trainer.link,
        trainer.capabilities,
        strap?.isConnected ?: flowOf(false),
    ) { state, link, capabilities, isStrapConnected ->
        RideMoment(state, link, capabilities, isStrapConnected, trainer.lossReason, strap?.lossReason)
    }.transform { moment -> log.eventsAt(moment).forEach { emit(it) } }
}
