package io.github.tobiwan88.velopace.workout

import io.github.tobiwan88.velopace.domain.StepTarget
import io.github.tobiwan88.velopace.domain.TrainerLoad
import io.github.tobiwan88.velopace.domain.TrainerTelemetry
import io.github.tobiwan88.velopace.domain.Workout
import io.github.tobiwan88.velopace.domain.WorkoutStep
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds

class CadenceCoachTest {
    private val plan = CadencePlan(80, 95, drill = true)
    private val ride = WorkoutPlayback(
        Workout("Drill", listOf(60.0, 100.0).map { WorkoutStep(60.seconds, StepTarget.FtpPercent(it)) }),
    ).advance(1.seconds, true, true)
    private val hold = LoadState.PowerHold(200)

    @Test
    fun `cue requires sustained deviation and resets for sensor loss and step changes`() {
        fun CadenceCoach.update(rpm: Double?, playback: WorkoutPlayback = ride) =
            observe(playback, hold, TrainerTelemetry(160, rpm), 1.seconds)
        val initial = (1..5).fold(CadenceCoach(plan)) { coach, _ -> coach.update(68.0) }
        assertNull(initial.cue)
        assertEquals(CadenceCue.FASTER, initial.update(68.0).cue)
        assertNull(initial.update(null).update(68.0).cue)
        assertNull(initial.update(Double.NaN).target)
        assertNull(initial.update(70.0, ride.pause()).target)
        assertEquals(90, plan.target(ride.copy(position = 30.seconds)))
        assertEquals(95, plan.target(ride.skipStep()))
        assertNull(initial.update(68.0, ride.skipStep()).cue)
    }

    @Test
    fun `cadence protection eases before stall and ramps back only after recovery`() {
        val controller = LoadController()
        fun step(state: LoadState, watts: Int, rpm: Double?) =
            controller.next(state, TrainerLoad.TargetPower(200), true, TrainerTelemetry(watts, rpm), 1.seconds)
        assertEquals(hold, step(hold, 200, 50.0))
        val first = step(hold, 150, 50.0)
        assertEquals(hold, step(first, 200, 80.0))
        val relief = step(first, 150, 50.0)
        assertEquals(TrainerLoad.TargetPower(150), relief.load)
        val free = step(relief, 100, 40.0)
        assertEquals(TrainerLoad.Free, free.load)
        assertIs<LoadState.PowerRamp>(step(step(free, 100, 70.0), 100, 70.0))
        val lost = (1..4).fold(free) { state, _ -> step(state, 80, null) }
        assertEquals(TrainerLoad.Free, lost.load)
        assertIs<LoadState.PowerRamp>(step(lost, 80, null))
    }
}
