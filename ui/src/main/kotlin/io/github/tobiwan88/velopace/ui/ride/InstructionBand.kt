package io.github.tobiwan88.velopace.ui.ride

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.tobiwan88.velopace.ui.component.DigitFigure
import io.github.tobiwan88.velopace.ui.component.Figure
import io.github.tobiwan88.velopace.ui.component.digitFigureHeight
import io.github.tobiwan88.velopace.ui.component.digitSizeFor

internal sealed interface Instruction {
    /** What to ride right now, on the color of its training zone. */
    data class Ride(val color: Color, val left: Figure, val right: Figure) : Instruction

    /** Something the rider has to know or do before riding continues. */
    data class Notice(val title: String, val detail: String) : Instruction
}

@Composable
internal fun InstructionBand(instruction: Instruction, largestDigits: Dp, verticalPadding: Dp) {
    val color = if (instruction is Instruction.Ride) instruction.color else MaterialTheme.colorScheme.onBackground
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .background(color)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(horizontal = 20.dp, vertical = verticalPadding)
            .heightIn(min = digitFigureHeight(largestDigits)),
        Alignment.CenterStart,
    ) {
        when (instruction) {
            is Instruction.Ride -> Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Bottom) {
                val characters = instruction.left.value.length + instruction.right.value.length
                val digitSize = minOf(largestDigits, digitSizeFor(characters, this@BoxWithConstraints.maxWidth))
                BandFigure(instruction.left, digitSize, Alignment.Start)
                BandFigure(instruction.right, digitSize, Alignment.End)
            }
            is Instruction.Notice -> Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                val style = MaterialTheme.typography.displayMedium
                val sizes = TextAutoSize.StepBased(SmallestTitle, style.fontSize)
                Text(instruction.title, color = Color.Black, style = style, maxLines = 1, autoSize = sizes)
                Text(instruction.detail, color = Color.Black, style = MaterialTheme.typography.titleLarge)
            }
        }
    }
}

private val SmallestTitle = 24.sp

@Composable
private fun BandFigure(figure: Figure, digitSize: Dp, alignment: Alignment.Horizontal) =
    DigitFigure(figure, digitSize, valueColor = Color.Black, labelColor = Color.Black, alignment = alignment)
