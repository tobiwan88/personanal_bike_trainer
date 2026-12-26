package io.github.tobiwan88.velopace.ui.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** One of a few [choices] as equally wide buttons. */
@Composable
internal fun <T> ChoiceRow(
    choices: List<Pair<T, String>>,
    selected: T?,
    select: (T) -> Unit,
    height: Dp = 48.dp,
    unselectedBorder: BorderStroke? = null,
) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        choices.forEach { (value, label) ->
            val isSelected = value == selected
            val colors = MaterialTheme.colorScheme
            Button(
                { select(value) },
                Modifier.weight(1f).heightIn(min = height).semantics { this.selected = isSelected },
                shape = ButtonShape,
                border = unselectedBorder.takeUnless { isSelected },
                contentPadding = PaddingValues(horizontal = 4.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isSelected) colors.primary else colors.surfaceContainer,
                    contentColor = if (isSelected) colors.onPrimary else colors.onSurface,
                ),
            ) { Text(label, style = MaterialTheme.typography.titleMedium) }
        }
    }
}
