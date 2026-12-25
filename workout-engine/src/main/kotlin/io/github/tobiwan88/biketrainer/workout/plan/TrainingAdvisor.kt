package io.github.tobiwan88.biketrainer.workout.plan

import io.github.tobiwan88.biketrainer.domain.Condition
import io.github.tobiwan88.biketrainer.domain.PastRide
import io.github.tobiwan88.biketrainer.domain.RiderSettings
import io.github.tobiwan88.biketrainer.domain.TrainingGoal
import io.github.tobiwan88.biketrainer.workout.plan.WorkoutKind.ENDURANCE
import io.github.tobiwan88.biketrainer.workout.plan.WorkoutKind.LONG_INTERVALS
import io.github.tobiwan88.biketrainer.workout.plan.WorkoutKind.RECOVERY
import io.github.tobiwan88.biketrainer.workout.plan.WorkoutKind.SHORT_INTERVALS
import io.github.tobiwan88.biketrainer.workout.plan.WorkoutKind.SWEET_SPOT
import io.github.tobiwan88.biketrainer.workout.plan.WorkoutKind.TEMPO
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.IsoFields
import java.time.temporal.TemporalAdjusters

enum class Reason {
    ILL,
    ALREADY_RIDDEN,
    MEDICAL_CLEARANCE,
    TIRED,
    AFTER_HARD_DAY,
    HARD_ENOUGH,
    AFTER_BREAK,
    NEXT_IN_WEEK,
    WEEK_DONE,
}

/** [kind] is null for a rest day. */
data class Suggestion(val kind: WorkoutKind?, val reason: Reason)

data class PlanSlot(val kind: WorkoutKind, val isDone: Boolean)

data class Advice(val today: Suggestion, val week: List<PlanSlot>)

/**
 * Plain rules, first match wins. Keeping most rides easy with one or two hard ones is backed by trials;
 * the exact limits below are rules of thumb.
 */
object TrainingAdvisor {
    fun advise(settings: RiderSettings, rides: List<PastRide>, condition: Condition?, today: LocalDate): Advice {
        val week = week(settings, rides, today)
        return Advice(suggest(settings, rides, condition, today, week), week)
    }

    private fun suggest(
        settings: RiderSettings,
        rides: List<PastRide>,
        condition: Condition?,
        today: LocalDate,
        week: List<PlanSlot>,
    ): Suggestion {
        val daysSinceRide = rides.maxOfOrNull { it.day }?.let { ChronoUnit.DAYS.between(it, today) }
        val hardDays = rides.filter { it.isHard }.map { ChronoUnit.DAYS.between(it.day, today) }
        return when {
            condition == Condition.ILL -> Suggestion(null, Reason.ILL)
            daysSinceRide == 0L -> Suggestion(null, Reason.ALREADY_RIDDEN)
            settings.needsMedicalClearance -> Suggestion(ENDURANCE, Reason.MEDICAL_CLEARANCE)
            condition == Condition.TIRED -> Suggestion(RECOVERY, Reason.TIRED)
            1L in hardDays -> Suggestion(ENDURANCE, Reason.AFTER_HARD_DAY)
            hardDays.count { it in 0L..6L } >= MAX_HARD_PER_WEEK -> Suggestion(ENDURANCE, Reason.HARD_ENOUGH)
            daysSinceRide != null && daysSinceRide >= BREAK_DAYS -> Suggestion(ENDURANCE, Reason.AFTER_BREAK)
            else -> {
                val open = week.filterNot { it.isDone }
                val next = open.firstOrNull { it.kind.isHard } ?: open.firstOrNull()
                next?.let { Suggestion(it.kind, Reason.NEXT_IN_WEEK) } ?: Suggestion(ENDURANCE, Reason.WEEK_DONE)
            }
        }
    }

    /** The week starts on Monday. What was missed last week is not carried over. */
    private fun week(settings: RiderSettings, rides: List<PastRide>, today: LocalDate): List<PlanSlot> {
        val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val thisWeek = rides.filter { it.day in monday..today }
        var hardRidden = thisWeek.count { it.isHard }
        var easyRidden = thisWeek.size - hardRidden
        return template(settings, today).map { kind ->
            val isDone = if (kind.isHard) hardRidden-- > 0 else easyRidden-- > 0
            PlanSlot(kind, isDone)
        }
    }

    private fun template(settings: RiderSettings, today: LocalDate): List<WorkoutKind> {
        val alternating = if (today.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR) % 2 == 0) SHORT_INTERVALS else SWEET_SPOT
        val rides = when (settings.goal) {
            TrainingGoal.FTP -> when (settings.ridesPerWeek) {
                1 -> listOf(LONG_INTERVALS)
                2 -> listOf(LONG_INTERVALS, alternating)
                else -> listOf(LONG_INTERVALS, ENDURANCE, alternating)
            }
            TrainingGoal.FITNESS -> when (settings.ridesPerWeek) {
                1 -> listOf(ENDURANCE)
                2 -> listOf(alternating, ENDURANCE)
                else -> listOf(alternating, ENDURANCE, TEMPO)
            }
        }
        val extra = List((settings.ridesPerWeek - 3).coerceAtLeast(0)) { if (it % 2 == 0) ENDURANCE else RECOVERY }
        return (rides + extra).map { if (settings.needsMedicalClearance && it.isHard) ENDURANCE else it }
    }

    private const val MAX_HARD_PER_WEEK = 2
    private const val BREAK_DAYS = 14
}
