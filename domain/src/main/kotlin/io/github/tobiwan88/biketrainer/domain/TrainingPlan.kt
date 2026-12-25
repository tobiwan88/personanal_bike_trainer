package io.github.tobiwan88.biketrainer.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * A plan of [weeks] of seven days each, counted from the day it was started. It keeps the training
 * settings of that day, so that changing them later does not redraw its weeks.
 */
data class TrainingPlan(
    val start: LocalDate,
    val weeks: Int,
    val goal: TrainingGoal,
    val ridesPerWeek: Int,
    val minutesPerRide: Int,
) {
    init {
        require(weeks in WEEKS) { "A plan lasts 4 to 6 weeks" }
    }

    /** Which week [day] falls in, counted from 0. Null before and after the plan. */
    fun weekOf(day: LocalDate): Int? =
        if (day < start || day >= start.plusWeeks(weeks.toLong())) null else (ChronoUnit.DAYS.between(start, day) / 7).toInt()

    fun isBasedOn(settings: RiderSettings): Boolean =
        goal == settings.goal && ridesPerWeek == settings.ridesPerWeek && minutesPerRide == settings.minutesPerRide

    companion object {
        val WEEKS = 4..6

        fun of(settings: RiderSettings, start: LocalDate, weeks: Int) =
            TrainingPlan(start, weeks, settings.goal, settings.ridesPerWeek, settings.minutesPerRide)
    }
}
