package io.github.tobiwan88.biketrainer.ui.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** One bar per value, starting at zero. Tapping a bar selects it. */
@Composable
internal fun WeeklyBars(values: List<Long>, selected: Int, select: (Int) -> Unit, description: String, modifier: Modifier) {
    val barColor = MaterialTheme.colorScheme.outline
    val selectedColor = MaterialTheme.colorScheme.onBackground
    val baseline = MaterialTheme.colorScheme.outlineVariant
    Canvas(
        modifier
            .semantics { contentDescription = description }
            .pointerInput(values.size, select) {
                detectTapGestures { select((it.x / size.width * values.size).toInt().coerceIn(values.indices)) }
            },
    ) {
        val highest = values.max().coerceAtLeast(1)
        val slot = size.width / values.size
        val width = slot - minOf(2.dp.toPx(), slot / 4)
        val corner = CornerRadius(minOf(4.dp.toPx(), width / 2))
        values.forEachIndexed { index, value ->
            val isSelected = index == selected
            // The selected week stays visible even without a ride in it.
            val smallest = if (isSelected) 2.dp.toPx() else 0f
            val height = maxOf(size.height * value / highest, smallest)
            val left = index * slot + (slot - width) / 2
            val bar = RoundRect(Rect(Offset(left, size.height - height), Size(width, height)), corner, corner)
            drawPath(Path().apply { addRoundRect(bar) }, if (isSelected) selectedColor else barColor)
        }
        drawLine(baseline, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
    }
}
