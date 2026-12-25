package io.github.tobiwan88.biketrainer.ui.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.tobiwan88.biketrainer.ui.theme.TrainingZone

/** [seconds] counts riding time without pauses. */
internal data class ChartPoint(val seconds: Double, val value: Double)

/** Filled in zone colors, with the FTP as reference. */
@Composable
internal fun PowerChart(points: List<ChartPoint>, ftpWatts: Int, description: String, modifier: Modifier) {
    val referenceColor = MaterialTheme.colorScheme.onBackground
    Canvas(modifier.semantics { contentDescription = description }) {
        val highest = maxOf(points.maxOf { it.value }, ftpWatts * 1.1)
        val end = points.last().seconds
        points.zipWithNext().forEachIndexed { index, (point, next) ->
            val left = (point.seconds / end * size.width).toFloat()
            val right = (next.seconds / end * size.width).toFloat()
            val top = (size.height * (1 - point.value / highest)).toFloat()
            val surrounding = points.subList(maxOf(0, index - ZONE_SMOOTHING), minOf(points.size, index + ZONE_SMOOTHING + 1))
            val zone = TrainingZone.ofFtpPercent(surrounding.map { it.value }.average() * 100 / ftpWatts)
            drawRect(zone.color, Offset(left, top), Size(right - left + SEAM_OVERLAP, size.height - top))
        }
        val ftpY = (size.height * (1 - ftpWatts / highest)).toFloat()
        val dashes = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))
        drawLine(referenceColor, Offset(0f, ftpY), Offset(size.width, ftpY), 1.5.dp.toPx(), pathEffect = dashes)
    }
}

/** Spans from the lowest to the highest value, because heart rate never starts at zero. */
@Composable
internal fun HeartRateChart(points: List<ChartPoint>, description: String, modifier: Modifier) {
    val lineColor = MaterialTheme.colorScheme.onBackground
    Canvas(modifier.semantics { contentDescription = description }) {
        val inset = 2.dp.toPx()
        val lowest = points.minOf { it.value }
        val range = (points.maxOf { it.value } - lowest).coerceAtLeast(1.0)
        val end = points.last().seconds
        val line = Path()
        points.forEachIndexed { index, point ->
            val x = (point.seconds / end * size.width).toFloat()
            val y = (inset + (1 - (point.value - lowest) / range) * (size.height - 2 * inset)).toFloat()
            if (index == 0) line.moveTo(x, y) else line.lineTo(x, y)
        }
        drawPath(line, lineColor, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
internal fun LabelledChart(
    title: String,
    scale: String,
    end: String,
    height: Dp,
    start: String = "0",
    chart: @Composable (Modifier) -> Unit,
) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(scale, color = quiet, style = MaterialTheme.typography.bodyMedium)
        }
        chart(Modifier.fillMaxWidth().height(height))
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Text(start, color = quiet, style = MaterialTheme.typography.bodySmall)
            Text(end, color = quiet, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** Neighbouring points that decide on a color, so that it does not flicker at a zone boundary. */
private const val ZONE_SMOOTHING = 4
private const val SEAM_OVERLAP = 0.5f
