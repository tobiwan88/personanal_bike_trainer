package io.github.tobiwan88.velopace.ui.plan

import android.app.DatePickerDialog
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.tobiwan88.velopace.ui.R
import io.github.tobiwan88.velopace.ui.component.ChoiceRow
import io.github.tobiwan88.velopace.ui.home.Quiet
import io.github.tobiwan88.velopace.workout.plan.EventFocus
import io.github.tobiwan88.velopace.workout.plan.RideEventGoal
import io.github.tobiwan88.velopace.workout.plan.TrainingCalendar
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle

@Composable
private fun timeLabel(minutes: Int?): String = when (minutes) {
    null -> stringResource(R.string.calendar_auto)
    0 -> stringResource(R.string.rest)
    else -> stringResource(R.string.minutes, minutes)
}

@Composable
internal fun TimeChoice(label: String, minutes: Int?, save: (Int?) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Box {
        TextButton({ open = true }) { Text("$label · ${timeLabel(minutes)}") }
        DropdownMenu(open, { open = false }) {
            listOf(null, 0, 20, 30, 45, 60, 75, 90, 120, 150, 180).forEach {
                DropdownMenuItem(text = { Text(timeLabel(it)) }, onClick = {
                    open = false
                    save(it)
                })
            }
        }
    }
}

@Composable
internal fun CalendarEditor(content: TrainingPlanContent, save: (TrainingCalendar) -> Unit) {
    var editing by rememberSaveable { mutableStateOf(false) }
    val calendar = content.calendar
    val goal = calendar.event
    TextButton({ editing = !editing }) { Text(stringResource(R.string.calendar_edit)) }
    goal?.let {
        val date = it.date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
        Text("$date · ${stringResource(it.focus.label)}")
        if (it.route != null) Quiet("${it.route} · ${it.distanceKm} km · ↑ ${it.ascentMeters} m")
        if (it.date >= content.today) {
            val days = it.daysLeft(content.today).toInt()
            Quiet(pluralStringResource(R.plurals.calendar_countdown, days, days))
        }
    }
    if (!editing) return
    Quiet(stringResource(R.string.calendar_hint))
    DayOfWeek.entries.forEach { day ->
        TimeChoice(day.getDisplayName(TextStyle.FULL, LocalConfiguration.current.locales[0]), calendar.availability[day]) { minutes ->
            val days = if (minutes == null) calendar.availability - day else calendar.availability + (day to minutes)
            save(calendar.copy(availability = days))
        }
    }
    val context = LocalContext.current
    TextButton({
        val start = goal?.date?.takeIf { it >= content.today } ?: content.today.plusWeeks(8)
        val picker = DatePickerDialog(context, { _, y, m, d ->
            val date = LocalDate.of(y, m + 1, d)
            save(calendar.copy(event = goal?.copy(date = date) ?: RideEventGoal(date, EventFocus.DISTANCE)))
        }, start.year, start.monthValue - 1, start.dayOfMonth)
        picker.datePicker.minDate = content.today.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        picker.show()
    }) { Text(stringResource(R.string.calendar_date)) }
    if (goal != null) {
        ChoiceRow(EventFocus.entries.map { it to stringResource(it.label) }, goal.focus, {
            save(calendar.copy(event = goal.copy(focus = it)))
        })
        if (content.routes.isNotEmpty()) {
            Quiet(stringResource(R.string.calendar_route))
            content.routes.forEach { route ->
                TextButton({
                    save(calendar.copy(event = RideEventGoal.fromRoute(goal.date, route.outline.name, route.distanceMeters, route.ascentMeters)))
                }) { Text(route.outline.name) }
            }
        }
        TextButton({ save(calendar.copy(event = null)) }) { Text(stringResource(R.string.calendar_clear)) }
    }
}

private val EventFocus.label: Int
    get() = when (this) {
        EventFocus.DISTANCE -> R.string.calendar_distance
        EventFocus.CLIMB -> R.string.calendar_climb
        EventFocus.RACE -> R.string.calendar_race
    }
