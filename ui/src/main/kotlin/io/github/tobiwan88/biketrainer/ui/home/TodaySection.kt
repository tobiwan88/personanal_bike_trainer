package io.github.tobiwan88.biketrainer.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.tobiwan88.biketrainer.domain.Condition
import io.github.tobiwan88.biketrainer.domain.TrainingPlan
import io.github.tobiwan88.biketrainer.ui.R
import io.github.tobiwan88.biketrainer.ui.component.ChoiceRow
import io.github.tobiwan88.biketrainer.workout.plan.Advice
import io.github.tobiwan88.biketrainer.workout.plan.PlanSlot
import io.github.tobiwan88.biketrainer.workout.plan.Proposal
import io.github.tobiwan88.biketrainer.workout.plan.Reason
import io.github.tobiwan88.biketrainer.workout.plan.WorkoutKind

/**
 * [suggested] is null on a rest day, [plan] if the rider has not started one. [intensityPercent] is what
 * workouts start with.
 */
data class Today(
    val condition: Condition?,
    val advice: Advice,
    val suggested: WorkoutEntry?,
    val plan: TrainingPlan? = null,
    val proposal: Proposal? = null,
    val intensityPercent: Int = 100,
)

internal fun LazyListScope.today(today: Today, actions: HomeActions) {
    section(R.string.today)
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
            Quiet(stringResource(today.advice.today.reason.text))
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
            )
        }
    }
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
        Column {
            if (planWeek?.isEasier == true) Quiet(stringResource(R.string.easier_week))
            today.advice.week.forEach { slot ->
                if (planWeek == null) {
                    SlotRow(stringResource(slot.kind.label), slot)
                } else {
                    val entry = WorkoutEntry(null, slot.workout, kind = slot.kind)
                    SlotRow(slot.workout.name, slot, Modifier.clickable { actions.openWorkout(entry) })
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
        EntryRow(stringResource(R.string.training_plan), stringResource(detail), actions.openPlan)
    }
}

@Composable
private fun SlotRow(name: String, slot: PlanSlot, modifier: Modifier = Modifier) {
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), Arrangement.SpaceBetween) {
            val color = MaterialTheme.colorScheme.run { if (slot.isDone) onSurfaceVariant else onSurface }
            Text(name, color = color, style = MaterialTheme.typography.titleMedium)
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

private val Reason.text: Int
    get() = when (this) {
        Reason.ILL -> R.string.reason_ill
        Reason.ALREADY_RIDDEN -> R.string.reason_already_ridden
        Reason.MEDICAL_CLEARANCE -> R.string.reason_medical
        Reason.TIRED -> R.string.reason_tired
        Reason.AFTER_HARD_DAY -> R.string.reason_after_hard_day
        Reason.HARD_ENOUGH -> R.string.reason_hard_enough
        Reason.AFTER_BREAK -> R.string.reason_after_break
        Reason.NEXT_IN_WEEK -> R.string.reason_next
        Reason.WEEK_DONE -> R.string.reason_week_done
    }
