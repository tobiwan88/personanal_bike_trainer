package io.github.tobiwan88.velopace.workout.plan

import io.github.tobiwan88.velopace.domain.PastRide
import io.github.tobiwan88.velopace.domain.RiderSettings
import io.github.tobiwan88.velopace.domain.TrainingGoal
import io.github.tobiwan88.velopace.workout.plan.WorkoutKind.ENDURANCE
import io.github.tobiwan88.velopace.workout.plan.WorkoutKind.LONG_INTERVALS
import io.github.tobiwan88.velopace.workout.plan.WorkoutKind.RECOVERY
import io.github.tobiwan88.velopace.workout.plan.WorkoutKind.TEMPO

/** What one week is made of, with and without a plan. */
internal object WeekShape {
    /** [alternating] is the hard ride that takes turns with other kinds. */
    fun of(settings: RiderSettings, alternating: WorkoutKind): List<WorkoutKind> {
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
        return (rides + extra).map {
            if (settings.needsMedicalClearance && (it.isHard || it == TEMPO)) ENDURANCE else it
        }
    }

    /** Rides of which only the day is known tick off easy slots, never a hard one. */
    fun tickEasy(slots: List<PlanSlot>, rides: Int): List<PlanSlot> {
        var left = rides
        return slots.map { if (!it.isDone && !it.kind.isHard && left-- > 0) it.copy(isDone = true) else it }
    }

    /**
     * A ride ticks off the slot of the workout it was. Of the other rides, a hard one ticks off a hard
     * slot, any other one an easy slot. A workout that missed its hard work ticks off no hard slot.
     */
    fun tick(planned: List<CatalogueWorkout>, ridden: List<PastRide>): List<PlanSlot> {
        val others = ridden.toMutableList()
        val asPlanned = planned.map { slot ->
            val ride = others.indexOfFirst { it.title == slot.workout.name && !it.missedHardWork }
            if (ride >= 0) others.removeAt(ride)
            ride >= 0
        }
        var hardRidden = others.count { it.isHard && !it.missedHardWork }
        var easyRidden = others.count { !it.isHard }
        return planned.mapIndexed { index, it ->
            val isDone = asPlanned[index] || if (it.kind.isHard) hardRidden-- > 0 else easyRidden-- > 0
            PlanSlot(it.kind, it.workout, isDone)
        }
    }
}
