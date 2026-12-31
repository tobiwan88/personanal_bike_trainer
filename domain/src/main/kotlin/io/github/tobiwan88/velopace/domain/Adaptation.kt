package io.github.tobiwan88.velopace.domain

import java.time.LocalDate
import kotlin.time.Duration

/** What the app may propose. Nothing changes until the rider accepts. */
enum class ProposalKind { EASE_BACK_IN, EASIER, LOWER_FTP, RAISE_FTP, HARDER }

/** Workout targets start at [percent] and recover with the weeks after the first ride from [since] on. */
data class Comeback(val since: LocalDate, val percent: Int)

/** What the rider has answered so far. [answered] is the day of the last yes or no to each kind. */
data class Adaptation(
    /** Workouts start with this share of their targets. */
    val intensityPercent: Int = 100,
    val intensitySince: LocalDate? = null,
    val comeback: Comeback? = null,
    val answered: Map<ProposalKind, LocalDate> = emptyMap(),
) {
    companion object {
        val INTENSITY_CHOICES = listOf(90, 95, 100, 105)
    }
}

enum class RideDifficulty { TOO_EASY, JUST_RIGHT, TOO_HARD }

enum class RideLimiter {
    LEGS,
    BREATH,
    MOTIVATION,
    TIME,
    HEAT,
    EQUIPMENT,
    NONE,
    ;

    val external: Boolean get() = this == TIME || this == EQUIPMENT || this == HEAT || this == MOTIVATION
}

/** A finished ride as far as proposals look at it. */
data class RideRecord(
    val startedAtMs: Long,
    val day: LocalDate,
    val title: String,
    val ridingTime: Duration,
    /** Highest average power over each window, from [RideStats]. */
    val bestWatts: Map<Duration, Int> = emptyMap(),
    val effort: Int? = null,
    /** Set only for an FTP test whose effort was completed. */
    val ftpTest: FtpTest? = null,
    val isImported: Boolean = false,
    /** Null for anything but a workout ridden in this app. */
    val outcome: WorkoutOutcome? = null,
    /** The best efforts up to where the effort of an FTP test ended, which alone speak for the test. */
    val testBestWatts: Map<Duration, Int> = bestWatts,
    val trainingLoad: Int? = null,
    val difficulty: RideDifficulty? = null,
    val limiter: RideLimiter? = null,
)
