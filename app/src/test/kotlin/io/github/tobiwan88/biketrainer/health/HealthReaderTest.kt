package io.github.tobiwan88.biketrainer.health

import android.content.Context
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.metadata.Metadata
import io.github.tobiwan88.biketrainer.domain.HealthAccess
import io.github.tobiwan88.biketrainer.domain.HealthData
import io.github.tobiwan88.biketrainer.domain.RestingHeartRate
import io.github.tobiwan88.biketrainer.ui.home.HealthAvailability
import java.io.IOException
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlin.reflect.KClass
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private fun at(day: Int, hour: Int, minute: Int = 0): Instant =
    LocalDateTime.of(2025, 1, day, hour, minute).toInstant(ZoneOffset.UTC)

private val NOW = at(20, 14)

private class FakeRecords(
    var records: List<Record> = emptyList(),
    var granted: Set<String> = HealthConnect.PERMISSIONS,
    var failure: Throwable? = null,
) : HealthRecords {
    val read = mutableListOf<KClass<*>>()

    override suspend fun grantedPermissions() = granted

    override suspend fun <T : Record> read(type: KClass<T>, from: Instant, to: Instant): List<T> {
        failure?.let { throw it }
        read += type
        return records.filterIsInstance(type.java)
    }
}

private fun exercise(start: Instant, minutes: Long, type: Int) = ExerciseSessionRecord(
    startTime = start,
    startZoneOffset = null,
    endTime = start.plusSeconds(minutes * 60),
    endZoneOffset = null,
    exerciseType = type,
    metadata = Metadata.manualEntry(),
)

private fun sleep(start: Instant, end: Instant) =
    SleepSessionRecord(start, null, end, null, metadata = Metadata.manualEntry())

private fun heartRate(day: Int, bpm: Long) =
    RestingHeartRateRecord(time = at(day, 7), zoneOffset = null, beatsPerMinute = bpm, metadata = Metadata.manualEntry())

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HealthReaderTest {
    private val records = FakeRecords()

    private suspend fun read(vararg found: Record): HealthData {
        records.records = found.toList()
        val reader = HealthReader(records, ZoneOffset.UTC)
        return reader.read(reader.allowed(), NOW)
    }

    @Test
    fun `exercise is told apart into rides and gentle activities`() = runTest {
        val data = read(
            exercise(at(19, 9), 90, ExerciseSessionRecord.EXERCISE_TYPE_BIKING),
            exercise(at(18, 9), 40, ExerciseSessionRecord.EXERCISE_TYPE_WALKING),
            exercise(at(17, 9), 50, ExerciseSessionRecord.EXERCISE_TYPE_RUNNING),
        )

        assertEquals(listOf(19, 18, 17), data.activities.map { it.day.dayOfMonth })
        assertEquals(listOf(true, false, false), data.activities.map { it.isRide })
        assertEquals(listOf(false, true, false), data.activities.map { it.isGentle })
        assertEquals(90 * 60_000, data.activities.first().millis)
    }

    @Test
    fun `last night is added up once, without yesterday's nap`() = runTest {
        val data = read(
            sleep(at(19, 13), at(19, 14)),
            sleep(at(19, 23), at(20, 3)),
            sleep(at(20, 2), at(20, 4)),
            sleep(at(20, 4, 30), at(20, 5)),
        )

        assertEquals(5.hours + 30.minutes, data.lastNightSleep)
    }

    @Test
    fun `a night that was not recorded is no short night`() = runTest {
        assertNull(read(sleep(at(19, 20), at(19, 20, 40))).lastNightSleep)
    }

    @Test
    fun `resting heart rate is compared with the median of a week or more`() = runTest {
        val before = (1..9).map { heartRate(it, if (it == 1) 90 else 50) }.toTypedArray()

        assertEquals(RestingHeartRate(58, 50), read(*before, heartRate(20, 58)).restingHeartRate)
        assertNull(read(*before.take(6).toTypedArray(), heartRate(20, 58)).restingHeartRate)
        assertNull(read(*before).restingHeartRate)
    }

    @Test
    fun `a night slept past noon counts`() = runTest {
        assertEquals(8.hours, read(sleep(at(20, 5), at(20, 13))).lastNightSleep)
        assertNull(read(sleep(at(20, 12), at(20, 15))).lastNightSleep)
    }

    @Test
    fun `only what is allowed is read`() = runTest {
        records.granted = setOf(HealthAccess.SLEEP.permission)

        read()

        assertEquals(listOf<KClass<*>>(SleepSessionRecord::class), records.read)
    }

    @Test
    fun `access taken back or a failing Health Connect only leaves the data out`() = runTest {
        listOf(
            SecurityException(),
            IOException(),
            IllegalStateException(),
            // A zero-length session another app wrote.
            IllegalArgumentException(),
            UnsupportedOperationException(),
        ).forEach {
            records.failure = it
            assertEquals(HealthData(), read())
        }
    }

    @Test
    fun `a cancelled read stays cancelled`() = runTest {
        records.failure = CancellationException()

        assertFailsWith<CancellationException> { read() }
    }

    private fun healthConnect(availability: HealthAvailability = HealthAvailability.AVAILABLE, onContact: () -> Unit = {}) =
        HealthConnect(
            RuntimeEnvironment.getApplication().getSharedPreferences("test", Context.MODE_PRIVATE),
            availability = { availability },
            records = {
                onContact()
                records
            },
            now = { NOW },
            zone = { ZoneOffset.UTC },
        )

    @Test
    fun `it is off until turned on, and then not contacted at all`() = runTest {
        var contacts = 0
        val healthConnect = healthConnect { contacts++ }

        assertNull(healthConnect.read().data)
        assertEquals(0, contacts)

        healthConnect.isOn = true
        assertEquals(HealthData(), healthConnect.read().data)
        assertEquals(HealthAccess.entries.toSet(), healthConnect.read().setting.allowed)
    }

    @Test
    fun `without access or without Health Connect there is no data`() = runTest {
        records.granted = emptySet()
        assertNull(healthConnect().also { it.isOn = true }.read().data)

        val missing = healthConnect(HealthAvailability.UNSUPPORTED) { error("must not be contacted") }
        assertNull(missing.read().data)
        assertEquals(emptySet(), missing.allowed())
    }
}
