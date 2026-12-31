package io.github.tobiwan88.velopace.ui.home

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.tobiwan88.velopace.domain.Condition
import io.github.tobiwan88.velopace.domain.FtpTest
import io.github.tobiwan88.velopace.domain.Route
import io.github.tobiwan88.velopace.domain.Workout
import io.github.tobiwan88.velopace.ui.R
import io.github.tobiwan88.velopace.ui.chart.ElevationProfile
import io.github.tobiwan88.velopace.ui.chart.RideProfile
import io.github.tobiwan88.velopace.ui.chart.WorkoutProfile
import io.github.tobiwan88.velopace.ui.component.LineIcon
import io.github.tobiwan88.velopace.ui.component.PagePadding
import io.github.tobiwan88.velopace.ui.component.ReadablePageWidth
import io.github.tobiwan88.velopace.ui.component.TwoColumnWidth
import io.github.tobiwan88.velopace.ui.component.WidePageWidth
import io.github.tobiwan88.velopace.ui.component.toClock
import io.github.tobiwan88.velopace.ui.component.toDecimals
import io.github.tobiwan88.velopace.ui.component.workoutTitle
import io.github.tobiwan88.velopace.workout.plan.Proposal
import io.github.tobiwan88.velopace.workout.plan.TrainingCalendar
import io.github.tobiwan88.velopace.workout.plan.WorkoutKind
import java.time.LocalDate
import kotlin.time.Duration.Companion.seconds

/** [id] is null for a built-in workout, [folder] for one outside a folder. */
data class WorkoutEntry(
    val id: Long?,
    val workout: Workout,
    val ftpTest: FtpTest? = null,
    val kind: WorkoutKind? = null,
    val folder: String? = null,
)

/** [outline] is a coarse version of the route, just enough for a small profile. */
data class RouteEntry(val id: Long, val outline: Route, val distanceMeters: Double, val ascentMeters: Double)

/** [profile] is the power over the ride in percent of FTP, empty without a power meter. */
data class SessionEntry(
    val id: Long,
    val title: String,
    val day: LocalDate,
    val startedAt: String,
    val seconds: Long,
    val profile: List<Int> = emptyList(),
)

data class HomeContent(
    val trainerName: String? = null,
    val strapName: String? = null,
    val workouts: List<WorkoutEntry> = emptyList(),
    /** Null while they are still being read. */
    val routes: List<RouteEntry>? = emptyList(),
    val sessions: List<SessionEntry> = emptyList(),
    val ftpTests: List<WorkoutEntry> = emptyList(),
    val today: Today? = null,
    val needsMedicalClearance: Boolean = false,
) {
    /** The folders of the rider's own workouts. */
    val folders: List<String> get() = workouts.mapNotNull { it.folder }.distinct().sortedWith(String.CASE_INSENSITIVE_ORDER)
}

class HomeActions(
    val chooseTrainer: () -> Unit,
    val chooseStrap: () -> Unit,
    val openSettings: () -> Unit,
    val importFile: () -> Unit,
    val openWorkout: (WorkoutEntry) -> Unit,
    val reportCondition: (Condition) -> Unit,
    val openWorkouts: () -> Unit,
    val openRoute: (id: Long) -> Unit,
    val openSession: (id: Long) -> Unit,
    val startFreeRide: () -> Unit,
    val openProgress: () -> Unit,
    val openTrainingPlan: () -> Unit,
    val acceptProposal: (Proposal) -> Unit,
    val declineProposal: (Proposal) -> Unit,
    val saveCalendar: (TrainingCalendar) -> Unit = {},
)

@Composable
fun HomeScreen(content: HomeContent, actions: HomeActions) {
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
        if (maxWidth >= TwoColumnWidth) {
            Column(Modifier.widthIn(max = WidePageWidth).fillMaxSize().padding(horizontal = PagePadding)) {
                HomeHeader(actions)
                Row(Modifier.weight(1f).fillMaxWidth(), Arrangement.spacedBy(28.dp)) {
                    LazyColumn(
                        Modifier.weight(1f).fillMaxHeight(),
                        contentPadding = PaddingValues(bottom = PagePadding),
                    ) { rideNowItems(content, actions) }
                    LazyColumn(
                        Modifier.weight(1f).fillMaxHeight(),
                        contentPadding = PaddingValues(bottom = PagePadding),
                    ) { libraryItems(content, actions) }
                }
            }
        } else {
            LazyColumn(
                Modifier.widthIn(max = ReadablePageWidth).fillMaxSize(),
                contentPadding = PaddingValues(start = PagePadding, end = PagePadding, bottom = PagePadding),
            ) {
                item { HomeHeader(actions) }
                rideNowItems(content, actions)
                libraryItems(content, actions)
            }
        }
    }
}

@Composable
private fun HomeHeader(actions: HomeActions) {
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        // Shrinks beside long button labels instead of breaking over two lines.
        val titleStyle = MaterialTheme.typography.headlineMedium
        Text(
            stringResource(R.string.app_title),
            Modifier.weight(1f),
            style = titleStyle,
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(maxFontSize = titleStyle.fontSize),
        )
        TextButton(actions.importFile) { Text(stringResource(R.string.import_file)) }
        TextButton(actions.openSettings, Modifier.offset(x = 12.dp)) { Text(stringResource(R.string.settings)) }
    }
}

private fun LazyListScope.rideNowItems(content: HomeContent, actions: HomeActions) {
    content.today?.let { today(it, actions) }
    item {
        val trainerName = content.trainerName ?: stringResource(R.string.simulated_trainer)
        ValueRow(stringResource(R.string.trainer), trainerName, R.drawable.ic_trainer, actions.chooseTrainer)
        val strapName = content.strapName ?: stringResource(R.string.none)
        ValueRow(stringResource(R.string.heart_rate), strapName, R.drawable.ic_heart, actions.chooseStrap)
        Column(Modifier.padding(top = 12.dp)) {
            val detail = stringResource(R.string.free_ride_detail)
            EntryRow(stringResource(R.string.free_ride), detail, actions.startFreeRide, R.drawable.ic_bike)
        }
    }
    content.today?.let { week(it, actions) }
}

private fun LazyListScope.libraryItems(content: HomeContent, actions: HomeActions) {
    section(R.string.workouts)
    item {
        val detail = stringResource(R.string.all_workouts_detail)
        EntryRow(stringResource(R.string.all_workouts), detail, actions.openWorkouts, R.drawable.ic_workouts)
    }
    item {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            SectionTitle(stringResource(R.string.routes))
            TextButton(actions.importFile) { Text(stringResource(R.string.import_gpx)) }
        }
    }
    if (content.routes?.isEmpty() == true) item { Quiet(stringResource(R.string.no_routes)) }
    items(content.routes.orEmpty()) { route ->
        val distance = (route.distanceMeters / 1000).toDecimals(1)
        val detail = stringResource(R.string.route_size, distance, route.ascentMeters.toDecimals(0))
        EntryRow(
            route.outline.name,
            detail,
            onClick = { actions.openRoute(route.id) },
            below = { ElevationProfile(route.outline, ProfileSize) },
        )
    }
    section(R.string.history)
    item {
        val detail = stringResource(R.string.progress_detail)
        EntryRow(stringResource(R.string.progress), detail, actions.openProgress, R.drawable.ic_progress)
    }
    if (content.sessions.isEmpty()) item { Quiet(stringResource(R.string.no_sessions)) }
    items(content.sessions, key = { it.id }) { session ->
        val detail = stringResource(R.string.session_size, session.startedAt, session.seconds.seconds.toClock())
        EntryRow(workoutTitle(session.title), detail, { actions.openSession(session.id) }) {
            if (session.profile.isNotEmpty()) RideProfile(session.profile, ProfileSize)
        }
    }
}

internal fun LazyListScope.section(title: Int) = item { SectionTitle(stringResource(title)) }

@Composable
internal fun SectionTitle(title: String) {
    Text(
        title,
        Modifier.padding(top = 28.dp, bottom = 4.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.titleLarge,
    )
}

@Composable
internal fun ValueRow(label: String, value: String, @DrawableRes icon: Int? = null, onClick: () -> Unit) {
    Column(Modifier.clickable(onClick = onClick)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp),
            Arrangement.spacedBy(16.dp),
            Alignment.CenterVertically,
        ) {
            icon?.let { LineIcon(it) }
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleMedium)
            Text(
                value,
                Modifier.weight(1f),
                textAlign = TextAlign.End,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium,
            )
        }
        HorizontalDivider()
    }
}

internal val ProfileSize = Modifier.fillMaxWidth().height(40.dp)

@Composable
internal fun WorkoutRow(workout: Workout, onClick: () -> Unit) {
    val detail = stringResource(R.string.minutes, workout.duration.inWholeMinutes)
    EntryRow(workoutTitle(workout.name), detail, onClick) { WorkoutProfile(workout, ProfileSize) }
}

/** A card for something that can be opened, with room [below] its name for a profile. */
@Composable
internal fun EntryRow(
    title: String,
    detail: String,
    onClick: () -> Unit,
    @DrawableRes icon: Int? = null,
    below: @Composable () -> Unit = {},
) {
    Column(
        Modifier
            .padding(vertical = 4.dp)
            .fillMaxWidth()
            .clip(CardShape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        Arrangement.spacedBy(8.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            icon?.let { LineIcon(it) }
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (detail.isNotEmpty()) Quiet(detail)
            }
        }
        below()
    }
}

private val CardShape = RoundedCornerShape(8.dp)

@Composable
internal fun Quiet(text: String) =
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
