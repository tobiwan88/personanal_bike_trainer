package io.github.tobiwan88.biketrainer.workout.plan

import io.github.tobiwan88.biketrainer.domain.PastRide
import io.github.tobiwan88.biketrainer.domain.RiderSettings
import io.github.tobiwan88.biketrainer.domain.TrainingGoal
import io.github.tobiwan88.biketrainer.domain.TrainingPlan
import io.github.tobiwan88.biketrainer.domain.Workout
import io.github.tobiwan88.biketrainer.workout.plan.WorkoutKind.ENDURANCE
import io.github.tobiwan88.biketrainer.workout.plan.WorkoutKind.LONG_INTERVALS
import io.github.tobiwan88.biketrainer.workout.plan.WorkoutKind.SHORT_INTERVALS
import io.github.tobiwan88.biketrainer.workout.plan.WorkoutKind.SWEET_SPOT
import io.github.tobiwan88.biketrainer.workout.plan.WorkoutKind.TEMPO
import io.github.tobiwan88.biketrainer.workout.plan.WorkoutKind.THRESHOLD
import io.github.tobiwan88.biketrainer.workout.plan.WorkoutKind.VO2_MAX
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.time.Duration.Companion.minutes

data class PlanSlot(val kind: WorkoutKind, val workout: Workout, val isDone: Boolean)

/** [index] counts from 0. */
data class PlanWeek(val index: Int, val firstDay: LocalDate, val slots: List<PlanSlot>, val isEasier: Boolean)

/**
 * Builds the weeks of a plan from the rider's settings. Hard rides get longer first and harder after that,
 * and the last week is easier, with shorter rides. Both are rules of thumb.
 *
 * A week moves the plan up only if the rider rode in it, so nothing is skipped ahead after a break
 * and nothing missed is made up.
 */
object TrainingPlanner {
    fun weeks(plan: TrainingPlan, settings: RiderSettings, rides: List<PastRide>, today: LocalDate): List<PlanWeek> {
        val current = Math.floorDiv(ChronoUnit.DAYS.between(plan.start, today), 7L)
        val buildWeeks = plan.weeks - 1
        // Sized from what the catalogue can fill, so that the easier week is shorter for long rides too.
        val longestRide = WorkoutCatalogue.of(ENDURANCE).last().workout.duration.inWholeMinutes.toInt()
        val easierMinutes = minOf(settings.minutesPerRide, longestRide) * 2 / 3
        var easySteps = 0
        var hardSteps = 0
        return List(plan.weeks) { index ->
            val ridden = rides.filter { plan.weekOf(it.day) == index && it.day <= today }
            val isEasier = index == buildWeeks
            val takesShort = settings.goal == TrainingGoal.FITNESS && index % 2 == 0 && !isEasier
            val alternating = if (takesShort) SHORT_INTERVALS else SWEET_SPOT
            val shape = WeekShape.of(settings, alternating).let { if (isEasier) easier(it) else it }
            val planned = shape.map { kind ->
                when {
                    isEasier -> entry(kind, easierMinutes, step = 0)
                    else -> entry(kind, settings.minutesPerRide, if (kind.isHard) hardSteps else easySteps)
                }
            }
            // Weeks still to come are shown as if the rider will ride them.
            if (index >= current || ridden.isNotEmpty()) easySteps++
            if (index >= current || ridden.any { it.isHard }) hardSteps++
            PlanWeek(index, plan.start.plusWeeks(index.toLong()), WeekShape.tick(planned, ridden), isEasier)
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
