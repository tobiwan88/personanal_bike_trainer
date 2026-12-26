package io.github.tobiwan88.velopace.workout

import io.github.tobiwan88.velopace.domain.StepTarget
import io.github.tobiwan88.velopace.domain.WorkoutStep
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit

/**
 * Whether a rider without ERG meets the target. Power paced by hand swings, so its average over the last
 * seconds of the step counts, and the rider first gets time to reach a higher target.
 */
internal class PacedTarget(private val ftpWatts: Int) {
    private class Reading(val watts: Int, val duration: Duration)

    private val readings = ArrayDeque<Reading>()
    private var stepIndex = 0
    private var sinceStepUp = SETTLE_TIME

    /** To be asked once per tick. Null without a target or a power reading. */
    fun isMet(playback: WorkoutPlayback, powerWatts: Int?, elapsed: Duration): Boolean? {
        if (playback.stepIndex != stepIndex) {
            val previous = playback.workout.steps[stepIndex]
            stepIndex = playback.stepIndex
            if (playback.step.startPercent > previous.endPercent) {
                sinceStepUp = Duration.ZERO
                readings.clear()
            }
        }
        if (playback.clock.isHalted) readings.clear()
        val target = playback.targetWatts(ftpWatts) ?: return null
        val watts = powerWatts ?: return null
        if (sinceStepUp < SETTLE_TIME) {
            if (!playback.clock.isHalted) sinceStepUp += elapsed
            return true
        }
        readings.addLast(Reading(watts, elapsed))
        while (duration() - readings.first().duration >= AVERAGED_TIME) readings.removeFirst()
        val wattSeconds = readings.sumOf { it.watts * it.duration.toDouble(DurationUnit.SECONDS) }
        return wattSeconds / duration().toDouble(DurationUnit.SECONDS) >= target * MET_TARGET_SHARE
    }

    private fun duration() = readings.fold(Duration.ZERO) { sum, reading -> sum + reading.duration }

    private val WorkoutStep.startPercent get() = (target as? StepTarget.FtpPercent)?.start ?: 0.0

    private val WorkoutStep.endPercent get() = (target as? StepTarget.FtpPercent)?.end ?: 0.0

    private companion object {
        val SETTLE_TIME = 5.seconds
        val AVERAGED_TIME = 10.seconds

        /** Leaves room for pacing a little low. */
        const val MET_TARGET_SHARE = 0.85
    }
}
