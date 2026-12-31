package io.github.tobiwan88.velopace.training

import io.github.tobiwan88.velopace.storage.plan.CalendarEntity
import io.github.tobiwan88.velopace.workout.plan.EventFocus
import io.github.tobiwan88.velopace.workout.plan.RideEventGoal
import io.github.tobiwan88.velopace.workout.plan.TrainingCalendar
import java.time.DayOfWeek
import java.time.LocalDate

internal fun CalendarEntity.toCalendar(): TrainingCalendar {
    val days = listOf(monday, tuesday, wednesday, thursday, friday, saturday, sunday)
    return TrainingCalendar(
        availability = days.mapIndexedNotNull { i, minutes -> minutes?.let { DayOfWeek.of(i + 1) to it } }.toMap(),
        overrideDate = overrideDay?.let(LocalDate::ofEpochDay),
        overrideMinutes = overrideMinutes,
        event = eventDay?.let {
            RideEventGoal(LocalDate.ofEpochDay(it), EventFocus.valueOf(requireNotNull(focus)), route, distanceKm ?: 0, ascentMeters ?: 0)
        },
    )
}

internal fun TrainingCalendar.toEntity() = CalendarEntity(
    monday = availability[DayOfWeek.MONDAY],
    tuesday = availability[DayOfWeek.TUESDAY],
    wednesday = availability[DayOfWeek.WEDNESDAY],
    thursday = availability[DayOfWeek.THURSDAY],
    friday = availability[DayOfWeek.FRIDAY],
    saturday = availability[DayOfWeek.SATURDAY],
    sunday = availability[DayOfWeek.SUNDAY],
    overrideDay = overrideDate?.toEpochDay(),
    overrideMinutes = overrideMinutes,
    eventDay = event?.date?.toEpochDay(),
    focus = event?.focus?.name,
    route = event?.route,
    distanceKm = event?.distanceKm,
    ascentMeters = event?.ascentMeters,
)
