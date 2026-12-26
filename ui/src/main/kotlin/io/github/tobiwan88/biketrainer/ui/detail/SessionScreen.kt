package io.github.tobiwan88.biketrainer.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.tobiwan88.biketrainer.domain.RideSample
import io.github.tobiwan88.biketrainer.domain.RideSummary
import io.github.tobiwan88.biketrainer.domain.ridingTimeSince
import io.github.tobiwan88.biketrainer.ui.R
import io.github.tobiwan88.biketrainer.ui.chart.ChartPoint
import io.github.tobiwan88.biketrainer.ui.chart.HeartRateChart
import io.github.tobiwan88.biketrainer.ui.chart.LabelledChart
import io.github.tobiwan88.biketrainer.ui.chart.PowerChart
import io.github.tobiwan88.biketrainer.ui.component.ChoiceRow
import io.github.tobiwan88.biketrainer.ui.component.DeleteButton
import io.github.tobiwan88.biketrainer.ui.component.DigitFigure
import io.github.tobiwan88.biketrainer.ui.component.Figure
import io.github.tobiwan88.biketrainer.ui.component.FigureGrid
import io.github.tobiwan88.biketrainer.ui.component.NO_VALUE
import io.github.tobiwan88.biketrainer.ui.component.OutlineButton
import io.github.tobiwan88.biketrainer.ui.component.Page
import io.github.tobiwan88.biketrainer.ui.component.PrimaryButton
import io.github.tobiwan88.biketrainer.ui.component.digitSizeFor
import io.github.tobiwan88.biketrainer.ui.component.toClock
import io.github.tobiwan88.biketrainer.ui.component.toDecimals
import io.github.tobiwan88.biketrainer.ui.component.workoutTitle
import io.github.tobiwan88.biketrainer.ui.home.Quiet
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
) = Page(
    workoutTitle(title),
    actions.back,
    topAction = { DeleteButton(stringResource(R.string.delete_question, workoutTitle(title)), actions.delete) },
    bottomAction = {
        actions.exportFit?.let { PrimaryButton(stringResource(R.string.export_fit), Modifier.fillMaxWidth(), onClick = it) }
    },
) {
    val summary = RideSummary.of(samples)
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
    estimatedFtpWatts?.let { watts ->
        Text(stringResource(R.string.ftp_estimate, watts, ftpWatts), style = MaterialTheme.typography.titleLarge)
        Quiet(stringResource(R.string.ftp_estimate_hint))
        endsIntensityPercent?.let { Quiet(stringResource(R.string.ftp_rise_intensity, it)) }
        OutlineButton(stringResource(R.string.use_ftp, watts), Modifier.fillMaxWidth()) { actions.useFtp(watts) }
    }
    Text(stringResource(R.string.effort), style = MaterialTheme.typography.titleLarge)
    listOf(1..5, 6..10).forEach { row -> ChoiceRow(row.map { it to "$it" }, effort, actions.rate) }
    Quiet(stringResource(R.string.effort_hint))
    FigureGrid(summary.details(ftpWatts))

    val power = samples.toChart { it.powerWatts }
    if (power.size > 1) {
        val scale = stringResource(R.string.power_scale, ftpWatts, summary.maxPowerWatts ?: 0)
        LabelledChart(stringResource(R.string.power), scale, time, 160.dp) {
            PowerChart(power, ftpWatts, stringResource(R.string.power), it)
        }
    }
    val heartRate = samples.toChart { it.heartRateBpm }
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
