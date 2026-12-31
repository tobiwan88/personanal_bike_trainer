package io.github.tobiwan88.velopace.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.tobiwan88.velopace.domain.Condition
import io.github.tobiwan88.velopace.domain.HealthData
import io.github.tobiwan88.velopace.domain.TrainingPlan
import io.github.tobiwan88.velopace.ui.R
import io.github.tobiwan88.velopace.ui.component.ChoiceRow
import io.github.tobiwan88.velopace.ui.component.toClock
import io.github.tobiwan88.velopace.ui.component.workoutTitle
import io.github.tobiwan88.velopace.ui.plan.TimeChoice
import io.github.tobiwan88.velopace.workout.plan.Advice
import io.github.tobiwan88.velopace.workout.plan.PlanSlot
import io.github.tobiwan88.velopace.workout.plan.Proposal
import io.github.tobiwan88.velopace.workout.plan.Reason
import io.github.tobiwan88.velopace.workout.plan.TrainingCalendar
import io.github.tobiwan88.velopace.workout.plan.WorkoutKind
import kotlin.time.Duration

/**
 * [suggested] is null on a rest day, [plan] if the rider has not started one. [intensityPercent] is what
 * workouts start with. [health] is what the suggestion may refer to.
 */
data class Today(
    val condition: Condition?,
    val advice: Advice,
    val suggested: WorkoutEntry?,
    val plan: TrainingPlan? = null,
    val proposal: Proposal? = null,
    val intensityPercent: Int = 100,
    val health: HealthData? = null,
    val timeRidden: Duration = Duration.ZERO,
    val calendar: TrainingCalendar = TrainingCalendar(),
    val date: java.time.LocalDate = java.time.LocalDate.now(),
)

internal fun LazyListScope.today(today: Today, actions: HomeActions) {
    item {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text(stringResource(R.string.today), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TimeChoice(
                stringResource(R.string.calendar_today),
                today.calendar.limit(today.date),
            ) { actions.saveCalendar(today.calendar.copy(overrideDate = today.date, overrideMinutes = it)) }
        }
    }
    item {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val conditions = listOf(
                Condition.GOOD to stringResource(R.string.feeling_good),
                Condition.TIRED to stringResource(R.string.feeling_tired),
                Condition.ILL to stringResource(R.string.feeling_ill),
            )
            ChoiceRow(conditions, today.condition, actions.reportCondition)
            if (today.suggested == null) {
                Text(stringResource(R.string.rest), style = MaterialTheme.typography.headlineSmall)
            }
            Quiet(reasonText(today.advice.today.reason, today.health))
            if (today.intensityPercent != 100) {
                Quiet(stringResource(R.string.workouts_start_at, today.intensityPercent))
            }
        }
    }
    today.suggested?.let { entry -> item { WorkoutRow(entry.workout) { actions.openWorkout(entry) } } }
    today.proposal?.let { proposal ->
        item {
            ProposalCard(
                proposal,
                today.intensityPercent,
                accept = { actions.acceptProposal(proposal) },
                decline = { actions.declineProposal(proposal) },
                importRides = actions.importFile,
            )
        }
    }
}

internal fun LazyListScope.week(today: Today, actions: HomeActions) {
    val planWeek = today.advice.planWeek
    val plan = today.plan
    item {
        if (planWeek == null || plan == null) {
            SectionTitle(stringResource(R.string.this_week))
        } else {
            SectionTitle(stringResource(R.string.plan_week_of, planWeek.index + 1, plan.weeks))
        }
    }
    item {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                val slots = today.advice.week
                Text(stringResource(R.string.week_summary, slots.count { it.isDone }, slots.size, slots.sumOf { it.workout.duration.inWholeSeconds } / 60))
                Quiet(stringResource(R.string.week_ridden, today.timeRidden.toClock()))
                if (planWeek?.isEasier == true) Quiet(stringResource(R.string.easier_week))
                if (today.advice.hasOutsideRides) Quiet(stringResource(R.string.outside_rides))
                today.advice.week.forEach { slot ->
                    if (planWeek == null) {
                        SlotRow(stringResource(slot.kind.label), slot)
                    } else {
                        val entry = WorkoutEntry(null, slot.workout, kind = slot.kind)
                        SlotRow(workoutTitle(slot.workout.name), slot, Modifier.clickable { actions.openWorkout(entry) })
                    }
                }
            }
        }
    }
    item {
        val detail = when {
            plan == null -> R.string.plan_offer
            planWeek == null -> R.string.plan_over
            else -> R.string.plan_open
        }
        EntryRow(stringResource(R.string.training_plan), stringResource(detail), actions.openTrainingPlan, R.drawable.ic_calendar)
    }
}

@Composable
private fun SlotRow(name: String, slot: PlanSlot, modifier: Modifier = Modifier) {
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), Arrangement.SpaceBetween) {
            val color = MaterialTheme.colorScheme.run { if (slot.isDone) onSurfaceVariant else onSurface }
            val prefix = slot.date?.format(java.time.format.DateTimeFormatter.ofPattern("EEE · ")).orEmpty()
            Text(prefix + name, Modifier.weight(1f), color = color, style = MaterialTheme.typography.titleMedium)
            if (slot.isDone) Quiet(stringResource(R.string.done))
        }
        HorizontalDivider()
    }
}

private val WorkoutKind.label: Int
    get() = when (this) {
        WorkoutKind.RECOVERY -> R.string.kind_recovery
        WorkoutKind.ENDURANCE -> R.string.kind_endurance
        WorkoutKind.TEMPO -> R.string.kind_tempo
        WorkoutKind.SWEET_SPOT -> R.string.kind_sweet_spot
        WorkoutKind.THRESHOLD -> R.string.kind_threshold
        WorkoutKind.LONG_INTERVALS -> R.string.kind_long_intervals
        WorkoutKind.VO2_MAX -> R.string.kind_vo2_max
        WorkoutKind.SHORT_INTERVALS -> R.string.kind_short_intervals
    }

@Composable
private fun reasonText(reason: Reason, health: HealthData?): String = when (reason) {
    // Only Health Connect leads to these two, so what they quote is there.
    Reason.SHORT_SLEEP -> requireNotNull(health?.lastNightSleep).toComponents { hours, minutes, _, _ ->
        stringResource(R.string.reason_short_sleep, hours.toInt(), minutes)
    }
    Reason.RAISED_HEART_RATE -> requireNotNull(health?.restingHeartRate).let {
        stringResource(R.string.reason_raised_heart_rate, it.bpm, it.usualBpm)
    }
    else -> stringResource(reason.text)
}

private val Reason.text: Int
    get() = when (this) {
        Reason.FATIGUE -> R.string.calendar_fatigue
        Reason.REST_DAY -> R.string.calendar_rest
        Reason.EVENT_DAY -> R.string.calendar_event_day
        Reason.ILL -> R.string.reason_ill
        Reason.ALREADY_RIDDEN -> R.string.reason_already_ridden
        Reason.MEDICAL_CLEARANCE -> R.string.reason_medical
        Reason.TIRED -> R.string.reason_tired
        Reason.AFTER_HARD_DAY -> R.string.reason_after_hard_day
        Reason.HARD_ENOUGH -> R.string.reason_hard_enough
        Reason.AFTER_BREAK -> R.string.reason_after_break
        Reason.NEXT_IN_WEEK -> R.string.reason_next
        Reason.WEEK_DONE -> R.string.reason_week_done
        Reason.EXERCISED_TODAY -> R.string.reason_exercised_today
        Reason.AFTER_LONG_ACTIVITY -> R.string.reason_after_long_activity
        Reason.ACTIVE_ENOUGH -> R.string.reason_active_enough
        Reason.SHORT_SLEEP -> R.string.reason_short_sleep
        Reason.RAISED_HEART_RATE -> R.string.reason_raised_heart_rate
    }
