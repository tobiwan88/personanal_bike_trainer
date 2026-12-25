package io.github.tobiwan88.biketrainer.ui.ride

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.tobiwan88.biketrainer.ui.R
import io.github.tobiwan88.biketrainer.ui.component.Figure
import io.github.tobiwan88.biketrainer.ui.component.OutlineButton
import io.github.tobiwan88.biketrainer.ui.component.PrimaryButton
import io.github.tobiwan88.biketrainer.ui.theme.NumberStyle

/** From top to bottom: what to do, what the rider does, the plan, the controls. */
@Composable
internal fun RideLayout(
    instruction: Instruction,
    power: Figure,
    figures: List<Figure>,
    plan: @Composable ColumnScope.(chart: Modifier) -> Unit,
    controls: @Composable ColumnScope.() -> Unit,
) {
    val digits = maxOf(3, figures.maxOf { it.value.length })
    Column(Modifier.fillMaxSize()) {
        InstructionBand(instruction)
        BoxWithConstraints(
            Modifier
                .weight(1f)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            if (maxWidth > maxHeight) {
                Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    LiveFigure(power, POWER_DIGITS, Modifier.weight(1.1f).fillMaxHeight())
                    Column(Modifier.weight(0.5f).fillMaxHeight()) {
                        figures.forEach { LiveFigure(it, digits, Modifier.weight(1f).fillMaxWidth()) }
                    }
                    Column(Modifier.weight(1.2f).fillMaxHeight(), Arrangement.spacedBy(10.dp)) {
                        plan(Modifier.weight(1f).fillMaxWidth())
                        controls()
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    LiveFigure(power, POWER_DIGITS, Modifier.weight(2.2f).fillMaxWidth())
                    Row(Modifier.weight(1.1f), Arrangement.spacedBy(20.dp)) {
                        figures.forEach { LiveFigure(it, digits, Modifier.weight(1f).fillMaxHeight()) }
                    }
                    plan(Modifier.weight(0.7f).fillMaxWidth())
                    controls()
                }
            }
        }
    }
}

/** Fills the space with digits of one size for every value of up to [digits] characters. */
@Composable
private fun LiveFigure(figure: Figure, digits: Int, modifier: Modifier) {
    BoxWithConstraints(modifier, Alignment.CenterStart) {
        val shownDigits = maxOf(digits, figure.value.length)
        val valueHeight = minOf(maxHeight - LabelHeight, maxWidth / (shownDigits * DIGIT_WIDTH) * LINE_HEIGHT)
        val fontSize = with(LocalDensity.current) { (valueHeight / LINE_HEIGHT).toSp() }
        Column {
            Text(figure.value, style = NumberStyle, fontSize = fontSize, lineHeight = fontSize * LINE_HEIGHT, maxLines = 1, softWrap = false)
            Text(figure.label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleMedium)
        }
    }
}

private const val POWER_DIGITS = 3
private const val DIGIT_WIDTH = 0.52f
private const val LINE_HEIGHT = 1.0f
private val LabelHeight = 28.dp

@Composable
internal fun ControlRow(content: @Composable RowScope.() -> Unit) = Row(
    Modifier.fillMaxWidth(),
    Arrangement.spacedBy(12.dp),
    Alignment.CenterVertically,
    content,
)

@Composable
internal fun PausedControls(actions: RideActions) = ControlRow {
    OutlineButton(stringResource(R.string.end_ride), Modifier.weight(1f), actions.end)
    PrimaryButton(stringResource(R.string.resume), Modifier.weight(1f), onClick = actions.resume)
}
