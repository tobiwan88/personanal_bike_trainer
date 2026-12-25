package io.github.tobiwan88.biketrainer.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.tobiwan88.biketrainer.domain.Workout
import io.github.tobiwan88.biketrainer.ui.R
import io.github.tobiwan88.biketrainer.ui.chart.WorkoutProfile
import io.github.tobiwan88.biketrainer.ui.component.PagePadding
import io.github.tobiwan88.biketrainer.ui.component.toDecimals

/** [id] is null for the built-in workout. */
data class WorkoutEntry(val id: Long?, val workout: Workout)

data class RouteEntry(val id: Long, val name: String, val distanceMeters: Double, val ascentMeters: Double)

data class SessionEntry(val id: Long, val title: String, val startedAt: String, val minutes: Long)

data class HomeContent(
    val trainerName: String? = null,
    val strapName: String? = null,
    val workouts: List<WorkoutEntry> = emptyList(),
    val routes: List<RouteEntry> = emptyList(),
    val sessions: List<SessionEntry> = emptyList(),
)

class HomeActions(
    val chooseTrainer: () -> Unit,
    val chooseStrap: () -> Unit,
    val openSettings: () -> Unit,
    val importFile: () -> Unit,
    val openWorkout: (id: Long?) -> Unit,
    val openRoute: (id: Long) -> Unit,
    val openSession: (id: Long) -> Unit,
)

@Composable
fun HomeScreen(content: HomeContent, actions: HomeActions) {
    LazyColumn(
        Modifier.fillMaxSize().safeDrawingPadding(),
        contentPadding = PaddingValues(start = PagePadding, end = PagePadding, bottom = PagePadding),
    ) {
        item {
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text(stringResource(R.string.ready_to_ride), style = MaterialTheme.typography.headlineMedium)
                TextButton(actions.openSettings, Modifier.offset(x = 12.dp)) { Text(stringResource(R.string.settings)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val trainerName = content.trainerName ?: stringResource(R.string.simulated_trainer)
                Device(stringResource(R.string.trainer), trainerName, Modifier.weight(1f), actions.chooseTrainer)
                val strapName = content.strapName ?: stringResource(R.string.none)
                Device(stringResource(R.string.heart_rate_strap), strapName, Modifier.weight(1f), actions.chooseStrap)
            }
        }
        section(R.string.workouts, action = { TextButton(actions.importFile, Modifier.offset(x = 12.dp)) { Text(stringResource(R.string.import_file)) } })
        items(content.workouts) { WorkoutRow(it.workout) { actions.openWorkout(it.id) } }
        section(R.string.routes)
        if (content.routes.isEmpty()) item { Quiet(stringResource(R.string.no_routes)) }
        items(content.routes) { route ->
            val distance = (route.distanceMeters / 1000).toDecimals(1)
            val detail = stringResource(R.string.route_size, distance, route.ascentMeters.toDecimals(0))
            EntryRow(route.name, detail, { actions.openRoute(route.id) })
        }
        section(R.string.history)
        if (content.sessions.isEmpty()) item { Quiet(stringResource(R.string.no_sessions)) }
        items(content.sessions) { session ->
            val detail = stringResource(R.string.session_size, session.startedAt, session.minutes)
            EntryRow(session.title, detail, { actions.openSession(session.id) })
        }
    }
}

private fun LazyListScope.section(title: Int, action: @Composable () -> Unit = {}) = item {
    Row(Modifier.fillMaxWidth().padding(top = 28.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(stringResource(title), Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.titleLarge)
        action()
    }
}

@Composable
private fun Device(label: String, name: String, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(16.dp),
    ) {
        Quiet(label)
        Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun WorkoutRow(workout: Workout, onClick: () -> Unit) {
    val detail = stringResource(R.string.minutes, workout.duration.inWholeMinutes)
    EntryRow(workout.name, detail, onClick) { WorkoutProfile(workout, Modifier.size(width = 112.dp, height = 36.dp)) }
}

@Composable
internal fun EntryRow(title: String, detail: String, onClick: () -> Unit, trailing: @Composable () -> Unit = {}) {
    Column(Modifier.clickable(onClick = onClick)) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 14.dp),
            Arrangement.spacedBy(16.dp),
            Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (detail.isNotEmpty()) Quiet(detail)
            }
            trailing()
        }
        HorizontalDivider()
    }
}

@Composable
internal fun Quiet(text: String) =
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
