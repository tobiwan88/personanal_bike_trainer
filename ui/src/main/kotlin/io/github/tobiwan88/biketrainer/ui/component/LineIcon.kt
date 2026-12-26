package io.github.tobiwan88.biketrainer.ui.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

/** A picture beside a label. Screen readers skip it, the label says the same. */
@Composable
internal fun LineIcon(@DrawableRes icon: Int) = Icon(
    painterResource(icon),
    contentDescription = null,
    Modifier.size(28.dp),
    tint = MaterialTheme.colorScheme.onSurface,
)
