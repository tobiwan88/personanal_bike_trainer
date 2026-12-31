package io.github.tobiwan88.velopace.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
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
import io.github.tobiwan88.velopace.domain.IntervalReview
import io.github.tobiwan88.velopace.domain.PreviousWorkout
import io.github.tobiwan88.velopace.domain.WorkoutComparison
import io.github.tobiwan88.velopace.ui.R
import io.github.tobiwan88.velopace.ui.component.NO_VALUE
import io.github.tobiwan88.velopace.ui.component.OutlineButton
import io.github.tobiwan88.velopace.ui.home.Quiet
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

@Composable
internal fun WorkoutComparisonSection(
    choices: List<PreviousWorkout>,
    comparison: WorkoutComparison?,
    select: (PreviousWorkout?) -> Unit,
    intervals: List<IntervalReview>,
    ftpWatts: Int,
    effort: Int?,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val format = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
    Box {
        OutlineButton(stringResource(R.string.compare_workout), Modifier.fillMaxWidth()) { open = true }
        DropdownMenu(open, { open = false }) {
            choices.forEach { ride ->
                DropdownMenuItem(
                    text = { Text(format.format(Date(ride.startedAtMs))) },
                    onClick = {
                        open = false
                        select(ride)
                    },
                )
            }
        }
    }
    if (comparison == null) return
    val previous = comparison.previous
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(format.format(Date(previous.startedAtMs)), style = MaterialTheme.typography.titleLarge)
        Quiet(stringResource(R.string.compare_hint))
        ComparisonRow(stringResource(R.string.compare_ftp), ftpWatts.toString(), previous.ftpWatts.toString())
        ComparisonRow(stringResource(R.string.compare_effort), effort?.toString() ?: NO_VALUE, previous.effort?.toString() ?: NO_VALUE)
        val now = intervals.associateBy { it.step }
        val then = comparison.intervals.associateBy { it.step }
        (now.keys + then.keys).sorted().forEach { step ->
            HorizontalDivider()
            Text(stringResource(R.string.interval_step, step), style = MaterialTheme.typography.titleMedium)
            val a = now[step]
            val b = then[step]
            ComparisonRow(stringResource(R.string.compare_power), a.power(ftpWatts), b.power(previous.ftpWatts))
            ComparisonRow(stringResource(R.string.compare_bpm), a.reading { it.heartRateBpm }, b.reading { it.heartRateBpm })
            ComparisonRow(stringResource(R.string.compare_rpm), a.reading { it.cadenceRpm }, b.reading { it.cadenceRpm })
        }
        OutlineButton(stringResource(R.string.compare_close), Modifier.fillMaxWidth()) { select(null) }
    }
}

@Composable
private fun ComparisonRow(label: String, current: String, previous: String) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(current, Modifier.weight(1f))
        Text(previous, Modifier.weight(1f))
    }
}

@Composable
private fun IntervalReview?.power(ftpWatts: Int): String = when {
    this == null -> NO_VALUE
    skipped -> stringResource(R.string.compare_skipped)
    else -> actualWatts?.let { "$it · ${(100.0 * it / ftpWatts).roundToInt()}%" } ?: NO_VALUE
}

private fun IntervalReview?.reading(get: (IntervalReview) -> Int?): String =
    this?.takeUnless { it.skipped }?.let(get)?.toString() ?: NO_VALUE
