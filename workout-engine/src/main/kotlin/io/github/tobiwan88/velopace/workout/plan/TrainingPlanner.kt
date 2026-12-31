package io.github.tobiwan88.velopace.workout.plan

import io.github.tobiwan88.velopace.domain.PastRide
import io.github.tobiwan88.velopace.domain.RiderSettings
import io.github.tobiwan88.velopace.domain.TrainingGoal
import io.github.tobiwan88.velopace.domain.TrainingPlan
import io.github.tobiwan88.velopace.domain.Workout
import io.github.tobiwan88.velopace.workout.plan.WorkoutKind.ENDURANCE
import io.github.tobiwan88.velopace.workout.plan.WorkoutKind.LONG_INTERVALS
import io.github.tobiwan88.velopace.workout.plan.WorkoutKind.SHORT_INTERVALS
import io.github.tobiwan88.velopace.workout.plan.WorkoutKind.SWEET_SPOT
import io.github.tobiwan88.velopace.workout.plan.WorkoutKind.TEMPO
import io.github.tobiwan88.velopace.workout.plan.WorkoutKind.THRESHOLD
import io.github.tobiwan88.velopace.workout.plan.WorkoutKind.VO2_MAX
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.time.Duration.Companion.minutes

data class PlanSlot(val kind: WorkoutKind, val workout: Workout, val isDone: Boolean, val date: LocalDate? = null)

/** [index] counts from 0. */
data class PlanWeek(val index: Int, val firstDay: LocalDate, val slots: List<PlanSlot>, val isEasier: Boolean)

/** Ticks off rides made outside, which count in the week but do not move the plan up. */
fun PlanWeek.withOutsideRides(days: List<LocalDate>): PlanWeek {
    val inWeek = days.count { it >= firstDay && it < firstDay.plusWeeks(1) }
    return copy(slots = WeekShape.tickEasy(slots, inWeek))
}

/**
 * Builds the weeks of a plan. Hard rides get longer first and harder after that, and the last week is
 * easier, with shorter rides. Both are rules of thumb.
 *
 * A week moves the plan up only if the rider rode in it, its hard rides only after hard power. A week
 * without rides takes it one step back, and nothing missed is made up.
 */
object TrainingPlanner {
    fun weeks(plan: TrainingPlan, settings: RiderSettings, rides: List<PastRide>, today: LocalDate, calendar: TrainingCalendar = TrainingCalendar()): List<PlanWeek> {
        val current = Math.floorDiv(ChronoUnit.DAYS.between(plan.start, today), 7L)
        val buildWeeks = plan.weeks - 1
        // Sized from what the catalogue can fill, so that the easier week is shorter for long rides too.
        // Medical clearance stays as it is now, everything else as the plan was started.
        val basis = settings.copy(goal = plan.goal, ridesPerWeek = plan.ridesPerWeek, minutesPerRide = plan.minutesPerRide)
        // Keep replacement endurance rides short even when the normal budget permits three hours.
        val easierMinutes = minOf(basis.minutesPerRide * 2 / 3, 60)
        var easySteps = 0
        var hardSteps = 0
        return List(plan.weeks) { index ->
            val ridden = rides.filter { plan.weekOf(it.day) == index && it.day <= today }
            val isEasier = index == buildWeeks
            val takesShort = basis.goal == TrainingGoal.FITNESS && index % 2 == 0 && !isEasier
            val alternating = if (takesShort) SHORT_INTERVALS else SWEET_SPOT
            val shape = WeekShape.of(basis, alternating).let { if (isEasier) easier(it) else it }
            val planned = shape.map { kind ->
                when {
                    isEasier -> entry(kind, easierMinutes, step = 0)
                    else -> entry(kind, basis.minutesPerRide, if (kind.isHard) hardSteps else easySteps)
                }
            }
            // Weeks still to come are shown as if the rider will ride them.
            if (index < current && ridden.isEmpty()) {
                easySteps = (easySteps - 1).coerceAtLeast(0)
                hardSteps = (hardSteps - 1).coerceAtLeast(0)
            } else {
                easySteps++
                if (index >= current || ridden.any { it.hasHardPower }) hardSteps++
            }
            val firstDay = plan.start.plusWeeks(index.toLong())
            val slots = calendar.schedule(firstDay, planned, basis.minutesPerRide, today, ridden, isEasier)
            PlanWeek(index, firstDay, slots, isEasier)
        }
    }

    /** One hard ride stays, everything else is easy. */
    private fun easier(shape: List<WorkoutKind>): List<WorkoutKind> {
        val kept = shape.indexOfFirst { it.isHard }
        return shape.mapIndexed { index, kind -> if (index != kept && (kind.isHard || kind == TEMPO)) ENDURANCE else kind }
    }

    /** One rung per week, staying on the last one. */
    private fun entry(kind: WorkoutKind, minutes: Int, step: Int): CatalogueWorkout {
        val ladder = ladder(kind, minutes)
        return ladder[step.coerceAtMost(ladder.lastIndex)]
    }

    /** More time at the same intensity first, then the longest workout of the next harder kind that fits. */
    private fun ladder(kind: WorkoutKind, minutes: Int): List<CatalogueWorkout> {
        val longest = WorkoutCatalogue.entry(kind, minutes)
        val longer = WorkoutCatalogue.of(kind).filter {
            it.workout.duration <= longest.workout.duration && it.workout.duration >= longest.workout.duration * FIRST_RUNG_SHARE
        }
        val harderKind = when (kind) {
            LONG_INTERVALS -> VO2_MAX
            SWEET_SPOT -> THRESHOLD
            else -> null
        }
        val harder = harderKind?.let { WorkoutCatalogue.entry(it, minutes) }
            ?.takeIf { it.workout.duration <= minutes.minutes }
        return longer.ifEmpty { listOf(longest) } + listOfNotNull(harder)
    }

    /** A plan starts no shorter than this share of the longest workout that fits. */
    private const val FIRST_RUNG_SHARE = 0.68
}
