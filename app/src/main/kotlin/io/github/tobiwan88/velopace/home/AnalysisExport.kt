package io.github.tobiwan88.velopace.home

import android.content.ContentResolver
import android.net.Uri
import io.github.tobiwan88.velopace.domain.FtpTest
import io.github.tobiwan88.velopace.domain.InputException
import io.github.tobiwan88.velopace.domain.Problem
import io.github.tobiwan88.velopace.domain.RideEvent
import io.github.tobiwan88.velopace.domain.RideSample
import io.github.tobiwan88.velopace.domain.RideSummary
import io.github.tobiwan88.velopace.domain.isInLastWeeks
import io.github.tobiwan88.velopace.storage.session.SessionDao
import io.github.tobiwan88.velopace.storage.session.SessionEntity
import io.github.tobiwan88.velopace.storage.session.WorkoutOutcomeEntity
import io.github.tobiwan88.velopace.storage.session.recordedEvents
import io.github.tobiwan88.velopace.storage.session.recordedSamples
import io.github.tobiwan88.velopace.training.dayOf
import io.github.tobiwan88.velopace.ui.home.AnalysisRequest
import io.github.tobiwan88.velopace.ui.home.AnalysisSelection
import io.github.tobiwan88.velopace.workout.FreeRide
import java.io.OutputStream
import java.time.LocalDate
import java.util.GregorianCalendar
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Writes the chosen rides into the ZIP [document] the rider picked, for an analysis outside the app.
 *
 * The file may be handed to anyone, so only what is listed here goes in: never a place, distance, grade,
 * name, time of day, device or body data. Raise [SCHEMA_VERSION] when the meaning of a field changes.
 *
 * `rides.json`: `schemaVersion`, `appVersion` of the app that wrote this file, `heartRateIncluded` and
 * `rides`, oldest first, each with
 * - `id`: counts from 1 within this file
 * - `date`: ISO 8601, in the phone's time zone
 * - `type`: `workout`, `ftp_test`, `route`, `free_ride` or `imported`
 * - `durationSeconds`: riding time without pauses
 * - `ftpWatts`: the rider's FTP when the ride was recorded or imported
 * - `keyFigures`: average, weighted and maximum power, work, training load, average cadence, and with heart
 *   rate its average and maximum
 * - `workoutOutcome`: how the hard parts of a workout went, or null. Its ridden time is with the target held
 *   by ERG or, on a trainer that cannot, met by the rider
 * - `effort`: the rider's rating from 1 to 10, or null
 * - `ftpTest`: `ramp`, `twenty_minutes` or null
 * - `ftpTestCompleted`: whether the test was ridden as an estimate needs it, or null if the ride was no test
 * - `imported`, `simulated`: read from a file, or ridden on the simulated trainer
 * - `appVersion`: of the app that recorded the ride, null for imported rides and older ones, which have
 *   no events either
 * - `events`: what happened, in order. Each has `second` as in the CSV, `riddenSeconds` (riding time, null
 *   if unknown) and `type`, one of [RideEventType][io.github.tobiwan88.velopace.domain.RideEventType] in
 *   lower case. Where it applies also `reason` (of a lost link the app's own error text, of a pause `rider`
 *   or `link_lost`), `step` from 1, `targetStartPercent` and `targetEndPercent` of FTP (absent in a free
 *   ride step) and `intensityPercent`. Without heart rate, what happened to the strap is left out.
 * - `samples`: name of the ride's CSV file
 *
 * The CSV has one row per recorded second. `second` counts from the start of the ride, so pauses leave
 * gaps. A value nothing measured is empty.
 */
suspend fun exportAnalysis(
    sessions: SessionDao,
    files: ContentResolver,
    request: AnalysisRequest,
    appVersion: String,
    document: Uri,
) = withContext(Dispatchers.IO) {
    val rides = sessions.chosen(request.selection)
    val output = files.openOutputStream(document, "wt")
        ?: throw InputException(Problem.FILE_UNWRITABLE, "File cannot be written")
    ZipOutputStream(output).use { zip ->
        val entries = JSONArray()
        rides.forEachIndexed { index, ride ->
            val id = index + 1
            val samples = sessions.recordedSamples(ride.id)
            val csvName = "ride-$id.csv"
            zip.add(csvName) { writeCsv(samples, ride.startedAtMs, request.includeHeartRate) }
            val outcome = sessions.outcome(ride.id)
            val events = sessions.recordedEvents(ride.id)
                .filter { request.includeHeartRate || !it.type.isAboutHeartRate }
            entries.put(
                describe(id, ride, samples, outcome, request.includeHeartRate)
                    .put("events", JSONArray(events.map { describe(it, ride.startedAtMs) }))
                    .put("samples", csvName),
            )
        }
        val overview = JSONObject()
            .put("schemaVersion", SCHEMA_VERSION)
            .put("appVersion", appVersion)
            .put("heartRateIncluded", request.includeHeartRate)
            .put("rides", entries)
        zip.add("rides.json") { write(overview.toString(2).toByteArray()) }
    }
}

private const val SCHEMA_VERSION = 3

private suspend fun SessionDao.chosen(selection: AnalysisSelection): List<SessionEntity> {
    val today = LocalDate.now()
    return finished().filter {
        when (selection) {
            is AnalysisSelection.OneRide -> it.id == selection.id
            is AnalysisSelection.LastWeeks -> dayOf(it.startedAtMs).isInLastWeeks(selection.weeks, today)
        }
    }
}

private fun describe(
    id: Int,
    ride: SessionEntity,
    samples: List<RideSample>,
    outcome: WorkoutOutcomeEntity?,
    includeHeartRate: Boolean,
): JSONObject {
    val summary = RideSummary.of(samples)
    val keyFigures = JSONObject()
        .putOrNull("averagePowerWatts", summary.averagePowerWatts)
        .putOrNull("weightedPowerWatts", summary.weightedPowerWatts)
        .putOrNull("maxPowerWatts", summary.maxPowerWatts)
        .putOrNull("workKilojoules", summary.workKilojoules)
        .putOrNull("trainingLoad", summary.trainingLoad(ride.ftpWatts))
        .putOrNull("averageCadenceRpm", summary.averageCadenceRpm)
    if (includeHeartRate) {
        keyFigures
            .putOrNull("averageHeartRateBpm", summary.averageHeartRateBpm)
            .putOrNull("maxHeartRateBpm", summary.maxHeartRateBpm)
    }
    return JSONObject()
        .put("id", id)
        .put("date", dayOf(ride.startedAtMs).toString())
        .put("type", typeOf(ride, samples))
        .put("durationSeconds", summary.ridingTime.inWholeSeconds)
        .put("ftpWatts", ride.ftpWatts)
        .put("keyFigures", keyFigures)
        .putOrNull("workoutOutcome", outcome?.let(::describe))
        .putOrNull("effort", ride.effort)
        .putOrNull("ftpTest", ride.ftpTest?.let { FtpTest.valueOf(it).name.lowercase() })
        .putOrNull("ftpTestCompleted", ride.ftpTest?.let { ride.ftpTestCompleted })
        .put("imported", ride.imported)
        .put("simulated", ride.simulated)
        .putOrNull("appVersion", ride.appVersion)
}

/** Putting a null leaves the field out. */
private fun describe(event: RideEvent, startedAtMs: Long) = JSONObject()
    .put("second", (event.recordedAtMs - startedAtMs).milliseconds.inWholeSeconds)
    .putOrNull("riddenSeconds", event.ridden?.inWholeSeconds)
    .put("type", event.type.name.lowercase())
    .put("reason", event.reason)
    .put("step", event.step)
    .put("targetStartPercent", event.targetStartPercent)
    .put("targetEndPercent", event.targetEndPercent)
    .put("intensityPercent", event.intensityPercent)

private fun describe(outcome: WorkoutOutcomeEntity) = JSONObject()
    .put("startIntensityPercent", outcome.startIntensityPercent)
    .put("hardPlannedSeconds", outcome.hardPlannedMs.milliseconds.inWholeSeconds)
    .put("hardRiddenSeconds", outcome.hardRiddenMs.milliseconds.inWholeSeconds)
    .put("hardErgOffSeconds", outcome.hardErgOffMs.milliseconds.inWholeSeconds)
    .put("intensityDropPercent", outcome.intensityDropPercent)

/** The title only tells a free ride apart and stays here. Only routes and free rides record a distance. */
private fun typeOf(ride: SessionEntity, samples: List<RideSample>): String = when {
    ride.imported -> "imported"
    ride.ftpTest != null -> "ftp_test"
    ride.routeId == null && samples.none { it.distanceMeters != null } -> "workout"
    ride.routeId == null && ride.title == FreeRide.TITLE -> "free_ride"
    else -> "route"
}

private fun OutputStream.writeCsv(samples: List<RideSample>, startedAtMs: Long, includeHeartRate: Boolean) {
    val columns = buildList<Pair<String, (RideSample) -> Any?>> {
        add("second" to { (it.recordedAtMs - startedAtMs).milliseconds.inWholeSeconds })
        add("power_watts" to { it.powerWatts })
        add("target_power_watts" to { it.targetPowerWatts })
        add("cadence_rpm" to { it.cadenceRpm?.toOneDecimal() })
        if (includeHeartRate) add("heart_rate_bpm" to { it.heartRateBpm })
        add("speed_kph" to { it.speedKph?.toOneDecimal() })
    }
    val writer = bufferedWriter()
    writer.appendLine(columns.joinToString(",") { it.first })
    samples.forEach { sample ->
        writer.appendLine(columns.joinToString(",") { it.second(sample)?.toString().orEmpty() })
    }
    writer.flush()
}

/** With a decimal point in every language. */
private fun Double.toOneDecimal(): Double = (this * 10).roundToInt() / 10.0

/** Entries carry a fixed time, so that the file does not tell when in the day it was written. */
private inline fun ZipOutputStream.add(name: String, write: OutputStream.() -> Unit) {
    putNextEntry(ZipEntry(name).apply { time = GregorianCalendar(1980, 0, 1).timeInMillis })
    write()
    closeEntry()
}

private fun JSONObject.putOrNull(name: String, value: Any?): JSONObject = put(name, value ?: JSONObject.NULL)
