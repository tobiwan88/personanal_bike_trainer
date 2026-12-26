package io.github.tobiwan88.velopace.home

import android.content.Context
import android.content.res.Resources
import android.net.Uri
import android.provider.OpenableColumns
import io.github.tobiwan88.velopace.domain.InputException
import io.github.tobiwan88.velopace.domain.Problem
import io.github.tobiwan88.velopace.domain.RiderSettings
import io.github.tobiwan88.velopace.domain.Route
import io.github.tobiwan88.velopace.domain.Workout
import io.github.tobiwan88.velopace.domain.requireInput
import io.github.tobiwan88.velopace.fit.FitRide
import io.github.tobiwan88.velopace.route.GpxParser
import io.github.tobiwan88.velopace.storage.TrainingDatabase
import io.github.tobiwan88.velopace.storage.route.add
import io.github.tobiwan88.velopace.storage.session.SessionEntity
import io.github.tobiwan88.velopace.storage.workout.add
import io.github.tobiwan88.velopace.ui.R
import io.github.tobiwan88.velopace.workout.file.ErgParser
import io.github.tobiwan88.velopace.workout.file.ZwoParser
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.GZIPInputStream
import kotlin.time.Duration.Companion.days
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface Imported {
    /** A workout or route, shown by [destination] ready to ride. */
    data class Preparation(val destination: HomeDestination) : Imported

    /** [isNew] is false if the ride was already in the history. */
    data class Ride(val sessionId: Long, val isNew: Boolean) : Imported
}

/** How a batch of picked files went. [known] rides were already in the history. */
data class ImportSummary(val added: Int, val known: Int, val failed: List<String>)

fun ImportSummary.describe(resources: Resources): String = listOfNotNull(
    resources.getString(R.string.imported_count, added),
    resources.getString(R.string.known_count, known).takeIf { known > 0 },
    resources.getString(R.string.failed_count, failed.size, failed.firstOrNull()).takeIf { failed.isNotEmpty() },
).joinToString(", ")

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

    /** One bad file does not stop the others. */
    suspend fun importAll(documents: List<Uri>, settings: RiderSettings): ImportSummary {
        var added = 0
        var known = 0
        val failed = mutableListOf<String>()
        for (document in documents) {
            try {
                val imported = import(document, settings)
                if (imported is Imported.Ride && !imported.isNew) known++ else added++
            } catch (e: IOException) {
                failed += nameOf(document) ?: document.toString()
            } catch (e: IllegalArgumentException) {
                failed += nameOf(document) ?: document.toString()
            }
        }
        return ImportSummary(added, known, failed)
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

    suspend fun importRide(fit: ByteArray, title: String, settings: RiderSettings) =
        addRide(FitRide.parse(fit), title, settings)

    /** Whether a finished ride began about then, so that a source need not send it again. */
    suspend fun hasRide(startedAtMs: Long) = database.sessions().hasRideStartingAt(startedAtMs)

    private suspend fun addRide(ride: FitRide, title: String, settings: RiderSettings): Imported.Ride {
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
        return Imported.Preparation(HomeDestination.WorkoutPreparation(id, workout))
    }

    private suspend fun addRoute(route: Route): Imported {
        val id = database.routes().add(route, System.currentTimeMillis())
        return Imported.Preparation(HomeDestination.RoutePreparation(id, route))
    }
}

private const val LARGEST_RIDE_FILE = 20 * 1024 * 1024
