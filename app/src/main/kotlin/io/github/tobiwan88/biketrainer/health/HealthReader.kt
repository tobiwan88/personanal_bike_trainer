package io.github.tobiwan88.biketrainer.health

import android.os.RemoteException
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import io.github.tobiwan88.biketrainer.domain.Activity
import io.github.tobiwan88.biketrainer.domain.HealthAccess
import io.github.tobiwan88.biketrainer.domain.HealthData
import io.github.tobiwan88.biketrainer.domain.RestingHeartRate
import io.github.tobiwan88.biketrainer.domain.TimeSpan
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlin.reflect.KClass
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds

/** The reading side of Health Connect. */
interface HealthRecords {
    suspend fun grantedPermissions(): Set<String>

    suspend fun <T : Record> read(type: KClass<T>, from: Instant, to: Instant): List<T>
}

private val HealthAccess.record: KClass<out Record>
    get() = when (this) {
        HealthAccess.EXERCISE -> ExerciseSessionRecord::class
        HealthAccess.SLEEP -> SleepSessionRecord::class
        HealthAccess.RESTING_HEART_RATE -> RestingHeartRateRecord::class
    }

val HealthAccess.permission: String get() = HealthPermission.getReadPermission(record)

/**
 * Turns what the rider allowed into [HealthData]. Whatever cannot be read, because access was taken
 * back or Health Connect fails, is missing from it.
 */
class HealthReader(private val records: HealthRecords, private val zone: ZoneId) {
    suspend fun allowed(): Set<HealthAccess> {
        val granted = orNull { records.grantedPermissions() }.orEmpty()
        return HealthAccess.entries.filter { it.permission in granted }.toSet()
    }

    suspend fun read(allowed: Set<HealthAccess>, now: Instant): HealthData {
        val today = now.atZone(zone).toLocalDate()
        return HealthData(
            activities = if (HealthAccess.EXERCISE in allowed) activities(today, now) else emptyList(),
            lastNightSleep = if (HealthAccess.SLEEP in allowed) lastNightSleep(today, now) else null,
            restingHeartRate = if (HealthAccess.RESTING_HEART_RATE in allowed) restingHeartRate(today, now) else null,
        )
    }

    private suspend fun activities(today: LocalDate, now: Instant): List<Activity> =
        records(ExerciseSessionRecord::class, today.minusDays(DAYS_READ - 1).start(), now).map {
            Activity(
                day = it.startTime.day(),
                span = TimeSpan(it.startTime.toEpochMilli(), it.endTime.toEpochMilli()),
                isRide = it.exerciseType in RIDES,
                isGentle = it.exerciseType in GENTLE,
            )
        }

    /** The sleep that ended between yesterday evening and today noon, counted once if two apps wrote it. */
    private suspend fun lastNightSleep(today: LocalDate, now: Instant): Duration? {
        val evening = today.minusDays(1).atTime(EVENING).atZone(zone).toInstant()
        val noon = today.atTime(LocalTime.NOON).atZone(zone).toInstant()
        val nights = records(SleepSessionRecord::class, today.minusDays(1).start(), now)
            .filter { it.endTime > evening && it.endTime <= noon }
            .sortedBy { it.startTime }
        var millis = 0L
        var countedUntil = 0L
        nights.forEach {
            millis += (it.endTime.toEpochMilli() - maxOf(it.startTime.toEpochMilli(), countedUntil)).coerceAtLeast(0)
            countedUntil = maxOf(countedUntil, it.endTime.toEpochMilli())
        }
        // Less than this means the night was not recorded, such as only a nap.
        return millis.milliseconds.takeIf { it >= SHORTEST_NIGHT }
    }

    /** Today's or yesterday's value against the median of the days before it. */
    private suspend fun restingHeartRate(today: LocalDate, now: Instant): RestingHeartRate? {
        val daily = records(RestingHeartRateRecord::class, today.minusDays(DAYS_READ - 1).start(), now)
            .groupBy { it.time.day() }
            .mapValues { (_, values) -> values.map { it.beatsPerMinute }.average().roundToInt() }
        val latest = daily.keys.maxOrNull()?.takeIf { it >= today.minusDays(1) } ?: return null
        val before = daily.filterKeys { it < latest }.values.sorted()
        if (before.size < DAYS_FOR_USUAL) return null
        val usual = (before[before.size / 2] + before[(before.size - 1) / 2]) / 2
        return RestingHeartRate(daily.getValue(latest), usual)
    }

    private suspend fun <T : Record> records(type: KClass<T>, from: Instant, to: Instant): List<T> =
        orNull { records.read(type, from, to) }.orEmpty()

    private suspend fun <T> orNull(read: suspend () -> T): T? = try {
        read()
    } catch (e: SecurityException) {
        null
    } catch (e: RemoteException) {
        null
    } catch (e: IOException) {
        null
    } catch (e: IllegalStateException) {
        null
    }

    private fun Instant.day(): LocalDate = atZone(zone).toLocalDate()

    private fun LocalDate.start(): Instant = atStartOfDay(zone).toInstant()

    private companion object {
        /** Health Connect gives an app 30 days back from when it was first allowed. */
        const val DAYS_READ = 30L
        const val DAYS_FOR_USUAL = 7
        val EVENING: LocalTime = LocalTime.of(18, 0)
        val SHORTEST_NIGHT = 2.hours

        val RIDES = setOf(
            ExerciseSessionRecord.EXERCISE_TYPE_BIKING,
            ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY,
        )
        val GENTLE = setOf(
            ExerciseSessionRecord.EXERCISE_TYPE_WALKING,
            ExerciseSessionRecord.EXERCISE_TYPE_YOGA,
            ExerciseSessionRecord.EXERCISE_TYPE_PILATES,
            ExerciseSessionRecord.EXERCISE_TYPE_STRETCHING,
            ExerciseSessionRecord.EXERCISE_TYPE_GUIDED_BREATHING,
        )
    }
}
