package io.github.tobiwan88.velopace.storage.session

import io.github.tobiwan88.velopace.domain.RideStats
import io.github.tobiwan88.velopace.domain.RideSummary
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Computes the stats of every finished ride that has none yet: just ended, imported, restored,
 * or from before stats were kept. Never returns.
 */
suspend fun SessionDao.keepStatsUpToDate() {
    observeUnsummarizedCount().collect { summarizeFinishedRides() }
}

suspend fun SessionDao.summarizeFinishedRides() {
    while (true) {
        val rides = unsummarized(RIDES_PER_TRANSACTION)
        if (rides.isEmpty()) return
        save(rides.map { summarize(it) })
    }
}

private suspend fun SessionDao.summarize(ride: UnsummarizedRide): Pair<RideStatsEntity, List<BestEffortEntity>> {
    val samples = recordedSamples(ride.id)
    return withContext(Dispatchers.Default) {
        val stats = RideStats.of(samples, ride.ftpWatts)
        val profile = ByteArray(stats.profile.size) { stats.profile[it].toByte() }
        val load = RideSummary.trainingLoad(samples, stats.ridingTime, ride.ftpWatts)
        RideStatsEntity(ride.id, stats.ridingTime.inWholeMilliseconds, stats.hardSeconds, profile, load) to
            stats.bestWatts.map { (window, watts) -> BestEffortEntity(ride.id, window.inWholeSeconds.toInt(), watts) }
    }
}

fun HistoryRow.profilePercents(): List<Int> = profile?.map { it.toInt() and 0xFF }.orEmpty()

fun SessionDao.observeBestWatts(): Flow<Map<Duration, Int>> = observeBestEfforts()
    .map { rows -> rows.associate { it.seconds.seconds to it.watts } }
    .distinctUntilChanged()

private const val RIDES_PER_TRANSACTION = 20
