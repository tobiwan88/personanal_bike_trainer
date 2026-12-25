package io.github.tobiwan88.biketrainer.domain

import kotlin.time.Duration

/** Targets from [PastRide.HARD_FTP_SHARE] of FTP test what the rider can do. */
val StepTarget.isHard: Boolean
    get() = this is StepTarget.FtpPercent && maxOf(start, end) >= PastRide.HARD_FTP_SHARE * 100

/** How the rider got through the hard parts of a workout. */
data class WorkoutOutcome(
    val startIntensityPercent: Int,
    val hardPlanned: Duration,
    /** With ERG on. Skipped and never reached parts are missing. */
    val hardRidden: Duration = Duration.ZERO,
    val hardErgOff: Duration = Duration.ZERO,
    /** The furthest the intensity was below the one the ride started with, during a hard part. */
    val intensityDropPercent: Int = 0,
) {
    fun record(target: StepTarget, ridden: Duration, isErgOn: Boolean, intensityPercent: Int): WorkoutOutcome {
        if (!target.isHard || !ridden.isPositive()) return this
        return copy(
            hardRidden = if (isErgOn) hardRidden + ridden else hardRidden,
            hardErgOff = if (isErgOn) hardErgOff else hardErgOff + ridden,
            intensityDropPercent = maxOf(intensityDropPercent, startIntensityPercent - intensityPercent),
        )
    }

    companion object {
        fun of(workout: Workout, startIntensityPercent: Int) = WorkoutOutcome(
            startIntensityPercent,
            workout.steps.filter { it.target.isHard }.fold(Duration.ZERO) { sum, step -> sum + step.duration },
        )
    }
}
