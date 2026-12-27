package io.github.tobiwan88.velopace.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.tobiwan88.velopace.domain.PastRide
import io.github.tobiwan88.velopace.domain.StepTarget
import io.github.tobiwan88.velopace.domain.Workout
import io.github.tobiwan88.velopace.ui.R
import io.github.tobiwan88.velopace.ui.chart.WorkoutProfile
import io.github.tobiwan88.velopace.ui.component.ChoiceRow
import io.github.tobiwan88.velopace.ui.component.EditFolderDialog
import io.github.tobiwan88.velopace.ui.component.PagePadding
import io.github.tobiwan88.velopace.ui.component.ReadablePageWidth
import io.github.tobiwan88.velopace.ui.component.workoutTitle
import io.github.tobiwan88.velopace.workout.plan.WorkoutCategory
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.DurationUnit

class WorkoutListActions(
    val open: (WorkoutEntry) -> Unit,
    val create: () -> Unit,
    val importFile: () -> Unit,
    val renameFolder: (from: String, to: String?) -> Unit,
    val back: () -> Unit,
)

/** Recently ridden and own workouts first, then the built-in ones by goal. */
@Composable
fun WorkoutListScreen(content: HomeContent, actions: WorkoutListActions) {
    var longest by rememberSaveable { mutableIntStateOf(ANY_LENGTH) }
    val fitting = content.workouts.filter { longest == ANY_LENGTH || it.workout.duration <= longest.minutes }
    val recent = content.sessions.map { it.title }.distinct()
        .mapNotNull { title -> fitting.find { it.workout.name == title } }
        .take(RECENT_COUNT)
    var editedFolder by rememberSaveable { mutableStateOf<String?>(null) }
    editedFolder?.let { folder ->
        EditFolderDialog(
            folder,
            change = {
                actions.renameFolder(folder, it)
                editedFolder = null
            },
            dismiss = { editedFolder = null },
        )
    }

    Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.widthIn(max = ReadablePageWidth).fillMaxSize(),
            contentPadding = PaddingValues(start = PagePadding, end = PagePadding, bottom = PagePadding),
        ) {
            item {
                Column {
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(actions.back) { Text(stringResource(R.string.back)) }
                        Text("", Modifier.weight(1f))
                        TextButton(actions.create) { Text(stringResource(R.string.new_workout)) }
                        TextButton(actions.importFile) { Text(stringResource(R.string.import_file)) }
                    }
                    Text(stringResource(R.string.workouts), style = MaterialTheme.typography.headlineMedium)
                    val lengths = listOf(
                        ANY_LENGTH to stringResource(R.string.any_length),
                        45 to stringResource(R.string.up_to_minutes, 45),
                        60 to stringResource(R.string.up_to_minutes, 60),
                    )
                    Row(Modifier.padding(top = 12.dp)) { ChoiceRow(lengths, longest, { longest = it }) }
                }
            }
            group(R.string.recently_ridden, recent, actions)
            ownWorkouts(fitting.filter { it.id != null }, content.folders, actions) { editedFolder = it }
            WorkoutCategory.entries.forEach { category ->
                group(category.label, fitting.filter { it.kind?.category == category }, actions)
            }
            // The tests are all-out efforts.
            if (!content.needsMedicalClearance) group(R.string.ftp_tests, content.ftpTests, actions)
        }
    }
}

/** Workouts outside a folder first, then one group per folder. */
private fun LazyListScope.ownWorkouts(
    own: List<WorkoutEntry>,
    folders: List<String>,
    actions: WorkoutListActions,
    editFolder: (String) -> Unit,
) {
    if (own.isEmpty()) return
    section(R.string.my_workouts)
    items(own.filter { it.folder == null }) { CatalogueRow(it) { actions.open(it) } }
    folders.forEach { folder ->
        val inside = own.filter { it.folder == folder }
        if (inside.isEmpty()) return@forEach
        item { FolderTitle(folder) { editFolder(folder) } }
        items(inside) { CatalogueRow(it) { actions.open(it) } }
    }
}

@Composable
private fun FolderTitle(name: String, edit: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
        TextButton(edit) { Text(stringResource(R.string.edit)) }
    }
}

private fun LazyListScope.group(title: Int, entries: List<WorkoutEntry>, actions: WorkoutListActions) {
    if (entries.isEmpty()) return
    section(title)
    items(entries) { CatalogueRow(it) { actions.open(it) } }
}

@Composable
private fun CatalogueRow(entry: WorkoutEntry, onClick: () -> Unit) {
    val details = listOfNotNull(
        stringResource(R.string.minutes, entry.workout.duration.inWholeMinutes),
        entry.workout.hardMinutes().takeIf { it > 0 }?.let { stringResource(R.string.hard_minutes, it) },
        entry.kind?.takeIf { it.isStudied }?.let { stringResource(R.string.studied_format) },
    )
    EntryRow(workoutTitle(entry.workout.name), details.joinToString(" · "), onClick) {
        WorkoutProfile(entry.workout, ProfileSize)
    }
}

private fun Workout.hardMinutes(): Int = steps
    .filter { step ->
        val target = step.target as? StepTarget.FtpPercent
        target != null && (target.start + target.end) / 2 >= PastRide.HARD_FTP_SHARE * 100
    }
    .fold(Duration.ZERO) { total, step -> total + step.duration }
    .toDouble(DurationUnit.MINUTES)
    .roundToInt()

private val WorkoutCategory.label: Int
    get() = when (this) {
        WorkoutCategory.RECOVERY -> R.string.kind_recovery
        WorkoutCategory.ENDURANCE -> R.string.kind_endurance
        WorkoutCategory.TEMPO -> R.string.kind_tempo
        WorkoutCategory.SWEET_SPOT -> R.string.kind_sweet_spot
        WorkoutCategory.THRESHOLD -> R.string.kind_threshold
        WorkoutCategory.VO2_MAX -> R.string.kind_vo2_max
    }

private const val ANY_LENGTH = 0
private const val RECENT_COUNT = 3
