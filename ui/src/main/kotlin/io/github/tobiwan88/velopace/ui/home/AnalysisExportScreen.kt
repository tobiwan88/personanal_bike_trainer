package io.github.tobiwan88.velopace.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.tobiwan88.velopace.domain.isInLastWeeks
import io.github.tobiwan88.velopace.ui.R
import io.github.tobiwan88.velopace.ui.component.ChoiceRow
import io.github.tobiwan88.velopace.ui.component.Page
import io.github.tobiwan88.velopace.ui.component.PrimaryButton
import io.github.tobiwan88.velopace.ui.component.toClock
import io.github.tobiwan88.velopace.ui.component.workoutTitle
import java.io.Serializable
import java.time.LocalDate
import kotlin.time.Duration.Companion.seconds

/** The rides to put into a file for analysis. */
sealed interface AnalysisSelection : Serializable {
    data class OneRide(val id: Long) : AnalysisSelection
    data class LastWeeks(val weeks: Int) : AnalysisSelection
}

data class AnalysisRequest(val selection: AnalysisSelection, val includeHeartRate: Boolean) : Serializable

/** The finished rides, newest first. */
data class ExportableRides(val rides: List<SessionEntry> = emptyList(), val today: LocalDate = LocalDate.now())

private const val ONE_RIDE = 0
private val WEEK_CHOICES = listOf(4, 12)
private const val FIRST_RIDES = 5
private const val MORE_RIDES = 10

@Composable
internal fun AnalysisExportScreen(content: ExportableRides, export: (AnalysisRequest) -> Unit, back: () -> Unit) {
    var weeks by rememberSaveable { mutableIntStateOf(WEEK_CHOICES.first()) }
    var chosenRide by rememberSaveable { mutableStateOf<Long?>(null) }
    var includeHeartRate by rememberSaveable { mutableStateOf(true) }
    // The newest ride until the rider picks another.
    val ride = content.rides.firstOrNull { it.id == chosenRide } ?: content.rides.firstOrNull()
    val rideCount = if (weeks == ONE_RIDE) {
        if (ride == null) 0 else 1
    } else {
        content.rides.count { it.day.isInLastWeeks(weeks, content.today) }
    }
    val selection = if (weeks == ONE_RIDE) ride?.let { AnalysisSelection.OneRide(it.id) } else AnalysisSelection.LastWeeks(weeks)

    Page(
        title = stringResource(R.string.analysis_export),
        onBack = back,
        bottomAction = {
            PrimaryButton(stringResource(R.string.analysis_save), Modifier.fillMaxWidth(), rideCount > 0) {
                selection?.let { export(AnalysisRequest(it, includeHeartRate)) }
            }
        },
    ) {
        Text(stringResource(R.string.analysis_export_intro))
        val choices = listOf(ONE_RIDE to stringResource(R.string.analysis_one_ride)) +
            WEEK_CHOICES.map { it to pluralStringResource(R.plurals.analysis_weeks, it, it) }
        ChoiceRow(choices, weeks, { weeks = it })
        when {
            rideCount == 0 -> Quiet(stringResource(R.string.analysis_no_rides))
            weeks == ONE_RIDE -> RidePicker(content.rides, ride?.id) { chosenRide = it }
            else -> Quiet(pluralStringResource(R.plurals.analysis_ride_count, rideCount, rideCount))
        }
        CheckRow(R.string.analysis_include_heart_rate, includeHeartRate) { includeHeartRate = it }
        Contents(includeHeartRate)
    }
}

@Composable
private fun RidePicker(rides: List<SessionEntry>, chosen: Long?, choose: (Long) -> Unit) {
    var shown by rememberSaveable { mutableIntStateOf(FIRST_RIDES) }
    Column(Modifier.selectableGroup()) {
        rides.take(shown).forEach { ride ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp)
                    .selectable(ride.id == chosen, role = Role.RadioButton) { choose(ride.id) },
                Arrangement.spacedBy(12.dp),
                Alignment.CenterVertically,
            ) {
                RadioButton(ride.id == chosen, onClick = null)
                Column {
                    Text(workoutTitle(ride.title), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Quiet(stringResource(R.string.session_size, ride.startedAt, ride.seconds.seconds.toClock()))
                }
            }
        }
        if (rides.size > shown) {
            TextButton({ shown += MORE_RIDES }, Modifier.offset(x = (-12).dp)) {
                Text(stringResource(R.string.analysis_older_rides))
            }
        }
    }
}

@Composable
private fun Contents(includeHeartRate: Boolean) {
    Text(stringResource(R.string.analysis_in_file), style = MaterialTheme.typography.titleLarge)
    Text(stringResource(R.string.analysis_in_file_rides))
    Text(
        stringResource(
            if (includeHeartRate) {
                R.string.analysis_in_file_samples
            } else {
                R.string.analysis_in_file_samples_without_heart_rate
            },
        ),
    )
    Text(stringResource(R.string.analysis_not_in_file), style = MaterialTheme.typography.titleLarge)
    Text(stringResource(R.string.analysis_not_in_file_detail))
    Quiet(stringResource(R.string.analysis_distance_hint))
}
