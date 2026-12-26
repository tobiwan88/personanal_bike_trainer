package io.github.tobiwan88.velopace.ui.screenshot

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import io.github.tobiwan88.velopace.domain.FtpChange
import io.github.tobiwan88.velopace.domain.RideSample
import io.github.tobiwan88.velopace.domain.RideStats
import io.github.tobiwan88.velopace.domain.StepTarget.FtpPercent
import io.github.tobiwan88.velopace.domain.TrainingWeek
import io.github.tobiwan88.velopace.ui.R
import io.github.tobiwan88.velopace.ui.detail.SessionActions
import io.github.tobiwan88.velopace.ui.detail.SessionScreen
import io.github.tobiwan88.velopace.ui.progress.ProgressContent
import io.github.tobiwan88.velopace.ui.progress.ProgressScreen
import io.github.tobiwan88.velopace.workout.WorkoutPlayback
import java.time.LocalDate
import kotlin.random.Random
import kotlin.test.Test
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import org.robolectric.annotation.Config

open class HistoryScreenshotTest : ScreenshotTest() {
    @Test fun progressRanges() {
        capture("progress") { ProgressScreen(progressContent) {} }
        tap(R.string.one_year)
        snapshot("progress-year")
        tap(R.string.all_time)
        compose.onNodeWithText("215 W").performScrollTo()
        compose.onNodeWithText("215 W").assertIsDisplayed()
        snapshot("progress-ftp")
    }

    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun progressSmallPhone() = capture("progress-small") { ProgressScreen(progressContent) {} }

    @Test fun progressEmpty() = capture("progress-empty") {
        ProgressScreen(ProgressContent(TrainingWeek.upTo(LocalDate.of(2026, 12, 24), emptyList(), atLeast = 52))) {}
    }

    private val progressContent: ProgressContent
        get() {
            val today = LocalDate.of(2026, 12, 24)
            val random = Random(3)
            val rides = (0..400).filter { random.nextInt(7) < 3 }
                .map { today.minusDays(it.toLong()) to (30 + random.nextInt(60)).minutes }
            val watts = listOf(812, 604, 488, 371, 322, 291, 268, 249, 236)
            return ProgressContent(
                weeks = TrainingWeek.upTo(today, rides, atLeast = 52),
                bestWatts = RideStats.BEST_EFFORT_WINDOWS.zip(watts).toMap(),
                ftpChanges = listOf(
                    FtpChange(LocalDate.of(2025, 11, 9), 215),
                    FtpChange(LocalDate.of(2026, 2, 15), 232),
                    FtpChange(LocalDate.of(2026, 7, 1), 225),
                    FtpChange(LocalDate.of(2026, 10, 4), 250),
                ),
            )
        }

    @Test fun session() = capture("session") {
        SessionScreen(
            sweetSpot.name,
            "23 Dec 2026, 19:04",
            recordedSamples(),
            ftpWatts = 250,
            effort = 7,
            estimatedFtpWatts = 262,
            isImported = false,
            SessionActions({}, {}, {}, {}, {}),
        )
    }

    /** An outdoor ride from a bike computer without a power meter. */
    @Test fun importedSession() = capture("session-imported") {
        SessionScreen(
            "2026-06-14-09-02-11",
            "14 Jun 2026, 09:02",
            recordedSamples().map { it.copy(powerWatts = null, cadenceRpm = null, distanceMeters = it.recordedAtMs / 150.0) },
            ftpWatts = 250,
            effort = null,
            estimatedFtpWatts = null,
            isImported = true,
            SessionActions({}, {}, null, {}, {}),
        )
    }

    private fun recordedSamples(): List<RideSample> {
        val random = Random(1)
        return (0 until sweetSpot.duration.inWholeSeconds.toInt()).map { second ->
            val playback = WorkoutPlayback(sweetSpot, second.seconds)
            val percent = (playback.step.target as? FtpPercent)
                ?.let { it.start + (it.end - it.start) * (1 - playback.stepRemaining / playback.step.duration) } ?: 48.0
            RideSample(
                recordedAtMs = second * 1000L,
                powerWatts = (percent * 2.5 + random.nextInt(-9, 9)).toInt(),
                cadenceRpm = 90.0,
                heartRateBpm = (95 + percent * 0.65 * minOf(1.0, second / 700.0) + second / 400.0).toInt(),
            )
        }
    }
}

/** The same screens in German, where words are longer. */
class GermanHistoryScreenshotTest : HistoryScreenshotTest() {
    override val language = GERMAN
}
