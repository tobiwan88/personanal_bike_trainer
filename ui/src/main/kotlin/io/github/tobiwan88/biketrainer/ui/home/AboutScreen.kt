package io.github.tobiwan88.biketrainer.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import io.github.tobiwan88.biketrainer.ui.R
import io.github.tobiwan88.biketrainer.ui.component.MapSources
import io.github.tobiwan88.biketrainer.ui.component.OutlineButton
import io.github.tobiwan88.biketrainer.ui.component.Page
import io.github.tobiwan88.biketrainer.ui.component.linked

private enum class Licence(val title: Int, val text: Int) {
    APP(R.string.licence_app, R.raw.licence_apache),
    LIBRARIES(R.string.licence_libraries, R.raw.licence_libraries),
    MAPLIBRE(R.string.licence_maplibre, R.raw.licence_maplibre_native),
    FONT(R.string.licence_font, R.raw.licence_roboto_condensed),
}

/** What the app is, what happens to the rider's data and whose work it builds on. */
@Composable
fun AboutScreen(back: () -> Unit) {
    var licence by rememberSaveable { mutableStateOf<Licence?>(null) }
    BackHandler { if (licence == null) back() else licence = null }
    licence?.let { return LicenceScreen(it) { licence = null } }

    val context = LocalContext.current
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
    Page(stringResource(R.string.about), back) {
        version?.let { Quiet(stringResource(R.string.version, it)) }
        Text(stringResource(R.string.about_detail))
        Text(linked(stringResource(R.string.source_code), "GitHub" to SOURCE_CODE))
        Heading(R.string.privacy)
        Text(stringResource(R.string.privacy_local))
        Text(stringResource(R.string.privacy_bluetooth))
        Text(linked(stringResource(R.string.privacy_map), "openfreemap.org" to "https://openfreemap.org"))
        Text(linked(stringResource(R.string.privacy_topo), "mapterhorn.com" to "https://mapterhorn.com"))
        Text(stringResource(R.string.privacy_health))
        Text(stringResource(R.string.privacy_sharing))
        Text(stringResource(R.string.privacy_deleting))
        Heading(R.string.map_data)
        Text(linked(stringResource(R.string.map_data_detail), *MapSources))
        Text(linked(stringResource(R.string.elevation_data_detail), *MapSources))
        Heading(R.string.licences)
        Licence.entries.forEach {
            OutlineButton(stringResource(it.title), Modifier.fillMaxWidth()) { licence = it }
        }
    }
}

@Composable
private fun LicenceScreen(licence: Licence, back: () -> Unit) {
    val resources = LocalResources.current
    val paragraphs = remember(licence) {
        resources.openRawResource(licence.text).bufferedReader().use { it.readText() }.split("\n\n")
    }
    Page(stringResource(licence.title), back) {
        paragraphs.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
private fun Heading(text: Int) = Text(stringResource(text), style = MaterialTheme.typography.titleLarge)

private const val SOURCE_CODE = "https://github.com/tobiwan88/personanal_bike_trainer"
