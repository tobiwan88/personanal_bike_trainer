package io.github.tobiwan88.velopace.home

import android.net.Uri
import io.github.tobiwan88.velopace.VeloPaceApplication
import io.github.tobiwan88.velopace.device.DevicePreferences
import io.github.tobiwan88.velopace.domain.Condition
import io.github.tobiwan88.velopace.domain.RideEvent
import io.github.tobiwan88.velopace.domain.RideEventType
import io.github.tobiwan88.velopace.domain.RideSample
import io.github.tobiwan88.velopace.domain.RiderSettings
import io.github.tobiwan88.velopace.domain.Route
import io.github.tobiwan88.velopace.domain.RoutePoint
import io.github.tobiwan88.velopace.domain.StepTarget.FtpPercent
import io.github.tobiwan88.velopace.domain.Workout
import io.github.tobiwan88.velopace.domain.WorkoutStep
import io.github.tobiwan88.velopace.storage.route.add
import io.github.tobiwan88.velopace.storage.session.SessionEntity
import io.github.tobiwan88.velopace.storage.session.WorkoutOutcomeEntity
import io.github.tobiwan88.velopace.storage.session.record
import io.github.tobiwan88.velopace.storage.settings.CheckInEntity
import io.github.tobiwan88.velopace.storage.settings.saveSettings
import io.github.tobiwan88.velopace.storage.workout.add
import io.github.tobiwan88.velopace.ui.home.AnalysisRequest
import io.github.tobiwan88.velopace.ui.home.AnalysisSelection
import io.github.tobiwan88.velopace.ui.home.NearbyDevice
import io.github.tobiwan88.velopace.workout.FreeRide
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.util.zip.ZipFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AnalysisExportTest {
    private val app = RuntimeEnvironment.getApplication() as VeloPaceApplication
    private val database = app.database
    private val sessions = database.sessions()
    private val today = LocalDate.now()

    private class Archive(val files: Map<String, String>, val times: Set<Long>, val bytes: ByteArray) {
        val overview = JSONObject(files.getValue("rides.json"))
        val rides = overview.getJSONArray("rides").let { array -> List(array.length()) { array.getJSONObject(it) } }

        /** Everything a reader of the file gets to see. */
        val readable = files.keys.joinToString() + files.values.joinToString() + bytes.toString(Charsets.ISO_8859_1)
    }

    private fun export(selection: AnalysisSelection, includeHeartRate: Boolean = true): Archive {
        val file = File(app.cacheDir, "analysis.zip")
        runBlocking {
            exportAnalysis(sessions, app.contentResolver, AnalysisRequest(selection, includeHeartRate), "9.8.7", Uri.fromFile(file))
        }
        return ZipFile(file).use { zip ->
            val entries = zip.entries().toList()
            Archive(
                entries.associate { it.name to zip.getInputStream(it).readBytes().decodeToString() },
                entries.map { it.time }.toSet(),
                file.readBytes(),
            )
        }
    }

    private fun startOf(daysAgo: Long) =
        today.minusDays(daysAgo).atTime(17, 43, 21).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun sample(startMs: Long, second: Int) = RideSample(
        recordedAtMs = startMs + second * 1000,
        powerWatts = 210,
        targetPowerWatts = 220,
        cadenceRpm = 88.25,
        heartRateBpm = 157,
        speedKph = 31.46,
        distanceMeters = 12345.678 + second,
        gradePercent = 7.77,
    )

    private fun ride(
        session: SessionEntity,
        seconds: List<Int> = (1..40).toList(),
        change: (RideSample) -> RideSample = { it },
    ): Long = runBlocking {
        val id = sessions.insert(session)
        seconds.forEach { sessions.record(id, change(sample(session.startedAtMs, it))) }
        id
    }

    private fun session(daysAgo: Long, title: String = "Title-$daysAgo", endedAfter: Long? = 60) = SessionEntity(
        title = title,
        startedAtMs = startOf(daysAgo),
        endedAtMs = endedAfter?.let { startOf(daysAgo) + it * 1000 },
        ftpWatts = 250,
        weightKg = 83.7,
    )

    private fun happened(sessionId: Long, daysAgo: Long) = runBlocking {
        fun at(second: Int) = startOf(daysAgo) + second * 1000
        listOf(
            RideEvent(
                RideEventType.STEP_STARTED, at(0), Duration.ZERO,
                step = 1, targetStartPercent = 95.0, targetEndPercent = 95.0, intensityPercent = 100,
            ),
            RideEvent(RideEventType.STRAP_LOST, at(12), 11.seconds, reason = "Link lost with status 8"),
            RideEvent(RideEventType.STRAP_BACK, at(15), 14.seconds),
            RideEvent(RideEventType.TRAINER_LOST, at(20), 19.seconds, reason = "Control was lost"),
            RideEvent(RideEventType.NOT_ENDED_CLEANLY, at(40)),
        ).forEach { sessions.record(sessionId, it) }
    }

    private fun Archive.events(ride: Int): List<Map<String, Any>> {
        val events = rides[ride].getJSONArray("events")
        return List(events.length()) { index ->
            val event = events.getJSONObject(index)
            event.keys().asSequence().associateWith(event::get)
        }
    }

    private fun withoutDistance(sample: RideSample) = sample.copy(distanceMeters = null, gradePercent = null)

    /** One ride of each kind, with everything around it that must stay on the phone. */
    private fun rideEverything() = runBlocking {
        database.riderSettings().saveSettings(RiderSettings(ftpWatts = 250, weightKg = 83.7, birthYear = 1987, maxHeartRateBpm = 193))
        database.checkIns().save(CheckInEntity(today.toEpochDay(), Condition.ILL.name))
        DevicePreferences(app).trainer.remember(NearbyDevice("C4:12:9A:03:77:1E", "Secret Trainer 0412"))
        DevicePreferences(app).strap.remember(NearbyDevice("AA:BB:CC:DD:EE:FF", "Secret Strap"))
        val route = Route(
            "Secret Hill Street",
            listOf(RoutePoint(46.123456, 8.654321, 0.0, 1234.5), RoutePoint(46.133456, 8.664321, 1000.0, 1299.5)),
        )
        val routeId = database.routes().add(route, startOf(9))
        val workout = Workout("Secret Workout Name", listOf(WorkoutStep(5.minutes, FtpPercent(95.0))))
        val workoutId = database.workouts().add(workout, startOf(9))

        val recorded = session(5, workout.name).copy(workoutId = workoutId, effort = 7, appVersion = "1.2.3")
        val workoutRide = ride(recorded, change = ::withoutDistance)
        sessions.saveOutcome(WorkoutOutcomeEntity(workoutRide, 95, 300_000, 280_000, 20_000, 5))
        happened(workoutRide, 5)
        ride(session(4, route.name).copy(routeId = routeId))
        ride(session(3, FreeRide.TITLE).copy(simulated = true))
        ride(session(2, "FTP ramp test").copy(ftpTest = "RAMP"), change = ::withoutDistance)
        ride(session(1, "Morning-ride-in-Secretville").copy(imported = true))
        ride(session(0, "Recording now", endedAfter = null))
    }

    @Test
    fun `the file holds nothing that tells where, when in the day or who`() {
        rideEverything()

        val archive = export(AnalysisSelection.LastWeeks(4))

        val hidden = listOf(
            "Secret", "Title-", "Morning", "Free ride", "FTP ramp test", "Recording now",
            "46.12", "8.65", "46.13", "1234.5", "1299.5", "12345", "12346", "7.77",
            "17:43", startOf(5).toString().take(8), (startOf(5) / 1000).toString().take(7),
            "C4:12", "AA:BB", "0412", "83.7", "1987", "193", "ILL",
        )
        assertEquals(emptyList(), hidden.filter { it in archive.readable })
    }

    @Test
    fun `only the named fields and columns are written`() {
        rideEverything()

        val archive = export(AnalysisSelection.LastWeeks(4))

        val overview = setOf("schemaVersion", "appVersion", "heartRateIncluded", "rides")
        assertEquals(overview, archive.overview.keys().asSequence().toSet())
        assertEquals(3, archive.overview.getInt("schemaVersion"))
        assertEquals("9.8.7", archive.overview.getString("appVersion"))
        val fields = setOf(
            "id", "date", "type", "durationSeconds", "ftpWatts", "keyFigures", "workoutOutcome", "effort",
            "ftpTest", "ftpTestCompleted", "imported", "simulated", "appVersion", "events", "samples",
        )
        val figures = setOf(
            "averagePowerWatts", "weightedPowerWatts", "maxPowerWatts", "workKilojoules", "trainingLoad",
            "averageCadenceRpm", "averageHeartRateBpm", "maxHeartRateBpm",
        )
        archive.rides.forEach {
            assertEquals(fields, it.keys().asSequence().toSet())
            assertEquals(figures, it.getJSONObject("keyFigures").keys().asSequence().toSet())
        }
        assertEquals(
            setOf(
                "startIntensityPercent", "hardPlannedSeconds", "hardRiddenSeconds", "hardErgOffSeconds",
                "intensityDropPercent",
            ),
            archive.rides.first().getJSONObject("workoutOutcome").keys().asSequence().toSet(),
        )
        assertEquals((1..5).map { "ride-$it.csv" }.toSet() + "rides.json", archive.files.keys)
        assertEquals(1, archive.times.size)
        assertEquals(
            "second,power_watts,target_power_watts,cadence_rpm,heart_rate_bpm,speed_kph\n1,210,220,88.3,157,31.5",
            archive.files.getValue("ride-1.csv").lineSequence().take(2).joinToString("\n"),
        )
    }

    @Test
    fun `each ride says what kind it was and how it went`() {
        rideEverything()

        val rides = export(AnalysisSelection.LastWeeks(4)).rides

        assertEquals(listOf("workout", "route", "free_ride", "ftp_test", "imported"), rides.map { it.getString("type") })
        assertEquals((1..5).toList(), rides.map { it.getInt("id") })
        assertEquals((5L downTo 1L).map { today.minusDays(it).toString() }, rides.map { it.getString("date") })
        assertEquals(listOf(false, false, true, false, false), rides.map { it.getBoolean("simulated") })
        assertEquals(listOf(false, false, false, false, true), rides.map { it.getBoolean("imported") })
        val workout = rides.first()
        assertEquals(39, workout.getInt("durationSeconds"))
        assertEquals(250, workout.getInt("ftpWatts"))
        assertEquals(7, workout.getInt("effort"))
        assertEquals("1.2.3", workout.getString("appVersion"))
        assertTrue(rides[1].isNull("appVersion"))
        assertEquals(0, rides[1].getJSONArray("events").length())
        assertEquals(280, workout.getJSONObject("workoutOutcome").getInt("hardRiddenSeconds"))
        assertEquals(210, workout.getJSONObject("keyFigures").getInt("averagePowerWatts"))
        assertTrue(rides[1].isNull("workoutOutcome"))
        assertTrue(rides[1].isNull("effort"))
        assertEquals("ramp", rides[3].getString("ftpTest"))
        assertEquals(false, rides[3].getBoolean("ftpTestCompleted"))
        assertTrue(rides[0].isNull("ftpTestCompleted"))
        assertTrue(rides[0].isNull("ftpTest"))
    }

    @Test
    fun `events are placed in the ride and hold only what applies to them`() {
        rideEverything()

        val events = export(AnalysisSelection.LastWeeks(4)).events(ride = 0)

        assertEquals(
            listOf("step_started", "strap_lost", "strap_back", "trainer_lost", "not_ended_cleanly"),
            events.map { it["type"] },
        )
        assertEquals(
            setOf(
                "second", "riddenSeconds", "type", "step", "targetStartPercent", "targetEndPercent",
                "intensityPercent",
            ),
            events[0].keys,
        )
        assertEquals(setOf("second", "riddenSeconds", "type", "reason"), events[3].keys)
        assertEquals("20", events[3]["second"].toString())
        assertEquals("19", events[3]["riddenSeconds"].toString())
        assertEquals("Control was lost", events[3]["reason"])
        assertEquals(JSONObject.NULL, events[4]["riddenSeconds"])
    }

    @Test
    fun `a ride whose route was deleted still counts as a route ride`() {
        val id = ride(session(1))

        assertEquals("route", export(AnalysisSelection.OneRide(id)).rides.single().getString("type"))
    }

    @Test
    fun `without heart rate the file holds none`() {
        rideEverything()

        val archive = export(AnalysisSelection.LastWeeks(4), includeHeartRate = false)

        assertFalse(archive.overview.getBoolean("heartRateIncluded"))
        val written = archive.files.values.joinToString().replace("heartRateIncluded", "")
        assertFalse("157" in written)
        assertFalse(written.contains("heart", ignoreCase = true))
        assertFalse(written.contains("strap", ignoreCase = true))
        assertEquals(
            listOf("step_started", "trainer_lost", "not_ended_cleanly"),
            archive.events(ride = 0).map { it["type"] },
        )
        assertEquals(
            "second,power_watts,target_power_watts,cadence_rpm,speed_kph\n1,210,220,88.3,31.5",
            archive.files.getValue("ride-1.csv").lineSequence().take(2).joinToString("\n"),
        )
    }

    @Test
    fun `pauses leave gaps in the seconds and unmeasured values stay empty`() {
        val id = ride(session(1), seconds = listOf(3, 4, 90)) {
            RideSample(it.recordedAtMs, powerWatts = 100.takeIf { _ -> it.recordedAtMs == startOf(1) + 3000 })
        }

        val csv = export(AnalysisSelection.OneRide(id)).files.getValue("ride-1.csv")

        assertEquals(listOf("3,100,,,,", "4,,,,,", "90,,,,,"), csv.trim().lines().drop(1))
    }

    @Test
    fun `the chosen span decides which rides go in`() {
        val ids = listOf(0L, 27, 28, 83, 84).associateWith { ride(session(it)) }

        fun dates(selection: AnalysisSelection) = export(selection).rides.map { it.getString("date") }
        fun daysAgo(vararg days: Long) = days.map { today.minusDays(it).toString() }

        assertEquals(daysAgo(27, 0), dates(AnalysisSelection.LastWeeks(4)))
        assertEquals(daysAgo(83, 28, 27, 0), dates(AnalysisSelection.LastWeeks(12)))
        assertEquals(daysAgo(84), dates(AnalysisSelection.OneRide(ids.getValue(84))))
    }
}
