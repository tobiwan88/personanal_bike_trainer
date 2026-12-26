package io.github.tobiwan88.biketrainer.fit

import io.github.tobiwan88.biketrainer.domain.Problem
import io.github.tobiwan88.biketrainer.domain.RideSample

/** A recorded ride read from a FIT activity file. [samples] are one second apart while riding. */
data class FitRide(val samples: List<RideSample>) {
    val startedAtMs: Long get() = samples.first().recordedAtMs
    val endedAtMs: Long get() = samples.last().recordedAtMs

    companion object {
        fun parse(bytes: ByteArray): FitRide {
            val activity = ActivityMessages()
            FitMessageReader(bytes).forEachMessage(activity::add)
            return FitRide(activity.samples())
        }
    }
}

private class Session(val sport: Long?, val times: LongRange?) {
    val isCycling get() = sport == null || sport in CYCLING_SPORTS
}

private class ActivityMessages {
    private val records = sortedMapOf<Long, RideSample>()
    private val timerStops = sortedSetOf<Long>()
    private val sessions = mutableListOf<Session>()

    fun add(message: FitMessage) {
        when (message.globalNumber) {
            FILE_ID -> message[FILE_TYPE]?.let {
                if (it != FILE_TYPE_ACTIVITY) throw FitException(Problem.FIT_NOT_AN_ACTIVITY, "The .fit file is not a recorded ride")
            }
            RECORD -> message.timestamp?.takeIf { it >= FIRST_ABSOLUTE_TIMESTAMP }?.let { add(it, message) }
            EVENT -> if (message[EVENT_TYPE_OF] == EVENT_TIMER && message[EVENT_ACTION] in TIMER_STOPS) {
                message.timestamp?.let(::addTimerStop)
            }
            SESSION -> {
                if (sessions.size == MAX_SESSIONS) throw FitException(Problem.FIT_TOO_MANY_SESSIONS, "The .fit file holds too many sessions")
                sessions += session(message)
            }
        }
    }

    private fun addTimerStop(timestamp: Long) {
        timerStops += timestamp
        if (timerStops.size > MAX_TIMER_STOPS) throw FitException(Problem.FIT_TOO_MANY_PAUSES, "The .fit file holds too many pauses")
    }

    /** Some devices split one second over several record messages. */
    private fun add(timestamp: Long, record: FitMessage) {
        val before = records[timestamp]
        if (before == null && records.size == MAX_SECONDS) throw FitException(Problem.FIT_TOO_LONG, "The .fit file is too long for one ride")
        records[timestamp] = RideSample(
            recordedAtMs = (timestamp + FIT_EPOCH_UNIX_SECONDS) * 1000,
            powerWatts = record[POWER]?.toInt() ?: before?.powerWatts,
            cadenceRpm = record[CADENCE]?.let { it + (record[FRACTIONAL_CADENCE] ?: 0) / 128.0 } ?: before?.cadenceRpm,
            heartRateBpm = record[HEART_RATE]?.toInt() ?: before?.heartRateBpm,
            speedKph = (record[ENHANCED_SPEED] ?: record[SPEED])?.let { it / 1000.0 * 3.6 } ?: before?.speedKph,
            distanceMeters = record[DISTANCE]?.let { it / 100.0 } ?: before?.distanceMeters,
            gradePercent = record[GRADE]?.let { it / 100.0 } ?: before?.gradePercent,
        )
    }

    private fun session(message: FitMessage): Session {
        val start = message[START_TIME]
        // A multisport file may stamp every session with the time it was saved.
        val elapsedMs = message[TOTAL_ELAPSED_TIME]
        val end = if (start != null && elapsedMs != null) start + (elapsedMs + 999) / 1000 else message.timestamp
        return Session(message[SPORT], if (start != null && end != null) start..end else null)
    }

    fun samples(): List<RideSample> {
        val rides = sessions.filter { it.isCycling }
        if (sessions.isNotEmpty() && rides.isEmpty()) throw FitException(Problem.FIT_NOT_A_BIKE_RIDE, "The .fit file is not a bike ride")
        // A multisport file also holds records of the other sports.
        if (rides.size < sessions.size) {
            records.keys.removeAll { timestamp -> rides.none { it.times?.contains(timestamp) == true } }
        }
        if (records.size < 2) throw FitException(Problem.FIT_NO_DATA, "The .fit file holds no ride data")
        if (records.lastKey() - records.firstKey() > MAX_SECONDS) throw FitException(Problem.FIT_IMPOSSIBLE_TIMES, "The .fit file has impossible times")
        return everySecond()
    }

    /** Devices may record less than once a second; the values then hold until the next record. */
    private fun everySecond(): List<RideSample> {
        val recorded = records.entries.toList()
        return recorded.zipWithNext().flatMap { (current, next) ->
            val gap = next.key - current.key
            val isPause = gap > LONGEST_RECORDING_GAP || timerStops.subSet(current.key, next.key).isNotEmpty()
            val seconds = if (isPause) 1 else gap
            List(seconds.toInt()) { current.value.copy(recordedAtMs = current.value.recordedAtMs + it * 1000) }
        } + recorded.last().value
    }
}

private const val FILE_ID = 0
private const val SESSION = 18
private const val RECORD = 20
private const val EVENT = 21

private const val FILE_TYPE = 0
private const val FILE_TYPE_ACTIVITY = 4L

private const val HEART_RATE = 3
private const val CADENCE = 4
private const val DISTANCE = 5
private const val SPEED = 6
private const val POWER = 7
private const val GRADE = 9
private const val FRACTIONAL_CADENCE = 53
private const val ENHANCED_SPEED = 73

private const val START_TIME = 2
private const val SPORT = 5
private const val TOTAL_ELAPSED_TIME = 7

private const val EVENT_TYPE_OF = 0
private const val EVENT_ACTION = 1
private const val EVENT_TIMER = 0L
private val TIMER_STOPS = setOf(1L, 4L)

/** Generic, cycling and e-biking. */
private val CYCLING_SPORTS = setOf(0L, 2L, 21L)

/** Lower values count seconds since the device was switched on. */
private const val FIRST_ABSOLUTE_TIMESTAMP = 0x10000000L
private const val LONGEST_RECORDING_GAP = 30L
private const val MAX_SECONDS = 7 * 24 * 60 * 60
private const val MAX_SESSIONS = 1_000
private const val MAX_TIMER_STOPS = 10_000
