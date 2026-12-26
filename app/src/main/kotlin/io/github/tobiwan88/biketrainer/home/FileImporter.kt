package io.github.tobiwan88.biketrainer.home

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import io.github.tobiwan88.biketrainer.domain.InputException
import io.github.tobiwan88.biketrainer.domain.Problem
import io.github.tobiwan88.biketrainer.domain.RiderSettings
import io.github.tobiwan88.biketrainer.domain.Route
import io.github.tobiwan88.biketrainer.domain.Workout
import io.github.tobiwan88.biketrainer.domain.requireInput
import io.github.tobiwan88.biketrainer.fit.FitRide
import io.github.tobiwan88.biketrainer.route.GpxParser
import io.github.tobiwan88.biketrainer.storage.TrainingDatabase
import io.github.tobiwan88.biketrainer.storage.route.add
import io.github.tobiwan88.biketrainer.storage.session.SessionEntity
import io.github.tobiwan88.biketrainer.storage.workout.add
import io.github.tobiwan88.biketrainer.workout.file.ErgParser
import io.github.tobiwan88.biketrainer.workout.file.ZwoParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.GZIPInputStream
import kotlin.time.Duration.Companion.days

sealed interface Imported {
    data class Plan(val destination: HomeDestination) : Imported

    /** [isNew] is false if the ride was already in the history. */
    data class Ride(val sessionId: Long, val isNew: Boolean) : Imported
}

/** Stores the workout, route or ride in a file the rider picked. */
class FileImporter(private val context: Context, private val database: TrainingDatabase) {
    suspend fun import(document: Uri, settings: RiderSettings): Imported = withContext(Dispatchers.IO) {
        val fileName = nameOf(document) ?: throw InputException(Problem.FILE_WITHOUT_NAME, "File has no name")
        val isCompressedRide = fileName.endsWith(".fit.gz", ignoreCase = true)
        val type = if (isCompressedRide) "fit.gz" else fileName.substringAfterLast('.').lowercase()
        val name = fileName.dropLast(type.length + 1)
        val input = context.contentResolver.openInputStream(document) ?: throw InputException(Problem.FILE_UNREADABLE, "File cannot be read")
        input.use {
            when (type) {
                "fit" -> addRide(FitRide.parse(it.readRide()), name, settings)
                "fit.gz" -> addRide(FitRide.parse(GZIPInputStream(it).use { unpacked -> unpacked.readRide() }), name, settings)
                "zwo" -> addWorkout(ZwoParser.parse(it, name))
                "erg", "mrc" -> addWorkout(ErgParser.parse(it.bufferedReader().readText(), name, settings.ftpWatts))
                "gpx" -> addRoute(GpxParser.parse(it, name))
                else -> throw InputException(Problem.FILE_TYPE_UNSUPPORTED, "Unsupported file type: $fileName", fileName)
            }
        }
    }

    /** The name its provider tells, else the end of its address. */
    suspend fun nameOf(document: Uri): String? = withContext(Dispatchers.IO) {
        val columns = arrayOf(OpenableColumns.DISPLAY_NAME)
        val told = try {
            context.contentResolver.query(document, columns, null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
        } catch (e: RuntimeException) {
            null
        }
        told ?: document.lastPathSegment
    }

    /** Stops early, so that a huge file cannot exhaust the memory. */
    private fun InputStream.readRide(): ByteArray {
        val ride = ByteArrayOutputStream()
        val chunk = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val count = read(chunk)
            if (count < 0) return ride.toByteArray()
            requireInput(ride.size() + count <= LARGEST_RIDE_FILE, Problem.FIT_TOO_LARGE) { "The .fit file is too large" }
            ride.write(chunk, 0, count)
        }
    }

    private suspend fun addRide(ride: FitRide, title: String, settings: RiderSettings): Imported {
        val latestEnd = System.currentTimeMillis() + 1.days.inWholeMilliseconds
        requireInput(ride.endedAtMs <= latestEnd, Problem.RIDE_IN_FUTURE) { "The ride lies in the future" }
        val session = SessionEntity(
            title = title,
            startedAtMs = ride.startedAtMs,
            endedAtMs = ride.endedAtMs,
            ftpWatts = settings.ftpWatts,
            weightKg = settings.weightKg,
            imported = true,
        )
        val added = database.sessions().addUnlessPresent(session, ride.samples)
        return Imported.Ride(added.sessionId, added.isNew)
    }

    private suspend fun addWorkout(workout: Workout): Imported {
        val id = database.workouts().add(workout, System.currentTimeMillis())
        return Imported.Plan(HomeDestination.WorkoutPlan(id, workout))
    }

    private suspend fun addRoute(route: Route): Imported {
        val id = database.routes().add(route, System.currentTimeMillis())
        return Imported.Plan(HomeDestination.RoutePlan(id, route))
    }
}

private const val LARGEST_RIDE_FILE = 20 * 1024 * 1024
