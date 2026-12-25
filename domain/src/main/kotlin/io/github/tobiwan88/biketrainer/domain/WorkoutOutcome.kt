package io.github.tobiwan88.biketrainer.domain

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** Targets from [PastRide.HARD_FTP_SHARE] of FTP test what the rider can do. */
val StepTarget.isHard: Boolean
    get() = this is StepTarget.FtpPercent && maxOf(start, end) >= PastRide.HARD_FTP_SHARE * 100

/** How the rider got through the hard parts of a workout. */
data class WorkoutOutcome(
    val startIntensityPercent: Int,
    val hardPlanned: Duration,
    /** With ERG holding the target. Skipped, released and never reached parts are missing. */
    val hardRidden: Duration = Duration.ZERO,
    val hardErgOff: Duration = Duration.ZERO,
    /**
     * The furthest the intensity was below the one the ride started with, during a hard part.
     * Zero as long as it was lower for less than a minute in all.
     */
    val intensityDropPercent: Int = 0,
    /** Time of the hard parts below the starting intensity. Only known while the ride runs. */
    val hardEased: Duration = Duration.ZERO,
) {
    /** [isReleased] is set while the trainer lets go of the target on its own. */
    fun record(
        target: StepTarget,
        ridden: Duration,
        isErgOn: Boolean,
        isReleased: Boolean,
        intensityPercent: Int,
    ): WorkoutOutcome {
        if (!target.isHard || !ridden.isPositive()) return this
        val drop = startIntensityPercent - intensityPercent
        val eased = if (drop > 0) hardEased + ridden else hardEased
        return copy(
            hardRidden = if (isErgOn && !isReleased) hardRidden + ridden else hardRidden,
            hardErgOff = if (isErgOn) hardErgOff else hardErgOff + ridden,
            intensityDropPercent = if (eased >= LASTING_DROP) maxOf(intensityDropPercent, drop) else intensityDropPercent,
            hardEased = eased,
        )
    }

    companion object {
        private val LASTING_DROP = 60.seconds

        fun of(workout: Workout, startIntensityPercent: Int) = WorkoutOutcome(
            startIntensityPercent,
            workout.steps.filter { it.target.isHard }.fold(Duration.ZERO) { sum, step -> sum + step.duration },
        )
    }
}
