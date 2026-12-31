package io.github.tobiwan88.velopace.ui.plan

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.tobiwan88.velopace.domain.PastRide
import io.github.tobiwan88.velopace.domain.RiderSettings
import io.github.tobiwan88.velopace.domain.TrainingGoal
import io.github.tobiwan88.velopace.domain.TrainingPlan
import io.github.tobiwan88.velopace.ui.R
import io.github.tobiwan88.velopace.ui.chart.WorkoutProfile
import io.github.tobiwan88.velopace.ui.component.ChoiceRow
import io.github.tobiwan88.velopace.ui.component.ConfirmButton
import io.github.tobiwan88.velopace.ui.component.Page
import io.github.tobiwan88.velopace.ui.component.PrimaryButton
import io.github.tobiwan88.velopace.ui.component.workoutTitle
import io.github.tobiwan88.velopace.ui.home.Quiet
import io.github.tobiwan88.velopace.ui.home.WorkoutEntry
import io.github.tobiwan88.velopace.ui.home.WorkoutRow
import io.github.tobiwan88.velopace.workout.plan.PlanSlot
import io.github.tobiwan88.velopace.workout.plan.PlanWeek
import io.github.tobiwan88.velopace.workout.plan.Reason
import io.github.tobiwan88.velopace.workout.plan.TrainingCalendar
import io.github.tobiwan88.velopace.workout.plan.TrainingPlanner
import io.github.tobiwan88.velopace.workout.plan.withOutsideRides
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** [plan] is null if none was started. */
data class TrainingPlanContent(
    val settings: RiderSettings,
    val plan: TrainingPlan?,
    val rides: List<PastRide>,
    val today: LocalDate,
    val ftpTests: List<WorkoutEntry>,
    /** Why today's suggestion is what it is. */
    val todayReason: Reason,
    /** Days of rides known from Health Connect alone. */
    val outsideRideDays: List<LocalDate> = emptyList(),
    /** Health Connect gives a reason against anything hard today. */
    val isHeldBack: Boolean = false,
    val calendar: TrainingCalendar = TrainingCalendar(),
    val routes: List<io.github.tobiwan88.velopace.ui.home.RouteEntry> = emptyList(),
)

/** [start] also restarts a running plan. */
class TrainingPlanActions(
    val start: (weeks: Int) -> Unit,
    val stop: () -> Unit,
    val openWorkout: (WorkoutEntry) -> Unit,
    val back: () -> Unit,
    val saveCalendar: (TrainingCalendar) -> Unit = {},
)

@Composable
fun TrainingPlanScreen(content: TrainingPlanContent, actions: TrainingPlanActions) {
    var chosenWeeks by rememberSaveable { mutableIntStateOf(content.plan?.weeks ?: DEFAULT_WEEKS) }
    val running = content.plan?.takeIf { it.weekOf(content.today) != null }
    val isOver = content.plan != null && running == null
    // Without a running plan, the weeks show what starting today would look like.
    val shown = running ?: TrainingPlan.of(content.settings, content.today, chosenWeeks)
    val outside = content.outsideRideDays.filter { it <= content.today }
    val weeks = TrainingPlanner.weeks(shown, content.settings, content.rides, content.today, content.calendar)
        .map { it.withOutsideRides(outside) }
    val current = running?.weekOf(content.today)
    Page(
        stringResource(R.string.training_plan),
        actions.back,
        topAction = {
            if (content.plan != null) {
                val label = stringResource(if (isOver) R.string.remove_plan else R.string.stop_plan)
                val question = if (isOver) R.string.remove_plan_question else R.string.stop_plan_question
                ConfirmButton(label, stringResource(question), actions.stop)
            }
        },
        bottomAction = {
            if (running == null) {
                PrimaryButton(stringResource(R.string.start_plan), Modifier.fillMaxWidth()) { actions.start(chosenWeeks) }
            } else {
                ConfirmButton(
                    stringResource(R.string.restart_plan),
                    stringResource(R.string.restart_plan_question),
                    { actions.start(running.weeks) },
                    Modifier.fillMaxWidth().heightIn(min = 48.dp),
                )
            }
        },
    ) {
        CalendarEditor(content, actions.saveCalendar)
        Quiet(shown.summary())
        if (!shown.isBasedOn(content.settings)) {
            Text(stringResource(R.string.plan_settings_changed), style = MaterialTheme.typography.titleLarge)
        }
        if (isOver) Text(stringResource(R.string.plan_over), style = MaterialTheme.typography.titleLarge)
        if (running == null) {
            val choices = TrainingPlan.WEEKS.map { it to pluralStringResource(R.plurals.weeks, it, it) }
            ChoiceRow(choices, chosenWeeks, { chosenWeeks = it })
        }
        Quiet(stringResource(R.string.plan_rules))
        val isFirstWeek = current == null || (current == 0 && weeks.first().slots.none { it.isDone })
        // The tests are all-out efforts, so only for a day without a reason to hold back.
        val isFresh = !content.isHeldBack &&
            (content.todayReason == Reason.NEXT_IN_WEEK || content.todayReason == Reason.WEEK_DONE)
        when {
            content.settings.needsMedicalClearance -> Quiet(stringResource(R.string.reason_medical))
            isFresh && (isFirstWeek || current == shown.weeks - 1) -> FtpTests(content.ftpTests, actions.openWorkout)
        }
        weeks.forEach { WeekBlock(it, isCurrent = it.index == current, actions.openWorkout) }
    }
}

@Composable
private fun TrainingPlan.summary(): String {
    val goal = stringResource(if (goal == TrainingGoal.FTP) R.string.goal_ftp else R.string.goal_fitness)
    return stringResource(R.string.plan_based_on, goal, ridesPerWeek, minutesPerRide)
}

@Composable
private fun FtpTests(tests: List<WorkoutEntry>, open: (WorkoutEntry) -> Unit) {
    Column {
        Quiet(stringResource(R.string.plan_ftp_test))
        tests.forEach { entry -> WorkoutRow(entry.workout) { open(entry) } }
    }
}

@Composable
private fun WeekBlock(week: PlanWeek, isCurrent: Boolean, open: (WorkoutEntry) -> Unit) {
    Column {
        val date = week.firstDay.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
        val marks = listOfNotNull(
            stringResource(R.string.this_week_mark).takeIf { isCurrent },
            stringResource(R.string.easier_mark).takeIf { week.isEasier },
        )
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Bottom) {
            Text(stringResource(R.string.week_number, week.index + 1), style = MaterialTheme.typography.titleLarge)
            Quiet((marks + date).joinToString(" · "))
        }
        week.slots.forEach { slot -> PlannedRow(slot) { open(WorkoutEntry(null, slot.workout, kind = slot.kind)) } }
    }
}

@Composable
private fun PlannedRow(slot: PlanSlot, onClick: () -> Unit) {
    Column(Modifier.clickable(onClick = onClick)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(vertical = 8.dp),
            Arrangement.spacedBy(12.dp),
            Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                val color = MaterialTheme.colorScheme.run { if (slot.isDone) onSurfaceVariant else onSurface }
                slot.date?.let { Quiet(it.format(DateTimeFormatter.ofPattern("EEE d MMM"))) }
                Text(workoutTitle(slot.workout.name), color = color, style = MaterialTheme.typography.titleMedium)
                val minutes = stringResource(R.string.minutes, slot.workout.duration.inWholeMinutes)
                Quiet(if (slot.isDone) "$minutes · ${stringResource(R.string.done)}" else minutes)
            }
            WorkoutProfile(slot.workout, Modifier.width(120.dp).height(36.dp))
        }
        HorizontalDivider()
    }
}

private const val DEFAULT_WEEKS = 5
