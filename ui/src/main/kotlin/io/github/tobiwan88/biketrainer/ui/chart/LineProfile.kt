package io.github.tobiwan88.biketrainer.ui.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.tobiwan88.biketrainer.domain.Route

internal data class ChartPoint(val x: Double, val y: Double)

/** One series over its full extent, optionally with a marker at [markerX]. */
@Composable
internal fun LineProfile(
    points: List<ChartPoint>,
    lowest: Double,
    highest: Double,
    color: Color,
    description: String,
    modifier: Modifier = Modifier,
    markerX: Double? = null,
) {
    val background = MaterialTheme.colorScheme.background
    val markerColor = MaterialTheme.colorScheme.onBackground
    val baseline = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier.semantics { contentDescription = description }) {
        if (points.size < 2) return@Canvas
        val inset = 6.dp.toPx()
        val firstX = points.first().x
        val extent = points.last().x - firstX
        val range = (highest - lowest).coerceAtLeast(1.0)
        fun toOffset(point: ChartPoint) = Offset(
            ((point.x - firstX) / extent * size.width).toFloat(),
            (inset + (1 - (point.y - lowest) / range) * (size.height - 2 * inset)).toFloat(),
        )

        val line = Path().apply {
            points.forEachIndexed { index, point ->
                val (x, y) = toOffset(point)
                if (index == 0) moveTo(x, y) else lineTo(x, y)
            }
        }
        val area = Path().apply {
            addPath(line)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        drawPath(area, color, alpha = 0.18f)
        drawLine(baseline, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
        drawPath(line, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        if (markerX != null) {
            val next = points.firstOrNull { it.x >= markerX } ?: points.last()
            val previous = points.lastOrNull { it.x <= markerX } ?: points.first()
            val fraction = if (next.x == previous.x) 0.0 else (markerX - previous.x) / (next.x - previous.x)
            val center = toOffset(ChartPoint(markerX, previous.y + (next.y - previous.y) * fraction))
            drawCircle(background, 8.dp.toPx(), center)
            drawCircle(markerColor, 6.dp.toPx(), center)
        }
    }
}

@Composable
internal fun LabelledChart(title: String, highest: String, end: String, height: Dp, chart: @Composable (Modifier) -> Unit) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(highest, color = quiet, style = MaterialTheme.typography.bodyMedium)
        }
        chart(Modifier.fillMaxWidth().height(height))
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Text("0", color = quiet, style = MaterialTheme.typography.bodySmall)
            Text(end, color = quiet, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
internal fun ElevationProfile(route: Route, modifier: Modifier = Modifier, distanceMeters: Double? = null) = LineProfile(
    points = route.points.map { ChartPoint(it.distanceMeters, it.elevationMeters) },
    lowest = route.points.minOf { it.elevationMeters },
    highest = route.points.maxOf { it.elevationMeters },
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    description = route.name,
    modifier = modifier,
    markerX = distanceMeters,
)
