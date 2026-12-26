package io.github.tobiwan88.velopace.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** A picture or switch beside its word, or above it where there is no room for both. */
@Composable
internal fun WrappingRow(modifier: Modifier = Modifier, content: @Composable FlowRowScope.() -> Unit) = FlowRow(
    modifier,
    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    verticalArrangement = Arrangement.Center,
    itemVerticalAlignment = Alignment.CenterVertically,
    content = content,
)
