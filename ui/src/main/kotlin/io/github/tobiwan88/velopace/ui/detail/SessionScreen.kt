package io.github.tobiwan88.velopace.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.tobiwan88.velopace.domain.FtpTest
import io.github.tobiwan88.velopace.domain.IntervalReview
import io.github.tobiwan88.velopace.domain.PreviousWorkout
import io.github.tobiwan88.velopace.domain.RideDifficulty
import io.github.tobiwan88.velopace.domain.RideLimiter
import io.github.tobiwan88.velopace.domain.RideSample
import io.github.tobiwan88.velopace.domain.RideSummary
import io.github.tobiwan88.velopace.domain.WorkoutComparison
import io.github.tobiwan88.velopace.domain.ridingTimeSince
import io.github.tobiwan88.velopace.ui.R
import io.github.tobiwan88.velopace.ui.chart.ChartPoint
import io.github.tobiwan88.velopace.ui.chart.HeartRateChart
import io.github.tobiwan88.velopace.ui.chart.LabelledChart
import io.github.tobiwan88.velopace.ui.chart.PowerChart
import io.github.tobiwan88.velopace.ui.component.ChoiceRow
import io.github.tobiwan88.velopace.ui.component.DeleteButton
import io.github.tobiwan88.velopace.ui.component.DigitFigure
import io.github.tobiwan88.velopace.ui.component.Figure
import io.github.tobiwan88.velopace.ui.component.FigureGrid
import io.github.tobiwan88.velopace.ui.component.NO_VALUE
import io.github.tobiwan88.velopace.ui.component.OutlineButton
import io.github.tobiwan88.velopace.ui.component.Page
import io.github.tobiwan88.velopace.ui.component.PrimaryButton
import io.github.tobiwan88.velopace.ui.component.digitSizeFor
import io.github.tobiwan88.velopace.ui.component.toClock
import io.github.tobiwan88.velopace.ui.component.toDecimals
import io.github.tobiwan88.velopace.ui.component.workoutTitle
import io.github.tobiwan88.velopace.ui.home.Quiet
import kotlin.math.roundToInt
import kotlin.time.Duration

class SessionActions(
    val rate: (effort: Int) -> Unit,
    val useFtp: (watts: Int) -> Unit,
    val exportFit: (() -> Unit)?,
    val delete: () -> Unit,
    val back: () -> Unit,
)

@Composable
fun SessionScreen(
    title: String,
    startedAt: String,
    samples: List<RideSample>,
    ftpWatts: Int,
    effort: Int?,
    estimatedFtpWatts: Int?,
    isImported: Boolean,
    actions: SessionActions,
    /** Set if using the estimate takes workouts down from this to 100 % of their targets. */
    endsIntensityPercent: Int? = null,
    /** Set for an FTP test that was not completed, to say why there is no estimate. */
    uncompletedTest: FtpTest? = null,
    intervals: List<IntervalReview> = emptyList(),
    difficulty: RideDifficulty? = null,
    limiter: RideLimiter? = null,
    setDifficulty: (RideDifficulty?) -> Unit = {},
    setLimiter: (RideLimiter?) -> Unit = {},
    note: String = "",
    saveNote: (String) -> Unit = {},
    previousWorkouts: List<PreviousWorkout> = emptyList(),
    comparison: WorkoutComparison? = null,
    compareWorkout: (PreviousWorkout?) -> Unit = {},
) = Page(
    workoutTitle(title),
    actions.back,
    topAction = { DeleteButton(stringResource(R.string.delete_question, workoutTitle(title)), actions.delete) },
    bottomAction = {
        actions.exportFit?.let { PrimaryButton(stringResource(R.string.export_fit), Modifier.fillMaxWidth(), onClick = it) }
    },
) {
    // A long ride has thousands of samples, so they are only gone through when they change.
    val summary = remember(samples) { RideSummary.of(samples) }
    val power = remember(samples) { samples.toChart { it.powerWatts } }
    val heartRate = remember(samples) { samples.toChart { it.heartRateBpm } }
    Quiet(if (isImported) stringResource(R.string.imported_ride, startedAt) else startedAt)
    val time = summary.ridingTime.toClock()
    BoxWithConstraints {
        val headline = listOf(
            Figure(time, stringResource(R.string.riding_time)),
            Figure("${summary.averagePowerWatts ?: NO_VALUE}", stringResource(R.string.average_power)),
        )
        val digitSize = minOf(64.dp, digitSizeFor(headline.sumOf { it.value.length } + 2, maxWidth))
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { headline.forEach { DigitFigure(it, digitSize) } }
    }
    uncompletedTest?.let {
        Quiet(stringResource(if (it == FtpTest.RAMP) R.string.ramp_not_completed else R.string.test_not_completed))
    }
    estimatedFtpWatts?.let { watts ->
        Text(stringResource(R.string.ftp_estimate, watts, ftpWatts), style = MaterialTheme.typography.titleLarge)
        Quiet(stringResource(R.string.ftp_estimate_hint))
        endsIntensityPercent?.let { Quiet(stringResource(R.string.ftp_rise_intensity, it)) }
        OutlineButton(stringResource(R.string.use_ftp, watts), Modifier.fillMaxWidth()) { actions.useFtp(watts) }
    }
    Text(stringResource(R.string.effort), style = MaterialTheme.typography.titleLarge)
    listOf(1..5, 6..10).forEach { row -> ChoiceRow(row.map { it to "$it" }, effort, actions.rate) }
    Quiet(stringResource(R.string.effort_hint))
    RideFeedback(difficulty, limiter, setDifficulty, setLimiter)
    var draft by rememberSaveable(startedAt, note) { mutableStateOf(note) }
    OutlinedTextField(
        value = draft,
        onValueChange = { if (it.length <= 2000) draft = it },
        label = { Text(stringResource(R.string.ride_note)) },
        modifier = Modifier.fillMaxWidth(),
        maxLines = 5,
    )
    if (draft != note) OutlineButton(stringResource(R.string.save), Modifier.fillMaxWidth()) { saveNote(draft) }
    FigureGrid(summary.details(ftpWatts))
    if (uncompletedTest == null && estimatedFtpWatts == null && limiter != RideLimiter.EQUIPMENT) {
        Decoupling(samples, ftpWatts)
    }
    if (intervals.isNotEmpty() && previousWorkouts.isNotEmpty()) {
        WorkoutComparisonSection(previousWorkouts, comparison, compareWorkout, intervals, ftpWatts, effort)
    }
    if (intervals.isNotEmpty() && comparison == null) {
        Text(stringResource(R.string.interval_review), style = MaterialTheme.typography.titleLarge)
        Quiet(stringResource(R.string.interval_hint))
        intervals.forEach { interval ->
            val step = stringResource(R.string.interval_step, interval.step)
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Text(if (interval.skipped) stringResource(R.string.interval_skipped, step) else step, Modifier.weight(1f))
                Text("${interval.targetWatts ?: NO_VALUE} / ${interval.actualWatts ?: NO_VALUE} W")
            }
        }
    }

    if (power.size > 1) {
        val scale = stringResource(R.string.power_scale, ftpWatts, summary.maxPowerWatts ?: 0)
        LabelledChart(stringResource(R.string.power), scale, time, 160.dp) {
            PowerChart(power, ftpWatts, stringResource(R.string.power), it)
        }
    }
    if (heartRate.size > 1) {
        val lowest = heartRate.minOf { it.value }.roundToInt()
        val highest = heartRate.maxOf { it.value }.roundToInt()
        val scale = stringResource(R.string.heart_rate_scale, lowest, highest)
        LabelledChart(stringResource(R.string.heart_rate), scale, time, 96.dp) {
            HeartRateChart(heartRate, stringResource(R.string.heart_rate), it)
        }
    }
}

@Composable
private fun RideFeedback(
    difficulty: RideDifficulty?,
    limiter: RideLimiter?,
    setDifficulty: (RideDifficulty?) -> Unit,
    setLimiter: (RideLimiter?) -> Unit,
) {
    Text(stringResource(R.string.difficulty_question), style = MaterialTheme.typography.titleLarge)
    val levels = listOf(
        RideDifficulty.TOO_EASY to stringResource(R.string.too_easy),
        RideDifficulty.JUST_RIGHT to stringResource(R.string.just_right),
        RideDifficulty.TOO_HARD to stringResource(R.string.too_hard),
    )
    ChoiceRow(levels, difficulty, { setDifficulty(it.takeUnless { level -> level == difficulty }) })
    Text(stringResource(R.string.limiter_question), style = MaterialTheme.typography.titleLarge)
    val reasons = listOf(
        RideLimiter.LEGS to stringResource(R.string.limit_legs),
        RideLimiter.BREATH to stringResource(R.string.limit_breath),
        RideLimiter.HEAT to stringResource(R.string.limit_heat),
        RideLimiter.TIME to stringResource(R.string.limit_time),
        RideLimiter.EQUIPMENT to stringResource(R.string.limit_equipment),
        RideLimiter.MOTIVATION to stringResource(R.string.limit_motivation),
        RideLimiter.NONE to stringResource(R.string.limit_none),
    )
    reasons.chunked(3).forEach { row ->
        ChoiceRow(row, limiter, { setLimiter(it.takeUnless { reason -> reason == limiter }) })
    }
    Quiet(stringResource(if (limiter?.external == true) R.string.limiter_external else R.string.limiter_hint))
}

@Composable
private fun RideSummary.details(ftpWatts: Int): List<Figure> = listOfNotNull(
    weightedPowerWatts?.let { Figure("$it", stringResource(R.string.weighted_power)) },
    ftpPercent(ftpWatts)?.let { Figure("$it", stringResource(R.string.percent_of_ftp)) },
    trainingLoad(ftpWatts)?.let { Figure("$it", stringResource(R.string.training_load)) },
    workKilojoules?.let { Figure("$it", stringResource(R.string.work)) },
    averageHeartRateBpm?.let { Figure("$it", stringResource(R.string.average_heart_rate)) },
    averageCadenceRpm?.let { Figure("$it", stringResource(R.string.average_cadence)) },
    distanceMeters?.let { Figure((it / 1000).toDecimals(1), stringResource(R.string.distance_km)) },
)

/** Averages neighbouring samples so that a long ride still draws a calm line. */
private fun List<RideSample>.toChart(value: (RideSample) -> Int?): List<ChartPoint> {
    val ridingSeconds = zipWithNext { previous, next -> next.ridingTimeSince(previous) }
        .runningFold(Duration.ZERO, Duration::plus)
        .map { it.inWholeMilliseconds / 1000.0 }
    val points = zip(ridingSeconds).mapNotNull { (sample, x) -> value(sample)?.let { ChartPoint(x, it.toDouble()) } }
    return points.chunked(points.size / MAX_CHART_POINTS + 1).map { chunk ->
        ChartPoint(chunk.first().seconds, chunk.map { it.value }.average())
    }
}

private const val MAX_CHART_POINTS = 240
