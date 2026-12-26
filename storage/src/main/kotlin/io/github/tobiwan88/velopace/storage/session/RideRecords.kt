package io.github.tobiwan88.velopace.storage.session

import io.github.tobiwan88.velopace.domain.FtpTest
import io.github.tobiwan88.velopace.domain.RideRecord
import io.github.tobiwan88.velopace.domain.WorkoutOutcome
import java.time.Instant
import java.time.ZoneId
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/** Finished real rides since [sinceMs] whose stats are computed. */
fun SessionDao.observeRecords(sinceMs: Long): Flow<List<RideRecord>> =
    combine(observeRecordRows(sinceMs), observeRecordEfforts(sinceMs)) { rides, efforts ->
        val bestWatts = efforts.groupBy { it.sessionId }
        rides.map { ride ->
            RideRecord(
                startedAtMs = ride.startedAtMs,
                day = Instant.ofEpochMilli(ride.startedAtMs).atZone(ZoneId.systemDefault()).toLocalDate(),
                title = ride.title,
                ridingTime = ride.ridingMs.milliseconds,
                bestWatts = bestWatts[ride.id].orEmpty().associate { it.seconds.seconds to it.watts },
                effort = ride.effort,
                ftpTest = ride.ftpTest?.takeIf { ride.ftpTestCompleted }?.let(FtpTest::valueOf),
                isImported = ride.imported,
                outcome = ride.outcome(),
            )
        }
    }.distinctUntilChanged()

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
