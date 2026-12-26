package io.github.tobiwan88.velopace.domain

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** Targets from [PastRide.HARD_FTP_SHARE] of FTP test what the rider can do. */
val StepTarget.isHard: Boolean
    get() = this is StepTarget.FtpPercent && maxOf(start, end) >= PastRide.HARD_FTP_SHARE * 100

/** How the rider got through the hard parts of a workout. */
data class WorkoutOutcome(
    val startIntensityPercent: Int,
    val hardPlanned: Duration,
    /**
     * With the target held by ERG, or met by the rider on a trainer that cannot hold it. Skipped, released
     * and never reached parts are missing.
     */
    val hardRidden: Duration = Duration.ZERO,
    /** With ERG switched off by the rider. */
    val hardErgOff: Duration = Duration.ZERO,
    /**
     * The furthest the intensity was below the one the ride started with, during a hard part.
     * Zero as long as it was lower for less than a minute in all.
     */
    val intensityDropPercent: Int = 0,
    /** Time of the hard parts below the starting intensity. Only known while the ride runs. */
    val hardEased: Duration = Duration.ZERO,
    /** Without ERG control and without power, so nothing tells how it went. Only known while the ride runs. */
    val hardUnmeasured: Duration = Duration.ZERO,
) {
    /** Says enough about the rider to be kept. */
    val isMeasured: Boolean get() = hardUnmeasured < UNMEASURED_TOLERATED

    /** [isRidden] is whether the target was held or met, null if nothing tells. */
    fun record(
        target: StepTarget,
        ridden: Duration,
        isErgOff: Boolean,
        isRidden: Boolean?,
        intensityPercent: Int,
    ): WorkoutOutcome {
        if (!target.isHard || !ridden.isPositive()) return this
        val drop = startIntensityPercent - intensityPercent
        val eased = if (drop > 0) hardEased + ridden else hardEased
        return copy(
            hardRidden = if (!isErgOff && isRidden == true) hardRidden + ridden else hardRidden,
            hardErgOff = if (isErgOff) hardErgOff + ridden else hardErgOff,
            hardUnmeasured = if (!isErgOff && isRidden == null) hardUnmeasured + ridden else hardUnmeasured,
            intensityDropPercent = if (eased >= LASTING_DROP) maxOf(intensityDropPercent, drop) else intensityDropPercent,
            hardEased = eased,
        )
    }

    companion object {
        private val LASTING_DROP = 60.seconds
        private val UNMEASURED_TOLERATED = 60.seconds
        private const val DONE_SHARE = 0.75

        /** Enough of the planned hard work was ridden, by whoever held the target, to count the workout as done. */
        fun isHardWorkDone(planned: Duration, ridden: Duration, ergOff: Duration): Boolean =
            ridden + ergOff >= planned * DONE_SHARE

        fun of(workout: Workout, startIntensityPercent: Int) = WorkoutOutcome(
            startIntensityPercent,
            workout.steps.filter { it.target.isHard }.fold(Duration.ZERO) { sum, step -> sum + step.duration },
        )
    }
}
