package io.github.tobiwan88.biketrainer.ui.component

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.tobiwan88.biketrainer.ui.R

internal val PagePadding = 20.dp

/** A titled, scrollable page with its main action pinned to the bottom. */
@Composable
internal fun Page(
    title: String,
    onBack: (() -> Unit)?,
    topAction: @Composable () -> Unit = {},
    bottomAction: @Composable ColumnScope.() -> Unit = {},
    scroll: ScrollState = rememberScrollState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 8.dp),
            Arrangement.SpaceBetween,
            Alignment.CenterVertically,
        ) {
            // The empty box keeps the top action on the right.
            if (onBack != null) TextButton(onBack) { Text(stringResource(R.string.back)) } else Spacer(Modifier)
            topAction()
        }
        Column(
            Modifier.weight(1f).verticalScroll(scroll).padding(horizontal = PagePadding),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text(title, style = MaterialTheme.typography.headlineMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            content()
        }
        Column(Modifier.padding(PagePadding), Arrangement.spacedBy(12.dp), content = bottomAction)
    }
}
