package io.github.tobiwan88.biketrainer.ui.detail

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.tobiwan88.biketrainer.domain.RideSample
import io.github.tobiwan88.biketrainer.domain.RideSummary
import io.github.tobiwan88.biketrainer.domain.ridingTimeSince
import io.github.tobiwan88.biketrainer.ui.R
import io.github.tobiwan88.biketrainer.ui.chart.ChartPoint
import io.github.tobiwan88.biketrainer.ui.chart.LabelledChart
import io.github.tobiwan88.biketrainer.ui.chart.LineProfile
import io.github.tobiwan88.biketrainer.ui.component.DeleteButton
import io.github.tobiwan88.biketrainer.ui.component.Figure
import io.github.tobiwan88.biketrainer.ui.component.FigureGrid
import io.github.tobiwan88.biketrainer.ui.component.NO_VALUE
import io.github.tobiwan88.biketrainer.ui.component.Page
import io.github.tobiwan88.biketrainer.ui.component.PrimaryButton
import io.github.tobiwan88.biketrainer.ui.component.toClock
import io.github.tobiwan88.biketrainer.ui.component.toDecimals
import io.github.tobiwan88.biketrainer.ui.home.Quiet
import kotlin.time.Duration

class SessionActions(val exportFit: () -> Unit, val delete: () -> Unit, val back: () -> Unit)

@Composable
fun SessionScreen(title: String, startedAt: String, samples: List<RideSample>, actions: SessionActions) = Page(
    title,
    actions.back,
    topAction = { DeleteButton(stringResource(R.string.delete_question, title), actions.delete) },
    bottomAction = {
        PrimaryButton(stringResource(R.string.export_fit), Modifier.fillMaxWidth(), onClick = actions.exportFit)
    },
) {
    val summary = RideSummary.of(samples)
    Quiet(startedAt)
    FigureGrid(summary.figures())
    SampleChart(R.string.power, R.string.watts, samples, summary) { it.powerWatts }
    SampleChart(R.string.heart_rate, R.string.beats, samples, summary) { it.heartRateBpm }
}

@Composable
private fun RideSummary.figures(): List<Figure> = listOfNotNull(
    Figure(ridingTime.toClock(), stringResource(R.string.riding_time)),
    Figure("${averagePowerWatts ?: NO_VALUE}", stringResource(R.string.average_power)),
    normalizedPowerWatts?.let { Figure("$it", stringResource(R.string.normalized_power)) },
    Figure("${workKilojoules ?: NO_VALUE}", stringResource(R.string.work)),
    averageHeartRateBpm?.let { Figure("$it", stringResource(R.string.average_heart_rate)) },
    averageCadenceRpm?.let { Figure("$it", stringResource(R.string.average_cadence)) },
    distanceMeters?.let { Figure((it / 1000).toDecimals(1), stringResource(R.string.distance_km)) },
)

@Composable
private fun SampleChart(
    title: Int,
    unit: Int,
    samples: List<RideSample>,
    summary: RideSummary,
    value: (RideSample) -> Int?,
) {
    val points = samples.toChart(value)
    if (points.size < 2) return
    val highest = samples.mapNotNull(value).max()
    LabelledChart(
        title = stringResource(title),
        highest = stringResource(R.string.highest, stringResource(unit, highest)),
        end = summary.ridingTime.toClock(),
        height = 120.dp,
    ) { LineProfile(points, 0.0, highest.toDouble(), MaterialTheme.colorScheme.onBackground, stringResource(title), it) }
}

/** Averages neighbouring samples so that a long ride still draws a calm line. */
private fun List<RideSample>.toChart(value: (RideSample) -> Int?): List<ChartPoint> {
    val ridingSeconds = zipWithNext { previous, next -> next.ridingTimeSince(previous) }
        .runningFold(Duration.ZERO, Duration::plus)
        .map { it.inWholeMilliseconds / 1000.0 }
    val points = zip(ridingSeconds).mapNotNull { (sample, x) -> value(sample)?.let { ChartPoint(x, it.toDouble()) } }
    return points.chunked(points.size / MAX_CHART_POINTS + 1).map { chunk ->
        ChartPoint(chunk.first().x, chunk.map { it.y }.average())
    }
}

private const val MAX_CHART_POINTS = 240
