package io.github.tobiwan88.velopace.ui.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.tobiwan88.velopace.domain.TrainingBalance
import io.github.tobiwan88.velopace.domain.TrainingInsights
import io.github.tobiwan88.velopace.ui.R
import io.github.tobiwan88.velopace.ui.component.ChoiceRow
import io.github.tobiwan88.velopace.ui.component.Figure
import io.github.tobiwan88.velopace.ui.component.FigureGrid
import io.github.tobiwan88.velopace.ui.component.NO_VALUE
import io.github.tobiwan88.velopace.ui.home.Quiet

@Composable
internal fun Insights(data: TrainingInsights) {
    SectionTitle(R.string.report_title)
    var current by rememberSaveable { mutableStateOf(true) }
    ChoiceRow(
        listOf(false to stringResource(R.string.report_previous), true to stringResource(R.string.this_week)),
        current,
        { current = it },
    )
    val week = if (current) data.current else data.previous
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Quiet(stringResource(R.string.report_since, week.monday.toText()))
        FigureGrid(
            listOf(
                Figure(week.rides.toString(), stringResource(R.string.report_sessions)),
                Figure(week.minutes.toString(), "min"),
                Figure(week.load?.toString() ?: NO_VALUE, stringResource(R.string.training_load)),
            ),
        )
        week.completion?.let { Text(stringResource(R.string.report_target, it)) }
        week.improvement?.let { Text(stringResource(R.string.report_gain, it.duration.label(), it.difference ?: 0)) }
        Quiet(stringResource(R.string.report_basis))
    }
    Balance(data.balance)
    SectionTitle(R.string.profile_title)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (data.profile.isEmpty()) {
            Quiet(stringResource(R.string.profile_empty))
        } else {
            Quiet(stringResource(R.string.profile_hint))
            data.profile.forEach { power ->
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                    Text(power.duration.label(), Modifier.weight(1f))
                    Text(stringResource(R.string.watts, power.watts), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Text(power.difference?.let { stringResource(R.string.ftp_difference, it) } ?: NO_VALUE, Modifier.weight(1f))
                }
            }
            data.strongestGain?.let { Text(stringResource(R.string.profile_gain, it.duration.label())) }
            data.focus?.let { Text(stringResource(R.string.profile_focus, it.duration.label())) }
        }
    }
}

@Composable
private fun Balance(balance: TrainingBalance) {
    SectionTitle(R.string.balance_title)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (balance.measured > 0) {
            FigureGrid(
                listOf(
                    Figure(balance.fitness.toString(), stringResource(R.string.balance_fitness)),
                    Figure(balance.fatigue.toString(), stringResource(R.string.balance_fatigue)),
                    Figure(balance.form.toString(), stringResource(R.string.balance_form)),
                ),
            )
            if (balance.highFatigue) Text(stringResource(R.string.balance_rest))
            Quiet(stringResource(R.string.balance_basis, balance.measured, balance.total))
        }
        if (!balance.established) Quiet(stringResource(R.string.balance_early))
    }
}
