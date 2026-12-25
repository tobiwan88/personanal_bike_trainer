package io.github.tobiwan88.biketrainer.ui.ride

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.tobiwan88.biketrainer.ui.component.Figure
import io.github.tobiwan88.biketrainer.ui.theme.NumberStyle

internal sealed interface Instruction {
    /** What to ride right now, on the color of its training zone. */
    data class Ride(val color: Color, val left: Figure, val right: Figure) : Instruction

    /** Something the rider has to know or do before riding continues. */
    data class Notice(val title: String, val detail: String) : Instruction
}

@Composable
internal fun InstructionBand(instruction: Instruction) {
    val color = if (instruction is Instruction.Ride) instruction.color else MaterialTheme.colorScheme.onBackground
    Row(
        Modifier
            .fillMaxWidth()
            .background(color)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .heightIn(min = 116.dp)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        Arrangement.SpaceBetween,
        Alignment.CenterVertically,
    ) {
        when (instruction) {
            is Instruction.Ride -> {
                BandFigure(instruction.left, Alignment.Start)
                BandFigure(instruction.right, Alignment.End)
            }
            is Instruction.Notice -> Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(instruction.title, color = Color.Black, style = MaterialTheme.typography.headlineLarge)
                Text(instruction.detail, color = Color.Black, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun BandFigure(figure: Figure, alignment: Alignment.Horizontal) {
    Column(horizontalAlignment = alignment) {
        Text(figure.value, color = Color.Black, style = NumberStyle, fontSize = 64.sp, lineHeight = 66.sp)
        Text(figure.label, color = Color.Black, style = MaterialTheme.typography.titleMedium)
    }
}
