package io.github.tobiwan88.velopace.home

import io.github.tobiwan88.velopace.domain.Route
import io.github.tobiwan88.velopace.storage.TrainingDatabase
import io.github.tobiwan88.velopace.storage.route.RouteEntity
import io.github.tobiwan88.velopace.storage.route.loadOutline
import io.github.tobiwan88.velopace.storage.session.profilePercents
import io.github.tobiwan88.velopace.storage.workout.observeWorkouts
import io.github.tobiwan88.velopace.training.dayOf
import io.github.tobiwan88.velopace.ui.home.RouteEntry
import io.github.tobiwan88.velopace.ui.home.SessionEntry
import io.github.tobiwan88.velopace.ui.home.WorkoutEntry
import java.text.DateFormat
import java.util.Date
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** What the rider has stored, as the overview lists it. Each list only changes with its own data. */
class OverviewLists(private val database: TrainingDatabase) {
    /** Imported routes never change, so each thumbnail is only read once, for as long as its route exists. */
    private val outlines = mutableMapOf<Long, Route>()

    internal val outlinedRoutes: Set<Long> get() = outlines.keys

    val workouts: Flow<List<WorkoutEntry>> = database.workouts().observeWorkouts().map { stored ->
        stored.map { WorkoutEntry(it.id, it.workout, folder = it.folder) }
    }

    val routes: Flow<List<RouteEntry>> = database.routes().observeAll().map { rows ->
        outlines.keys.retainAll(rows.mapTo(HashSet()) { it.id })
        rows.mapNotNull { row ->
            outlineOf(row)?.let { RouteEntry(row.id, it, row.distanceMeters, row.ascentMeters) }
        }
    }

    val sessions: Flow<List<SessionEntry>> = database.sessions().observeFinished().map { rows ->
        val date = DateFormat.getDateInstance()
        rows.map {
            val minutes = (it.endedAtMs - it.startedAtMs).milliseconds.inWholeMinutes
            val startedAt = date.format(Date(it.startedAtMs))
            SessionEntry(it.id, it.title, dayOf(it.startedAtMs), startedAt, minutes, it.profilePercents())
        }
    }

    /** Null if the route was deleted while the list was read; the list without it follows. */
    private suspend fun outlineOf(row: RouteEntity): Route? = outlines[row.id] ?: run {
        val points = database.routes().loadOutline(row.id, OUTLINE_POINTS)
        if (points.isEmpty()) return null
        Route(row.name, points).also { outlines[row.id] = it }
    }
}

private const val OUTLINE_POINTS = 80
