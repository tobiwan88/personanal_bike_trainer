package io.github.tobiwan88.velopace.workout.plan

import io.github.tobiwan88.velopace.domain.PastRide
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.time.Duration.Companion.minutes

enum class EventFocus { DISTANCE, CLIMB, RACE }

data class RideEventGoal(
    val date: LocalDate,
    val focus: EventFocus,
    val route: String? = null,
    val distanceKm: Int = 0,
    val ascentMeters: Int = 0,
) {
    fun daysLeft(day: LocalDate): Long = ChronoUnit.DAYS.between(day, date)

    /** Mostly climbing above 1,000 m of ascent per 100 km. */
    companion object {
        fun fromRoute(date: LocalDate, name: String, meters: Double, ascent: Double): RideEventGoal {
            val focus = if (ascent >= meters / 100) EventFocus.CLIMB else EventFocus.DISTANCE
            return RideEventGoal(date, focus, name, (meters / 1000).toInt(), ascent.toInt())
        }
    }
}

/** Missing days use the normal plan. Zero explicitly blocks a day. */
data class TrainingCalendar(
    val availability: Map<DayOfWeek, Int> = emptyMap(),
    val overrideDate: LocalDate? = null,
    val overrideMinutes: Int? = null,
    val event: RideEventGoal? = null,
) {
    fun limit(day: LocalDate) = overrideMinutes?.takeIf { overrideDate == day } ?: availability[day.dayOfWeek]

    fun schedule(firstDay: LocalDate, slots: List<CatalogueWorkout>, minutes: Int, today: LocalDate, ridden: List<PastRide>, easier: Boolean = false): List<PlanSlot> {
        val goal = event?.takeIf { it.date >= firstDay }
        val dates = (0L..6L).map(firstDay::plusDays)
        val hasOverride = today == overrideDate && overrideMinutes != null && today in dates
        if (goal == null && availability.isEmpty() && !hasOverride) {
            return WeekShape.tick(slots.map { it.within(minutes) }, ridden)
        }
        // Assign completed rides to their actual dates before redistributing open workouts.
        val pending = slots.toMutableList()
        val completed = ridden.sortedBy { it.day }.mapNotNull { ride ->
            val budget = limit(ride.day)?.takeIf { it > 0 } ?: minutes
            val candidates = pending.map { fit(it, ride.day, budget, goal, afterHard = false) }
            val index = candidates.indexOfFirst { it.workout.name == ride.title && !ride.missedHardWork }
                .takeIf { it >= 0 } ?: candidates.indexOfFirst { it.kind.isHard == ride.isHard && !ride.missedHardWork }
            if (index < 0) return@mapNotNull null
            pending.removeAt(index)
            val chosen = candidates[index]
            PlanSlot(chosen.kind, chosen.workout, isDone = true, date = ride.day)
        }
        val available = dates.filter { day ->
            (today !in dates || day >= today) && limit(day) != 0 && goal?.date != day && ridden.none { it.day == day }
        }
        val days = selectDays(available, pending.size, today)
        var lastHard = ridden.filter { it.isHard }.maxOfOrNull { it.day }
        val scheduled = days.map { day ->
            val budget = limit(day) ?: minutes
            val preferEasy = budget < 30 || lastHard == day.minusDays(1)
            val index = if (preferEasy) pending.indexOfFirst { !it.kind.isHard }.coerceAtLeast(0) else 0
            val slot = pending.removeAt(index)
            val cap = if (easier) minOf(budget, slot.workout.duration.inWholeMinutes.toInt()) else budget
            val choice = fit(slot, day, cap, goal, lastHard == day.minusDays(1))
            if (choice.kind.isHard) lastHard = day
            PlanSlot(choice.kind, choice.workout, isDone = false, date = day)
        }
        return (completed + scheduled).sortedBy { it.date }
    }

    private fun selectDays(available: List<LocalDate>, count: Int, today: LocalDate): List<LocalDate> {
        val selected = available.filter { limit(it) != null }
            .sortedBy { it != today || today != overrideDate }
            .take(count).toMutableList()
        while (selected.size < count) {
            val next = (available - selected.toSet()).maxByOrNull { day ->
                selected.minOfOrNull { kotlin.math.abs(ChronoUnit.DAYS.between(day, it)) } ?: 0L
            } ?: break
            selected.add(next)
        }
        return selected.sorted()
    }

    private fun fit(slot: CatalogueWorkout, day: LocalDate, budget: Int, goal: RideEventGoal?, afterHard: Boolean): CatalogueWorkout {
        val left = goal?.daysLeft(day) ?: -1
        val kind = focusKind(slot.kind, goal?.focus, left, afterHard)
        val cap = when {
            left in 0..7 -> minOf(budget, 30)
            left > 56 -> minOf(budget, 45)
            else -> budget
        }
        if (kind == slot.kind && slot.workout.duration <= cap.minutes) return slot
        return WorkoutCatalogue.entry(kind, cap).within(cap)
    }

    private fun CatalogueWorkout.within(minutes: Int) =
        if (workout.duration <= minutes.minutes) this else WorkoutCatalogue.entry(WorkoutKind.ENDURANCE, minutes)

    private fun focusKind(kind: WorkoutKind, focus: EventFocus?, left: Long, afterHard: Boolean): WorkoutKind = when {
        left in 0..2 -> WorkoutKind.RECOVERY
        left in 3..7 || afterHard && kind.isHard -> WorkoutKind.ENDURANCE
        left < 0 || !kind.isHard -> kind
        left > 56 -> WorkoutKind.TEMPO
        focus == EventFocus.CLIMB -> if (left > 21) WorkoutKind.SWEET_SPOT else WorkoutKind.THRESHOLD
        focus == EventFocus.RACE -> if (left > 21) WorkoutKind.LONG_INTERVALS else WorkoutKind.SHORT_INTERVALS
        else -> WorkoutKind.SWEET_SPOT
    }
}
