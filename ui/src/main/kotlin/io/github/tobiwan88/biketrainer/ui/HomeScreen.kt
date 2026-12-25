package io.github.tobiwan88.biketrainer.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/** [id] is null for built-in entries, which cannot be deleted. */
data class ListEntry(val id: Long?, val title: String, val detail: String)

data class HomeContent(
    val trainerName: String? = null,
    val strapName: String? = null,
    val workouts: List<ListEntry> = emptyList(),
    val routes: List<ListEntry> = emptyList(),
    val sessions: List<ListEntry> = emptyList(),
)

class HomeActions(
    val chooseTrainer: () -> Unit,
    val chooseStrap: () -> Unit,
    val openSettings: () -> Unit,
    val importFile: () -> Unit,
    val rideWorkout: (ListEntry) -> Unit,
    val deleteWorkout: (Long) -> Unit,
    val rideRoute: (ListEntry) -> Unit,
    val deleteRoute: (Long) -> Unit,
    val exportSession: (ListEntry) -> Unit,
    val deleteSession: (Long) -> Unit,
)

@Composable
fun HomeScreen(content: HomeContent, actions: HomeActions) {
    LazyColumn(Modifier.safeDrawingPadding().padding(horizontal = 16.dp)) {
        item {
            val trainerName = content.trainerName ?: stringResource(R.string.simulated_trainer)
            EntryRow(stringResource(R.string.trainer), trainerName, actions.chooseTrainer)
            EntryRow(
                stringResource(R.string.heart_rate_strap),
                content.strapName ?: stringResource(R.string.none),
                actions.chooseStrap,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(actions.openSettings) { Text(stringResource(R.string.settings)) }
                TextButton(actions.importFile) { Text(stringResource(R.string.import_file)) }
            }
        }
        section(R.string.workouts, content.workouts, actions.rideWorkout, actions.deleteWorkout)
        section(R.string.routes, content.routes, actions.rideRoute, actions.deleteRoute)
        section(R.string.history, content.sessions, actions.exportSession, actions.deleteSession, R.string.export_fit)
    }
}

private fun LazyListScope.section(
    title: Int,
    entries: List<ListEntry>,
    onSelect: (ListEntry) -> Unit,
    onDelete: (Long) -> Unit,
    actionLabel: Int? = null,
) {
    if (entries.isEmpty()) return
    item {
        Text(
            stringResource(title),
            Modifier.padding(top = 24.dp, bottom = 4.dp),
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.titleLarge,
        )
    }
    items(entries) { entry ->
        EntryRow(entry.title, entry.detail, onClick = { onSelect(entry) }.takeIf { actionLabel == null }) {
            actionLabel?.let { TextButton({ onSelect(entry) }) { Text(stringResource(it)) } }
            entry.id?.let { TextButton({ onDelete(it) }) { Text(stringResource(R.string.delete)) } }
        }
    }
}

@Composable
internal fun EntryRow(title: String, detail: String, onClick: (() -> Unit)?, buttons: @Composable () -> Unit = {}) {
    val modifier = if (onClick == null) Modifier else Modifier.clickable(onClick = onClick)
    Row(modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(detail, style = MaterialTheme.typography.bodyMedium)
        }
        buttons()
    }
}
