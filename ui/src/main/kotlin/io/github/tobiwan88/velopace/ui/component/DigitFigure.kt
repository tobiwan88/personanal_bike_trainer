package io.github.tobiwan88.velopace.ui.component

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.tobiwan88.velopace.ui.theme.NumberStyle

/** Big digits without the empty space a font reserves above and below them. */
@Composable
internal fun DigitFigure(
    figure: Figure,
    digitSize: Dp,
    modifier: Modifier = Modifier,
    valueColor: Color = MaterialTheme.colorScheme.onBackground,
    labelColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    alignment: Alignment.Horizontal = Alignment.Start,
) {
    val alert = MaterialTheme.colorScheme.onBackground
    val ground = MaterialTheme.colorScheme.background
    Layout(
        modifier = modifier
            .semantics(mergeDescendants = true) {}
            // Drawn around the figure so that nothing moves when it lights up.
            .drawBehind {
                if (!figure.isAlert) return@drawBehind
                val margin = AlertMargin.toPx()
                drawRoundRect(
                    alert,
                    topLeft = Offset(-margin, -margin),
                    size = Size(size.width + 2 * margin, size.height + 2 * margin),
                    cornerRadius = CornerRadius(margin),
                )
            },
        content = {
            Text(
                figure.value,
                color = if (figure.isAlert) ground else valueColor,
                style = NumberStyle,
                fontSize = with(LocalDensity.current) { digitSize.toSp() },
                maxLines = 1,
                softWrap = false,
            )
            Text(figure.label, color = if (figure.isAlert) ground else labelColor, style = MaterialTheme.typography.titleMedium, maxLines = 1)
        },
    ) { (value, label), constraints ->
        val unbounded = Constraints(maxWidth = constraints.maxWidth)
        val valueText = value.measure(unbounded)
        val labelText = label.measure(unbounded)
        val digitHeight = (digitSize * DIGIT_HEIGHT).roundToPx()
        val labelTop = digitHeight + LabelGap.roundToPx()
        val width = maxOf(valueText.width, labelText.width)
        layout(width, labelTop + labelText.height) {
            valueText.place(alignment.align(valueText.width, width, layoutDirection), digitHeight - valueText[FirstBaseline])
            labelText.place(alignment.align(labelText.width, width, layoutDirection), labelTop)
        }
    }
}

/** The largest digits that fit [characters] into the given space, label included. */
@Composable
internal fun digitSizeFor(characters: Int, width: Dp, height: Dp = Dp.Infinity): Dp =
    minOf((height - digitLabelHeight()) / DIGIT_HEIGHT, width / (characters * DIGIT_WIDTH)).coerceAtLeast(SmallestDigits)

@Composable
internal fun digitFigureHeight(digitSize: Dp): Dp = digitSize * DIGIT_HEIGHT + digitLabelHeight()

/** Grows with the rider's font size, as the label does. */
@Composable
private fun digitLabelHeight(): Dp {
    val line = MaterialTheme.typography.titleMedium.lineHeight
    return with(LocalDensity.current) { line.toDp() } + LabelGap + LabelRoom
}

private const val DIGIT_WIDTH = 0.52f
private const val DIGIT_HEIGHT = 0.72f
private val LabelGap = 6.dp
private val AlertMargin = 8.dp
private val LabelRoom = 3.dp
private val SmallestDigits = 16.dp
