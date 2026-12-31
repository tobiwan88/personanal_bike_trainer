package io.github.tobiwan88.velopace.training

import io.github.tobiwan88.velopace.domain.LOAD_HISTORY_DAYS
import io.github.tobiwan88.velopace.domain.TrainingInsights
import io.github.tobiwan88.velopace.domain.TrainingWeek
import io.github.tobiwan88.velopace.storage.TrainingDatabase
import io.github.tobiwan88.velopace.storage.session.observeBestWatts
import io.github.tobiwan88.velopace.storage.session.observeRecords
import io.github.tobiwan88.velopace.storage.settings.observeFtpHistory
import io.github.tobiwan88.velopace.ui.progress.ProgressContent
import java.time.LocalDate
import java.time.ZoneId
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn

/** What the progress screen shows: the last weeks up to the day, the best efforts and the FTP over time. */
@OptIn(ExperimentalCoroutinesApi::class)
fun TrainingDatabase.observeProgress(days: Flow<LocalDate>): Flow<ProgressContent> = days.flatMapLatest { day ->
    val start = day.minusDays(LOAD_HISTORY_DAYS).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    combine(
        sessions().observeRidingTimes(),
        sessions().observeBestWatts(),
        riderSettings().observeFtpHistory(),
        sessions().observeRecords(start, testsSinceMs = Long.MAX_VALUE),
    ) { rides, bestWatts, ftpChanges, records ->
        val times = rides.map { dayOf(it.startedAtMs) to it.ridingMs.milliseconds }
        ProgressContent(
            TrainingWeek.upTo(day, times, atLeast = WEEKS_A_YEAR),
            bestWatts,
            ftpChanges,
            TrainingInsights.of(records, day),
        )
    }
}.flowOn(Dispatchers.Default)

private const val WEEKS_A_YEAR = 52
