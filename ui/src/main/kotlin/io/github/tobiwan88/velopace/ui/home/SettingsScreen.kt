package io.github.tobiwan88.velopace.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import io.github.tobiwan88.velopace.domain.RiderSettings
import io.github.tobiwan88.velopace.ui.R
import io.github.tobiwan88.velopace.ui.component.Page
import io.github.tobiwan88.velopace.ui.component.PrimaryButton
import io.github.tobiwan88.velopace.ui.component.explain

class SettingsActions(
    val save: (RiderSettings, intensityPercent: Int) -> Unit,
    val exportBackup: () -> Unit,
    val restoreBackup: () -> Unit,
    val back: () -> Unit,
    val endComeback: () -> Unit = {},
    val health: HealthActions = HealthActions(),
    val exportAnalysis: (AnalysisRequest) -> Unit = {},
)

/** [comebackPercent] is set while workouts start lower after a break. */
data class IntensitySetting(val percent: Int = 100, val comebackPercent: Int? = null)

/** In the order of the menu. */
private enum class SettingsPage(val title: Int, val detail: Int?, val icon: Int, val hasInput: Boolean = false) {
    RIDER(R.string.rider_profile, R.string.rider_profile_detail, R.drawable.ic_rider, hasInput = true),
    TRAINING(R.string.training, R.string.training_detail, R.drawable.ic_training, hasInput = true),
    RIDE(R.string.ride_and_sounds, R.string.ride_and_sounds_detail, R.drawable.ic_bell, hasInput = true),
    ROUTES(R.string.routes_and_map, R.string.routes_and_map_detail, R.drawable.ic_route, hasInput = true),
    HEALTH(R.string.health_connect, R.string.health_menu_detail, R.drawable.ic_health),
    SOURCE(R.string.garmin_title, R.string.source_detail, R.drawable.ic_health),
    BACKUP(R.string.backup, R.string.backup_detail, R.drawable.ic_backup),
    ANALYSIS(R.string.analysis_export, R.string.analysis_export_detail, R.drawable.ic_analysis),
    ABOUT(R.string.about, R.string.about_menu_detail, R.drawable.ic_info),
    WHATS_NEW(R.string.whats_new, null, R.drawable.ic_whats_new),
}

/** A menu of pages that share one draft, so that nothing typed is lost between them until Save. */
@Composable
fun SettingsScreen(
    settings: RiderSettings,
    actions: SettingsActions,
    intensity: IntensitySetting = IntensitySetting(),
    health: HealthSetting = HealthSetting(),
    sources: List<SourceSetting> = emptyList(),
    fetch: (Int) -> Unit = {},
    exportableRides: ExportableRides = ExportableRides(),
) {
    val resources = LocalResources.current
    val draft = rememberSettingsDraft(settings, intensity.percent)
    var page by rememberSaveable { mutableStateOf<SettingsPage?>(null) }
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val menuScroll = rememberScrollState()
    val toMenu = { page = null }
    BackHandler(page != null, toMenu)
    when (page) {
        SettingsPage.ABOUT -> return AboutScreen(toMenu)
        SettingsPage.ANALYSIS -> return AnalysisExportScreen(exportableRides, actions.exportAnalysis, toMenu)
        SettingsPage.WHATS_NEW -> return WhatsNewScreen(toMenu)
        else -> Unit
    }
    val edited = draft.edited()
    val isChanged = edited.getOrNull() != settings || draft.intensityPercent.intValue != intensity.percent

    // A page of its own for each, or they would share how far they are scrolled.
    key(page) {
        Page(
            title = stringResource(if (page == SettingsPage.SOURCE) sources[selected].title else page?.title ?: R.string.settings),
            onBack = if (page == null) actions.back else toMenu,
            bottomAction = {
                if (page?.hasInput == true || isChanged) {
                    edited.exceptionOrNull()?.let { Quiet(resources.explain(it, R.string.enter_ftp)) }
                    if (page == null && edited.isSuccess) Quiet(stringResource(R.string.not_saved))
                    PrimaryButton(stringResource(R.string.save), Modifier.fillMaxWidth(), edited.isSuccess) {
                        edited.onSuccess { actions.save(it, draft.intensityPercent.intValue) }
                    }
                }
            },
            scroll = if (page == null) menuScroll else rememberScrollState(),
        ) {
            when (page) {
                null -> Menu(sources) { target, index ->
                    page = target
                    selected = index
                }
                SettingsPage.RIDER -> RiderPage(draft)
                SettingsPage.TRAINING -> TrainingPage(draft, intensity.comebackPercent, actions.endComeback)
                SettingsPage.RIDE -> RidePage(draft)
                SettingsPage.ROUTES -> RoutesPage(draft)
                SettingsPage.HEALTH -> HealthSection(health, actions.health)
                SettingsPage.SOURCE -> SourceSection(sources[selected]) { fetch(selected) }
                SettingsPage.BACKUP -> BackupPage(actions)
                SettingsPage.ABOUT, SettingsPage.ANALYSIS, SettingsPage.WHATS_NEW -> Unit
            }
        }
    }
}

@Composable
private fun Menu(sources: List<SourceSetting>, open: (SettingsPage, Int) -> Unit) = Column {
    val version = installedVersion()?.let { stringResource(R.string.version, it) }.orEmpty()
    SettingsPage.entries.forEach { page ->
        val detail = page.detail?.let { stringResource(it) } ?: version
        if (page == SettingsPage.SOURCE) {
            sources.forEachIndexed { index, source ->
                EntryRow(stringResource(source.title), detail, { open(page, index) }, page.icon)
            }
        } else {
            EntryRow(stringResource(page.title), detail, { open(page, 0) }, page.icon)
        }
    }
}
