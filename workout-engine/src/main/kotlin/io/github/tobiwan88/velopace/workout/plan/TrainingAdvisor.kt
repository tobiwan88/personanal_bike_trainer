package io.github.tobiwan88.velopace.workout.plan

import io.github.tobiwan88.velopace.domain.Condition
import io.github.tobiwan88.velopace.domain.HealthData
import io.github.tobiwan88.velopace.domain.PastRide
import io.github.tobiwan88.velopace.domain.RiderSettings
import io.github.tobiwan88.velopace.domain.TrainingPlan
import io.github.tobiwan88.velopace.domain.Workout
import io.github.tobiwan88.velopace.workout.plan.WorkoutKind.ENDURANCE
import io.github.tobiwan88.velopace.workout.plan.WorkoutKind.RECOVERY
import io.github.tobiwan88.velopace.workout.plan.WorkoutKind.SHORT_INTERVALS
import io.github.tobiwan88.velopace.workout.plan.WorkoutKind.SWEET_SPOT
import io.github.tobiwan88.velopace.workout.plan.WorkoutKind.TEMPO
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.IsoFields
import java.time.temporal.TemporalAdjusters

enum class Reason {
    REST_DAY,
    EVENT_DAY,
    FATIGUE,
    ILL,
    ALREADY_RIDDEN,
    MEDICAL_CLEARANCE,
    TIRED,
    AFTER_HARD_DAY,
    HARD_ENOUGH,
    AFTER_BREAK,
    NEXT_IN_WEEK,
    WEEK_DONE,

    /** These come from Health Connect. */
    EXERCISED_TODAY,
    AFTER_LONG_ACTIVITY,
    ACTIVE_ENOUGH,
    SHORT_SLEEP,
    RAISED_HEART_RATE,
}

/** [kind] is null for a rest day. */
data class Suggestion(val kind: WorkoutKind?, val reason: Reason)

/**
 * [workout] is null for a rest day, [planWeek] without a running plan. [isHeldBack] if Health Connect
 * gives a reason against anything hard today, whether or not it changed the suggestion.
 * [hasOutsideRides] if rides known from there alone are ticked off in [week].
 */
data class Advice(
    val today: Suggestion,
    val workout: Workout?,
    val week: List<PlanSlot>,
    val planWeek: PlanWeek?,
    val isHeldBack: Boolean = false,
    val hasOutsideRides: Boolean = false,
)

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
        health: HealthData? = null,
        calendar: TrainingCalendar = TrainingCalendar(),
        highFatigue: Boolean = false,
    ): Advice {
        val ownPlanWeek = plan?.weekOf(today)?.let { TrainingPlanner.weeks(plan, settings, rides, today, calendar)[it] }
        val ownWeek = ownPlanWeek?.slots ?: calendarWeek(settings, rides, today, calendar)
        val outsideRides = health?.let(HealthRules::outsideRideDays).orEmpty()
        val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val planWeek = ownPlanWeek?.withOutsideRides(outsideRides.filter { it <= today })
        val week = planWeek?.slots ?: WeekShape.tickEasy(ownWeek, outsideRides.count { it in monday..today })
        val minutes = plan?.takeIf { planWeek != null }?.minutesPerRide ?: settings.minutesPerRide

        val own = suggest(settings, rides, condition, today, ownWeek)
        // Health Connect never speaks over how the rider feels, and never makes today harder.
        val hinting = health.takeUnless { condition == Condition.ILL || condition == Condition.TIRED }
        val hints = hinting?.let { HealthRules.suggestions(it, rides.filter(PastRide::isHard).map { ride -> ride.day }, today) }
            .orEmpty()
        // First of equals wins: the week with the outside rides ticked off gives the reason that fits it.
        val fromWeek = if (hinting == null) own else suggest(settings, rides, condition, today, week)
        val base = (listOf(fromWeek, own) + hints).minBy { it.demand }
        val suggestion = adjust(base, calendar, today, highFatigue)
        val budget = calendar.limit(today) ?: minutes
        val taper = calendar.event?.daysLeft(today)?.let { it in 0L..7L } == true
        val workout = chooseWorkout(suggestion, week, today, if (taper) minOf(30, budget) else budget)
        val isHeldBack = highFatigue || taper || hints.any { it.reason in HELD_BACK }
        return Advice(suggestion, workout, week, planWeek, isHeldBack, hasOutsideRides = week != ownWeek)
    }

    private fun adjust(base: Suggestion, calendar: TrainingCalendar, today: LocalDate, highFatigue: Boolean): Suggestion = when {
        base.reason == Reason.ILL || base.reason == Reason.ALREADY_RIDDEN -> base
        calendar.event?.date == today -> Suggestion(null, Reason.EVENT_DAY)
        calendar.limit(today) == 0 -> Suggestion(null, Reason.REST_DAY)
        highFatigue && base.demand >= 3 -> Suggestion(RECOVERY, Reason.FATIGUE)
        else -> base
    }

    private fun chooseWorkout(suggestion: Suggestion, week: List<PlanSlot>, today: LocalDate, cap: Int): Workout? = suggestion.kind?.let { kind ->
        val slot = week.firstOrNull { it.date == today && it.kind == kind && !it.isDone }
            ?: week.firstOrNull { it.kind == kind && !it.isDone && it.date == null }
            ?: week.firstOrNull { it.kind == kind && it.date == null }
        slot?.workout ?: WorkoutCatalogue.pick(kind, cap)
    }

    /** How much a suggestion asks of the rider, from nothing on a rest day to a hard ride. */
    internal val Suggestion.demand: Int
        get() = when {
            kind == null -> 0
            kind.isHard -> 4
            kind == TEMPO -> 3
            kind == ENDURANCE -> 2
            else -> 1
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
            week.any { it.date != null } && week.none { it.date == today && !it.isDone } -> Suggestion(null, Reason.REST_DAY)
            settings.needsMedicalClearance -> Suggestion(ENDURANCE, Reason.MEDICAL_CLEARANCE)
            condition == Condition.TIRED -> Suggestion(RECOVERY, Reason.TIRED)
            1L in hardDays -> Suggestion(ENDURANCE, Reason.AFTER_HARD_DAY)
            hardDays.count { it in 0L..6L } >= MAX_HARD_PER_WEEK -> Suggestion(ENDURANCE, Reason.HARD_ENOUGH)
            daysSinceRide != null && daysSinceRide >= BREAK_DAYS -> Suggestion(ENDURANCE, Reason.AFTER_BREAK)
            else -> {
                val open = week.filterNot { it.isDone }
                val next = open.firstOrNull { it.date == today } ?: open.firstOrNull { it.kind.isHard } ?: open.firstOrNull()
                next?.let { Suggestion(it.kind, Reason.NEXT_IN_WEEK) } ?: Suggestion(ENDURANCE, Reason.WEEK_DONE)
            }
        }
    }

    /** The week starts on Monday. What was missed last week is not carried over. */
    private fun calendarWeek(settings: RiderSettings, rides: List<PastRide>, today: LocalDate, calendar: TrainingCalendar): List<PlanSlot> {
        val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val alternating = if (today.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR) % 2 == 0) SHORT_INTERVALS else SWEET_SPOT
        val planned = WeekShape.of(settings, alternating).map { WorkoutCatalogue.entry(it, settings.minutesPerRide) }
        return calendar.schedule(monday, planned, settings.minutesPerRide, today, rides.filter { it.day in monday..today })
    }

    internal const val MAX_HARD_PER_WEEK = 2
    private const val BREAK_DAYS = 14
    private val HELD_BACK = setOf(
        Reason.EXERCISED_TODAY,
        Reason.AFTER_LONG_ACTIVITY,
        Reason.ACTIVE_ENOUGH,
        Reason.SHORT_SLEEP,
        Reason.RAISED_HEART_RATE,
    )
}
