package io.github.tobiwan88.velopace.ui.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.tobiwan88.velopace.domain.FtpChange
import io.github.tobiwan88.velopace.domain.RideStats
import io.github.tobiwan88.velopace.domain.TrainingInsights
import io.github.tobiwan88.velopace.domain.TrainingWeek
import io.github.tobiwan88.velopace.ui.R
import io.github.tobiwan88.velopace.ui.chart.LabelledChart
import io.github.tobiwan88.velopace.ui.chart.WeeklyBars
import io.github.tobiwan88.velopace.ui.component.ChoiceRow
import io.github.tobiwan88.velopace.ui.component.Figure
import io.github.tobiwan88.velopace.ui.component.FigureGrid
import io.github.tobiwan88.velopace.ui.component.NO_VALUE
import io.github.tobiwan88.velopace.ui.component.Page
import io.github.tobiwan88.velopace.ui.home.Quiet
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.time.Duration

/** [weeks] and [ftpChanges] are oldest first. */
data class ProgressContent(
    val weeks: List<TrainingWeek> = emptyList(),
    val bestWatts: Map<Duration, Int> = emptyMap(),
    val ftpChanges: List<FtpChange> = emptyList(),
    val insights: TrainingInsights? = null,
)

private enum class Range(val weeks: Int, val label: Int) {
    QUARTER(12, R.string.twelve_weeks),
    YEAR(52, R.string.one_year),
    ALL(Int.MAX_VALUE, R.string.all_time),
}

@Composable
fun ProgressScreen(content: ProgressContent, back: () -> Unit) = Page(stringResource(R.string.progress), back) {
    content.insights?.let { Insights(it) }
    SectionTitle(R.string.weekly_minutes)
    if (content.weeks.isNotEmpty()) WeeklyMinutes(content.weeks)
    SectionTitle(R.string.best_power)
    Column {
        val bests = RideStats.BEST_EFFORT_WINDOWS.map { Figure("${content.bestWatts[it] ?: NO_VALUE}", it.label()) }
        FigureGrid(bests, columns = 5)
        Quiet(stringResource(R.string.best_power_hint))
    }
    SectionTitle(R.string.ftp_history)
    FtpHistory(content.ftpChanges)
}

@Composable
private fun WeeklyMinutes(allWeeks: List<TrainingWeek>) {
    var range by rememberSaveable { mutableStateOf(Range.QUARTER) }
    ChoiceRow(Range.entries.map { it to stringResource(it.label) }, range, { range = it })
    val weeks = allWeeks.takeLast(range.weeks)
    // Negative until a week is tapped, which stands for the current one.
    var tapped by rememberSaveable(range) { mutableIntStateOf(-1) }
    val selected = if (tapped in weeks.indices) tapped else weeks.lastIndex
    val minutes = weeks.map { it.ridingTime.inWholeMinutes }
    val week = weeks[selected]
    val description = stringResource(R.string.weekly_minutes)
    LabelledChart(
        title = stringResource(R.string.week_minutes, week.monday.toText(), minutes[selected]),
        scale = if (minutes.max() > 0) stringResource(R.string.most_minutes, minutes.max()) else "",
        start = weeks.first().monday.toText(),
        end = weeks.last().monday.toText(),
        height = 160.dp,
    ) { WeeklyBars(minutes, selected, { tapped = it }, description, it) }
}

@Composable
private fun FtpHistory(changes: List<FtpChange>) {
    if (changes.isEmpty()) Quiet(NO_VALUE)
    Column {
        changes.indices.reversed().forEach { index ->
            val change = changes[index]
            val difference = changes.getOrNull(index - 1)?.let { change.ftpWatts - it.ftpWatts }
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), Arrangement.spacedBy(16.dp)) {
                Text(change.day.toText(), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                difference?.let { Quiet(stringResource(R.string.ftp_difference, it)) }
                Text(stringResource(R.string.watts, change.ftpWatts), style = MaterialTheme.typography.titleMedium)
            }
            HorizontalDivider()
        }
    }
}

@Composable
internal fun SectionTitle(title: Int) = Text(
    stringResource(title),
    Modifier.padding(top = 8.dp),
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    style = MaterialTheme.typography.titleLarge,
)

@Composable
internal fun Duration.label(): String =
    if (inWholeMinutes == 0L) stringResource(R.string.seconds, inWholeSeconds) else stringResource(R.string.minutes, inWholeMinutes)

internal fun LocalDate.toText(): String = format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
