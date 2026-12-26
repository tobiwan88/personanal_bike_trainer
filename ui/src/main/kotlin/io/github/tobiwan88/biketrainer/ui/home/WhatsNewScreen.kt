package io.github.tobiwan88.biketrainer.ui.home

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import io.github.tobiwan88.biketrainer.ui.R
import io.github.tobiwan88.biketrainer.ui.component.Page

/** [notes] is the release's store changelog, so that it is only written once. */
class Release(val version: String, val notes: Int)

/** Newest first. */
val Releases = listOf(Release("1.0.0", R.raw.release_13))

@Composable
internal fun WhatsNewScreen(back: () -> Unit) {
    val resources = LocalResources.current
    Page(stringResource(R.string.whats_new), back) {
        installedVersion()?.let { Quiet(stringResource(R.string.installed_version, it)) }
        Releases.forEach { release ->
            Text(stringResource(R.string.version, release.version), style = MaterialTheme.typography.titleLarge)
            Text(remember(release, resources) { resources.openRawResource(release.notes).bufferedReader().use { it.readText() }.trim() })
        }
    }
}

@Composable
internal fun installedVersion(): String? {
    val context = LocalContext.current
    return remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
}
