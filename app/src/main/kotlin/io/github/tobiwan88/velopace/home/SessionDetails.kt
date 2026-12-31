package io.github.tobiwan88.velopace.home

import io.github.tobiwan88.velopace.domain.FtpTest
import io.github.tobiwan88.velopace.domain.intervalReviews
import io.github.tobiwan88.velopace.storage.session.SessionDao
import io.github.tobiwan88.velopace.storage.session.recordedEvents
import io.github.tobiwan88.velopace.storage.session.recordedSamples
import io.github.tobiwan88.velopace.storage.session.testSamples
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal suspend fun SessionDao.loadSession(id: Long): HomeDestination.Session? = withContext(Dispatchers.Default) {
    val session = find(id) ?: return@withContext null
    val samples = recordedSamples(id)
    val test = session.ftpTest?.takeUnless { session.simulated }?.let(FtpTest::valueOf)
    HomeDestination.Session(
        id,
        session.title,
        session.startedAtMs,
        samples,
        session.ftpWatts,
        session.effort,
        test?.takeIf { session.ftpTestCompleted }?.estimateWatts(testSamples(id)),
        session.imported,
        difficulty = session.difficulty,
        limiter = session.limiter,
        note = session.note.orEmpty(),
        intervals = intervalReviews(samples, recordedEvents(id)),
        uncompletedTest = test?.takeUnless { session.ftpTestCompleted },
    )
}
