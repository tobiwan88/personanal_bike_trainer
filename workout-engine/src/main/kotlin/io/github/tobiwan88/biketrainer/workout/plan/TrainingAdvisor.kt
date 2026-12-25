package io.github.tobiwan88.biketrainer.workout.plan

import io.github.tobiwan88.biketrainer.domain.Condition
import io.github.tobiwan88.biketrainer.domain.PastRide
import io.github.tobiwan88.biketrainer.domain.RiderSettings
import io.github.tobiwan88.biketrainer.domain.TrainingPlan
import io.github.tobiwan88.biketrainer.domain.Workout
import io.github.tobiwan88.biketrainer.workout.plan.WorkoutKind.ENDURANCE
import io.github.tobiwan88.biketrainer.workout.plan.WorkoutKind.RECOVERY
import io.github.tobiwan88.biketrainer.workout.plan.WorkoutKind.SHORT_INTERVALS
import io.github.tobiwan88.biketrainer.workout.plan.WorkoutKind.SWEET_SPOT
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

/** [workout] is null for a rest day, [planWeek] without a running plan. */
data class Advice(val today: Suggestion, val workout: Workout?, val week: List<PlanSlot>, val planWeek: PlanWeek?)

/**
 * Plain rules, first match wins. Keeping most rides easy with one or two hard ones is backed by trials;
 * the exact limits below are rules of thumb.
 */
object TrainingAdvisor {
    fun advise(
        settings: RiderSettings,
        rides: List<PastRide>,
        condition: Condition?,
        today: LocalDate,
        plan: TrainingPlan? = null,
    ): Advice {
        val planWeek = plan?.weekOf(today)?.let { TrainingPlanner.weeks(plan, settings, rides, today)[it] }
        val week = planWeek?.slots ?: calendarWeek(settings, rides, today)
        val minutes = plan?.takeIf { planWeek != null }?.minutesPerRide ?: settings.minutesPerRide
        val suggestion = suggest(settings, rides, condition, today, week)
        val workout = suggestion.kind?.let { kind ->
            val slot = week.firstOrNull { it.kind == kind && !it.isDone } ?: week.firstOrNull { it.kind == kind }
            slot?.workout ?: WorkoutCatalogue.pick(kind, minutes)
        }
        return Advice(suggestion, workout, week, planWeek)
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
    private fun calendarWeek(settings: RiderSettings, rides: List<PastRide>, today: LocalDate): List<PlanSlot> {
        val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val alternating = if (today.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR) % 2 == 0) SHORT_INTERVALS else SWEET_SPOT
        val planned = WeekShape.of(settings, alternating).map { WorkoutCatalogue.entry(it, settings.minutesPerRide) }
        return WeekShape.tick(planned, rides.filter { it.day in monday..today })
    }

    private const val MAX_HARD_PER_WEEK = 2
    private const val BREAK_DAYS = 14
}
