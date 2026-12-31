package io.github.tobiwan88.velopace.storage.session

import io.github.tobiwan88.velopace.domain.FtpTest
import io.github.tobiwan88.velopace.domain.RideEventType
import io.github.tobiwan88.velopace.domain.RideRecord
import io.github.tobiwan88.velopace.domain.RideSample
import io.github.tobiwan88.velopace.domain.RideStats
import io.github.tobiwan88.velopace.domain.WorkoutOutcome
import java.time.Instant
import java.time.ZoneId
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/** Finished real rides since [sinceMs] whose stats are computed. */
fun SessionDao.observeRecords(sinceMs: Long, testsSinceMs: Long = sinceMs): Flow<List<RideRecord>> =
    combine(observeRecordRows(sinceMs), observeRecordEfforts(sinceMs)) { rides, efforts ->
        val bestWatts = efforts.groupBy { it.sessionId }
        rides.map { ride ->
            val test = ride.ftpTest?.takeIf { ride.ftpTestCompleted }?.let(FtpTest::valueOf)
            val rideBestWatts = bestWatts[ride.id].orEmpty().associate { it.seconds.seconds to it.watts }
            RideRecord(
                startedAtMs = ride.startedAtMs,
                day = Instant.ofEpochMilli(ride.startedAtMs).atZone(ZoneId.systemDefault()).toLocalDate(),
                title = ride.title,
                ridingTime = ride.ridingMs.milliseconds,
                bestWatts = rideBestWatts,
                effort = ride.effort,
                difficulty = ride.difficulty,
                limiter = ride.limiter,
                ftpTest = test,
                isImported = ride.imported,
                outcome = ride.outcome(),
                trainingLoad = ride.trainingLoad,
                testBestWatts = if (test != null && ride.testEndedAtMs != null && ride.startedAtMs >= testsSinceMs) {
                    RideStats.bestWatts(testSamples(ride.id, ride.testEndedAtMs))
                } else {
                    rideBestWatts
                },
            )
        }
    }.distinctUntilChanged()

/** The samples of an FTP test that may estimate the FTP: all, or those until its effort ended. */
suspend fun SessionDao.testSamples(sessionId: Long, endedAtMs: Long? = null): List<RideSample> {
    val end = endedAtMs ?: events(sessionId).firstOrNull { it.type == RideEventType.TEST_EFFORT_ENDED }?.recordedAtMs
    val samples = recordedSamples(sessionId)
    return if (end == null) samples else samples.takeWhile { it.recordedAtMs <= end }
}

fun WorkoutOutcome.toEntity(sessionId: Long) = WorkoutOutcomeEntity(
    sessionId = sessionId,
    startIntensityPercent = startIntensityPercent,
    hardPlannedMs = hardPlanned.inWholeMilliseconds,
    hardRiddenMs = hardRidden.inWholeMilliseconds,
    hardErgOffMs = hardErgOff.inWholeMilliseconds,
    intensityDropPercent = intensityDropPercent,
)

private fun RecordRow.outcome(): WorkoutOutcome? {
    return WorkoutOutcome(
        startIntensityPercent = startIntensityPercent ?: return null,
        hardPlanned = hardPlannedMs?.milliseconds ?: return null,
        hardRidden = hardRiddenMs?.milliseconds ?: return null,
        hardErgOff = hardErgOffMs?.milliseconds ?: return null,
        intensityDropPercent = intensityDropPercent ?: return null,
    )
}
