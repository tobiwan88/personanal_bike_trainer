package io.github.tobiwan88.velopace.domain

import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

const val LOAD_HISTORY_DAYS = 180L

data class TrainingBalance(val fitness: Int, val fatigue: Int, val measured: Int, val total: Int, val established: Boolean) {
    val form: Int get() = fitness - fatigue

    // A conservative coaching heuristic, never a reason to increase intensity.
    val highFatigue: Boolean get() = established && form <= -15 && fatigue > fitness * 1.3
}

/** Exponentially smoothed daily load, including rest days. Same window on Home and Progress. */
fun trainingBalance(records: List<RideRecord>, today: LocalDate): TrainingBalance {
    val start = today.minusDays(LOAD_HISTORY_DAYS - 1)
    val rides = records.filter { it.day in start..today }
    val measured = rides.filter { it.trainingLoad != null }
    val daily = measured.groupBy { it.day }.mapValues { (_, day) -> day.sumOf { it.trainingLoad ?: 0 } }
    var fitness = 0.0
    var fatigue = 0.0
    for (offset in 0 until LOAD_HISTORY_DAYS) {
        val load = daily[start.plusDays(offset)] ?: 0
        fitness += (load - fitness) / 42
        fatigue += (load - fatigue) / 7
    }
    val established = daily.size >= 6 && daily.keys.any { it <= today.minusDays(41) }
    return TrainingBalance(fitness.roundToInt(), fatigue.roundToInt(), measured.size, rides.size, established)
}

data class PowerComparison(val duration: Duration, val watts: Int, val previous: Int?) {
    val difference: Int? get() = previous?.let { watts - it }
}

data class WeekReport(
    val monday: LocalDate,
    val rides: Int,
    val minutes: Long,
    val load: Int?,
    val completion: Int?,
    val improvement: PowerComparison?,
)

data class TrainingInsights(
    val balance: TrainingBalance,
    val profile: List<PowerComparison>,
    val current: WeekReport,
    val previous: WeekReport,
) {
    /** Compare relative changes so the sprint does not always dominate longer durations. */
    val strongestGain: PowerComparison? = profile.filter { (it.difference ?: 0) > 0 }
        .maxByOrNull { it.watts.toDouble() / requireNotNull(it.previous) }

    val focus: PowerComparison? = profile.filter { (it.difference ?: 0) < 0 }
        .minByOrNull { it.watts.toDouble() / requireNotNull(it.previous) }

    companion object {
        fun of(records: List<RideRecord>, today: LocalDate): TrainingInsights {
            val monday = today.with(DayOfWeek.MONDAY)
            val history = records.filter { it.day <= today }
            return TrainingInsights(
                trainingBalance(history, today),
                comparePower(history, today.minusDays(41), 42),
                weekReport(history, monday),
                weekReport(history, monday.minusWeeks(1)),
            )
        }
    }
}

private fun weekReport(history: List<RideRecord>, monday: LocalDate): WeekReport {
    val week = history.filter { it.day in monday..monday.plusDays(6) }
    val training = week.filter { it.ridingTime >= PastRide.SHORTEST_TRAINING }
    val load = week.mapNotNull { it.trainingLoad }.takeIf { it.isNotEmpty() }?.sum()
    val outcomes = week.mapNotNull { it.outcome }
    val planned = outcomes.sumOf { it.hardPlanned.inWholeMilliseconds }
    val ridden = outcomes.sumOf { it.hardRidden.inWholeMilliseconds }
    val improvement = comparePower(history, monday, 7).filter { (it.difference ?: 0) > 0 }
        .maxByOrNull { it.watts.toDouble() / requireNotNull(it.previous) }
    return WeekReport(
        monday,
        training.size,
        week.sumOf { it.ridingTime.inWholeSeconds } / 60,
        load,
        if (planned > 0) (100.0 * ridden / planned).roundToInt().coerceAtMost(100) else null,
        improvement,
    )
}

private fun comparePower(history: List<RideRecord>, start: LocalDate, days: Long): List<PowerComparison> {
    val current = history.filter { it.day in start..start.plusDays(days - 1) }
    val previous = history.filter { it.day in start.minusDays(days)..start.minusDays(1) }
    return listOf(5.seconds, 30.seconds, 1.minutes, 5.minutes, 20.minutes, 60.minutes).mapNotNull { duration ->
        val best = current.mapNotNull { it.bestWatts[duration] }.maxOrNull() ?: return@mapNotNull null
        PowerComparison(duration, best, previous.mapNotNull { it.bestWatts[duration] }.maxOrNull()?.takeIf { it > 0 })
    }
}
