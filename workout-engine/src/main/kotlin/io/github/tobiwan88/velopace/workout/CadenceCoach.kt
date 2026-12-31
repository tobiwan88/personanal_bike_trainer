package io.github.tobiwan88.velopace.workout

import io.github.tobiwan88.velopace.domain.TrainerTelemetry
import io.github.tobiwan88.velopace.domain.isHard
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

internal val TrainerTelemetry.validCadence: Double?
    get() = cadenceRpm?.takeIf { it in 0.0..250.0 }

data class CadencePlan(val easyRpm: Int, val hardRpm: Int, val drill: Boolean = false) {
    init {
        require(easyRpm in RANGE && hardRpm in RANGE)
    }

    /** Spin a little faster for the second half of each easy minute, keeping the watts unchanged. */
    fun target(playback: WorkoutPlayback): Int {
        val step = playback.step
        val seconds = (step.duration - playback.stepRemaining).inWholeSeconds
        return when {
            step.target.isHard -> hardRpm
            drill && seconds % 60 >= 30 -> easyRpm + 10
            else -> easyRpm
        }
    }

    companion object {
        val RANGE = 65..110
    }
}

enum class CadenceCue { FASTER, SLOWER }

data class CadenceCoach(
    val plan: CadencePlan,
    val target: Int? = null,
    private val direction: CadenceCue? = null,
    private val outside: Duration = Duration.ZERO,
) {
    val cue: CadenceCue? get() = direction.takeIf { outside >= 6.seconds }

    internal fun observe(next: WorkoutPlayback, load: LoadState, telemetry: TrainerTelemetry, elapsed: Duration): CadenceCoach {
        val rpm = telemetry.validCadence
        if (next.clock.isHalted || next.isFinished || elapsed > 2.seconds || load == LoadState.LinkLost ||
            load is LoadState.CadenceProtection
        ) {
            return CadenceCoach(plan)
        }
        if (rpm == null || rpm <= 0.0) return CadenceCoach(plan)
        val goal = plan.target(next)
        val adjustment = when {
            rpm < goal - 5 -> CadenceCue.FASTER
            rpm > goal + 5 -> CadenceCue.SLOWER
            else -> null
        }
        val prior = if (goal == target && direction == adjustment) outside else Duration.ZERO
        return CadenceCoach(plan, goal, adjustment, if (adjustment == null) Duration.ZERO else prior + elapsed)
    }
}
