package io.github.tobiwan88.biketrainer.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.tobiwan88.biketrainer.ui.theme.NumberStyle

internal data class Figure(val value: String, val label: String)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FigureGrid(figures: List<Figure>) {
    val columns = if (figures.size % 3 == 1) 2 else 3
    FlowRow(Modifier.fillMaxWidth(), maxItemsInEachRow = columns) {
        figures.forEach { figure ->
            Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                Text(figure.value, style = NumberStyle, fontSize = 28.sp)
                Text(
                    figure.label,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        val missing = (columns - figures.size % columns) % columns
        repeat(missing) { Column(Modifier.weight(1f)) {} }
    }
}
