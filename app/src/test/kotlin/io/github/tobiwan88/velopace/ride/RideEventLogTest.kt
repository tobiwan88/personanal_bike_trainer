package io.github.tobiwan88.velopace.ride

import io.github.tobiwan88.velopace.domain.FtpTest
import io.github.tobiwan88.velopace.domain.RideClock
import io.github.tobiwan88.velopace.domain.RideEvent
import io.github.tobiwan88.velopace.domain.RideEventType
import io.github.tobiwan88.velopace.domain.StepTarget
import io.github.tobiwan88.velopace.domain.TrainerCapabilities
import io.github.tobiwan88.velopace.domain.TrainerLink
import io.github.tobiwan88.velopace.domain.Workout
import io.github.tobiwan88.velopace.domain.WorkoutStep
import io.github.tobiwan88.velopace.workout.FtpTestEffort
import io.github.tobiwan88.velopace.workout.WorkoutPlayback
import io.github.tobiwan88.velopace.workout.WorkoutRideState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class RideEventLogTest {
    private val log = RideEventLog(now = { 5_000 })
    private val workout = Workout(
        "Two steps",
        listOf(
            WorkoutStep(5.minutes, StepTarget.FtpPercent(60.0, 75.0)),
            WorkoutStep(5.minutes, StepTarget.FreeRide),
        ),
    )

    private var workoutState = WorkoutRideState(WorkoutPlayback(workout), ftpWatts = 250)
    private var moment = RideMoment(workoutState, TrainerLink.CONNECTING)

    private fun next(change: RideMoment.() -> RideMoment): List<RideEvent> {
        moment = moment.change()
        return log.eventsAt(moment)
    }

    private fun play(change: (WorkoutPlayback) -> WorkoutPlayback) = next {
        workoutState = workoutState.copy(playback = change(workoutState.playback))
        copy(state = workoutState)
    }

    private fun types(events: List<RideEvent>) = events.map { it.type }

    @Test
    fun `the end of a test effort is told once`() {
        workoutState = workoutState.copy(testEffort = FtpTestEffort.of(FtpTest.RAMP))
        next { copy(state = workoutState) }
        workoutState = workoutState.copy(testEffort = workoutState.testEffort?.copy(isOver = true))

        assertEquals(listOf(RideEventType.TEST_EFFORT_ENDED), types(next { copy(state = workoutState) }))
        assertEquals(emptyList(), next { this })
    }

    @Test
    fun `a ride starts with its first step and target`() {
        val started = next { this }.single()

        assertEquals(
            RideEvent(
                RideEventType.STEP_STARTED, 5_000, 0.seconds,
                step = 1, targetStartPercent = 60.0, targetEndPercent = 75.0, intensityPercent = 100,
            ),
            started,
        )
        assertEquals(emptyList(), next { this })
    }

    @Test
    fun `the first connection is no comeback, but a lost link and its return are told`() {
        next { this }

        assertEquals(emptyList(), next { copy(link = TrainerLink.READY) })
        val lost = next { copy(link = TrainerLink.LOST, trainerLossReason = "Control was lost") }.single()
        assertEquals(RideEventType.TRAINER_LOST to "Control was lost", lost.type to lost.reason)
        assertEquals(emptyList(), next { copy(link = TrainerLink.CONNECTING) })
        assertEquals(listOf(RideEventType.TRAINER_BACK), types(next { copy(link = TrainerLink.READY) }))
    }

    @Test
    fun `the strap is told apart from the trainer`() {
        next { this }

        assertEquals(emptyList(), next { copy(isStrapConnected = true) })
        assertEquals(listOf(RideEventType.STRAP_LOST), types(next { copy(isStrapConnected = false) }))
        assertEquals(listOf(RideEventType.STRAP_BACK), types(next { copy(isStrapConnected = true) }))
    }

    @Test
    fun `a pause says whether the rider or a lost link caused it`() {
        next { this }

        assertEquals("rider", play { it.pause() }.single().reason)
        assertEquals(listOf(RideEventType.RESUMED), types(play { it.resume() }))
        val outage = RideClock.LINK_OUTAGE_GRACE + 1.seconds
        assertEquals("link_lost", play { it.advance(outage, linkReady = false, isPedaling = false) }.single().reason)
    }

    @Test
    fun `a skipped step is told, one that ran out is not`() {
        next { this }

        assertEquals(emptyList(), play { it.advance(1.seconds, linkReady = true, isPedaling = true) })
        val skipped = play { it.skipStep() }

        assertEquals(listOf(RideEventType.STEP_SKIPPED, RideEventType.STEP_STARTED), types(skipped))
        assertEquals(listOf(1, 2), skipped.map { it.step })
        assertEquals(null, skipped.last().targetStartPercent)
        assertEquals(listOf(RideEventType.STEP_SKIPPED), types(play { it.skipStep() }), "the last step")
    }

    @Test
    fun `a step that ran out leads to the next without a skip`() {
        next { this }

        val events = play { it.advance(5.minutes, linkReady = true, isPedaling = true) }

        assertEquals(listOf(RideEventType.STEP_STARTED), types(events))
    }

    @Test
    fun `ERG and intensity changes are told`() {
        next { this }

        val off = next {
            workoutState = workoutState.copy(isErgOn = false)
            copy(state = workoutState)
        }
        assertEquals(listOf(RideEventType.ERG_OFF), types(off))
        assertEquals(95, play { it.adjustIntensity(-5) }.single().intensityPercent)
    }

    @Test
    fun `control the trainer refuses or gives up is told`() {
        next { this }

        val displayOnly = TrainerCapabilities(targetPower = false, roadGrade = false)
        assertEquals(
            listOf(RideEventType.TARGET_POWER_UNAVAILABLE, RideEventType.ROAD_GRADE_UNAVAILABLE),
            types(next { copy(capabilities = displayOnly) }),
        )
    }

    @Test
    fun `a refused road grade is told once, however often the trainer reconnects`() {
        next { copy(link = TrainerLink.READY) }
        val refused = TrainerCapabilities(roadGrade = false)
        assertEquals(listOf(RideEventType.ROAD_GRADE_UNAVAILABLE), types(next { copy(capabilities = refused) }))

        next { copy(link = TrainerLink.LOST) }
        // The new session assumes it can do everything until it is refused again.
        val back = next { copy(link = TrainerLink.READY, capabilities = TrainerCapabilities()) }

        assertEquals(listOf(RideEventType.TRAINER_BACK), types(back))
        assertEquals(emptyList(), next { copy(capabilities = refused) })
    }

    @Test
    fun `refused target power is told once, however often the trainer reconnects`() {
        next { copy(link = TrainerLink.READY) }
        val refused = TrainerCapabilities(targetPower = false)
        assertEquals(listOf(RideEventType.TARGET_POWER_UNAVAILABLE), types(next { copy(capabilities = refused) }))

        next { copy(link = TrainerLink.LOST) }
        val back = next { copy(link = TrainerLink.READY, capabilities = TrainerCapabilities()) }

        assertEquals(listOf(RideEventType.TRAINER_BACK), types(back))
        assertEquals(emptyList(), next { copy(capabilities = refused) })
    }
}
