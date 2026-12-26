package io.github.tobiwan88.biketrainer.fit

import io.github.tobiwan88.biketrainer.domain.Problem
import io.github.tobiwan88.biketrainer.domain.RideSample
import io.github.tobiwan88.biketrainer.domain.requireInput
import io.github.tobiwan88.biketrainer.fit.FitType.ENUM
import io.github.tobiwan88.biketrainer.fit.FitType.SINT16
import io.github.tobiwan88.biketrainer.fit.FitType.UINT16
import io.github.tobiwan88.biketrainer.fit.FitType.UINT32
import io.github.tobiwan88.biketrainer.fit.FitType.UINT8
import kotlin.math.roundToInt
import kotlin.math.roundToLong

object FitActivity {
    fun encode(samples: List<RideSample>, ftpWatts: Int, isVirtualRoute: Boolean): ByteArray {
        requireInput(samples.isNotEmpty(), Problem.NOTHING_TO_EXPORT) { "A ride without samples cannot be exported" }
        val records = samples.distinctBy { it.fitTimestamp }
        val start = records.first().fitTimestamp
        val end = records.last().fitTimestamp
        val writer = FitFileWriter()

        writer.write(
            FILE_ID,
            FitField(0, ENUM, FILE_TYPE_ACTIVITY),
            FitField(1, UINT16, MANUFACTURER_DEVELOPMENT),
            FitField(2, UINT16, 0),
            FitField(4, UINT32, start),
        )
        writer.writeTimerEvent(start, TIMER_START)
        records.forEachIndexed { index, record ->
            val previous = records.getOrNull(index - 1)
            if (previous != null && isPauseBetween(previous, record)) {
                writer.writeTimerEvent(previous.fitTimestamp, TIMER_STOP_ALL)
                writer.writeTimerEvent(record.fitTimestamp, TIMER_START)
            }
            writer.writeRecord(record)
        }
        writer.writeTimerEvent(end, TIMER_STOP_ALL)

        val summary = Summary(start, end, records)
        writer.write(LAP, FitField(254, UINT16, 0), *summary.lapFields())
        writer.write(SESSION, FitField(254, UINT16, 0), *summary.sessionFields(ftpWatts, isVirtualRoute))
        writer.write(
            ACTIVITY,
            FitField(253, UINT32, end),
            FitField(0, UINT32, summary.timerMs),
            FitField(1, UINT16, 1),
            FitField(2, ENUM, 0),
            FitField(3, ENUM, EVENT_ACTIVITY),
            FitField(4, ENUM, EVENT_STOP),
        )
        return writer.toByteArray()
    }

    private fun FitFileWriter.writeTimerEvent(timestamp: Long, type: Long) = write(
        EVENT,
        FitField(253, UINT32, timestamp),
        FitField(0, ENUM, EVENT_TIMER),
        FitField(1, ENUM, type),
    )

    private fun FitFileWriter.writeRecord(sample: RideSample) = write(
        RECORD,
        FitField(253, UINT32, sample.fitTimestamp),
        FitField(3, UINT8, sample.heartRateBpm?.toLong()),
        FitField(4, UINT8, sample.cadenceRpm?.roundToLong()),
        FitField(5, UINT32, sample.distanceMeters?.let { (it * 100).roundToLong() }),
        FitField(6, UINT16, sample.speedKph?.let { (it / 3.6 * 1000).roundToLong() }),
        FitField(7, UINT16, sample.powerWatts?.toLong()),
        FitField(9, SINT16, sample.gradePercent?.let { (it * 100).roundToLong() }),
    )

    private class Summary(private val start: Long, private val end: Long, records: List<RideSample>) {
        val timerMs = records.zipWithNext()
            .filterNot { (previous, next) -> isPauseBetween(previous, next) }
            .sumOf { (previous, next) -> next.fitTimestamp - previous.fitTimestamp } * 1000

        private val distanceCm = records.mapNotNull { it.distanceMeters }.maxOrNull()?.let { (it * 100).roundToLong() }
        private val power = records.mapNotNull { it.powerWatts }
        private val heartRate = records.mapNotNull { it.heartRateBpm }
        private val cadence = records.mapNotNull { it.cadenceRpm?.roundToInt() }

        fun lapFields() = timeFields() + arrayOf(
            FitField(19, UINT16, power.averageOrNull()),
            FitField(20, UINT16, power.maxOrNull()?.toLong()),
        )

        fun sessionFields(ftpWatts: Int, isVirtualRoute: Boolean) = timeFields() + arrayOf(
            FitField(5, ENUM, SPORT_CYCLING),
            FitField(6, ENUM, if (isVirtualRoute) SUB_SPORT_VIRTUAL else SUB_SPORT_INDOOR),
            FitField(16, UINT8, heartRate.averageOrNull()),
            FitField(17, UINT8, heartRate.maxOrNull()?.toLong()),
            FitField(18, UINT8, cadence.averageOrNull()),
            FitField(20, UINT16, power.averageOrNull()),
            FitField(21, UINT16, power.maxOrNull()?.toLong()),
            FitField(25, UINT16, 0),
            FitField(26, UINT16, 1),
            FitField(45, UINT16, ftpWatts.toLong()),
        )

        private fun timeFields() = arrayOf(
            FitField(253, UINT32, end),
            FitField(2, UINT32, start),
            FitField(7, UINT32, (end - start) * 1000),
            FitField(8, UINT32, timerMs),
            FitField(9, UINT32, distanceCm),
        )

        private fun List<Int>.averageOrNull(): Long? = if (isEmpty()) null else average().roundToLong()
    }

    private fun isPauseBetween(previous: RideSample, next: RideSample) =
        next.fitTimestamp - previous.fitTimestamp > PAUSE_GAP_SECONDS

    private val RideSample.fitTimestamp get() = recordedAtMs / 1000 - FIT_EPOCH_UNIX_SECONDS

    private const val PAUSE_GAP_SECONDS = 5

    private const val FILE_ID = 0
    private const val SESSION = 18
    private const val LAP = 19
    private const val RECORD = 20
    private const val EVENT = 21
    private const val ACTIVITY = 34

    private const val FILE_TYPE_ACTIVITY = 4L
    private const val MANUFACTURER_DEVELOPMENT = 255L
    private const val EVENT_TIMER = 0L
    private const val EVENT_ACTIVITY = 26L
    private const val TIMER_START = 0L
    private const val EVENT_STOP = 1L
    private const val TIMER_STOP_ALL = 4L
    private const val SPORT_CYCLING = 2L
    private const val SUB_SPORT_INDOOR = 6L
    private const val SUB_SPORT_VIRTUAL = 58L
}
