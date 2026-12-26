package io.github.tobiwan88.velopace.home

import io.github.tobiwan88.velopace.device.DevicePreferences
import io.github.tobiwan88.velopace.domain.Route
import io.github.tobiwan88.velopace.storage.TrainingDatabase
import io.github.tobiwan88.velopace.storage.route.RouteEntity
import io.github.tobiwan88.velopace.storage.route.loadOutline
import io.github.tobiwan88.velopace.storage.session.profilePercents
import io.github.tobiwan88.velopace.storage.workout.observeWorkouts
import io.github.tobiwan88.velopace.training.dayOf
import io.github.tobiwan88.velopace.ui.home.HomeContent
import io.github.tobiwan88.velopace.ui.home.RouteEntry
import io.github.tobiwan88.velopace.ui.home.SessionEntry
import io.github.tobiwan88.velopace.ui.home.WorkoutEntry
import java.text.DateFormat
import java.util.Date
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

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
            val seconds = (it.endedAtMs - it.startedAtMs).milliseconds.inWholeSeconds
            val startedAt = date.format(Date(it.startedAtMs))
            SessionEntry(it.id, it.title, dayOf(it.startedAtMs), startedAt, seconds, it.profilePercents())
        }
    }

    fun overview(devices: DevicePreferences, scope: CoroutineScope): Flow<HomeContent> {
        val thumbnails = routes.flowOn(Dispatchers.Default).stateIn(scope, SharingStarted.WhileSubscribed(), null)
        return combine(devices.trainer.device, devices.strap.device, workouts, thumbnails, sessions) { trainer, strap, workouts, routes, sessions ->
            HomeContent(trainer?.name, strap?.name, workouts, routes, sessions)
        }.flowOn(Dispatchers.Default)
    }

    /** Null if the route was deleted while the list was read; the list without it follows. */
    private suspend fun outlineOf(row: RouteEntity): Route? = outlines[row.id] ?: run {
        val points = database.routes().loadOutline(row.id, OUTLINE_POINTS)
        if (points.isEmpty()) return null
        Route(row.name, points).also { outlines[row.id] = it }
    }
}

private const val OUTLINE_POINTS = 80
