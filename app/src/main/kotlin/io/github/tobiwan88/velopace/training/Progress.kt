package io.github.tobiwan88.velopace.training

import io.github.tobiwan88.velopace.domain.TrainingWeek
import io.github.tobiwan88.velopace.storage.TrainingDatabase
import io.github.tobiwan88.velopace.storage.session.observeBestWatts
import io.github.tobiwan88.velopace.storage.settings.observeFtpHistory
import io.github.tobiwan88.velopace.ui.progress.ProgressContent
import java.time.LocalDate
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn

/** What the progress screen shows: the last weeks up to the day, the best efforts and the FTP over time. */
fun TrainingDatabase.observeProgress(days: Flow<LocalDate>): Flow<ProgressContent> = combine(
    sessions().observeRidingTimes(),
    sessions().observeBestWatts(),
    riderSettings().observeFtpHistory(),
    days,
) { rides, bestWatts, ftpChanges, day ->
    val times = rides.map { dayOf(it.startedAtMs) to it.ridingMs.milliseconds }
    ProgressContent(TrainingWeek.upTo(day, times, atLeast = WEEKS_A_YEAR), bestWatts, ftpChanges)
}.flowOn(Dispatchers.Default)

private const val WEEKS_A_YEAR = 52
