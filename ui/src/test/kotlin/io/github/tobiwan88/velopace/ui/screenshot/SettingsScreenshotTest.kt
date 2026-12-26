package io.github.tobiwan88.velopace.ui.screenshot

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextClearance
import io.github.tobiwan88.velopace.domain.HealthAccess
import io.github.tobiwan88.velopace.domain.RiderSettings
import io.github.tobiwan88.velopace.ui.R
import io.github.tobiwan88.velopace.ui.home.AboutScreen
import io.github.tobiwan88.velopace.ui.home.DevicePickerActions
import io.github.tobiwan88.velopace.ui.home.DevicePickerScreen
import io.github.tobiwan88.velopace.ui.home.DeviceSearch
import io.github.tobiwan88.velopace.ui.home.ExportableRides
import io.github.tobiwan88.velopace.ui.home.HealthAvailability
import io.github.tobiwan88.velopace.ui.home.HealthSetting
import io.github.tobiwan88.velopace.ui.home.IntensitySetting
import io.github.tobiwan88.velopace.ui.home.NearbyDevice
import io.github.tobiwan88.velopace.ui.home.OnboardingActions
import io.github.tobiwan88.velopace.ui.home.OnboardingScreen
import io.github.tobiwan88.velopace.ui.home.SessionEntry
import io.github.tobiwan88.velopace.ui.home.SettingsActions
import io.github.tobiwan88.velopace.ui.home.SettingsScreen
import io.github.tobiwan88.velopace.ui.home.SourceSetting
import java.time.LocalDate
import kotlin.test.Test
import org.robolectric.annotation.Config

open class SettingsScreenshotTest : ScreenshotTest() {
    @Test fun settingsTopoMap() = capture(
        "settings-topo-map",
        scrollTo = text(R.string.topo_map),
        before = { tick(R.string.routes_and_map) },
    ) {
        Settings(RiderSettings(ftpWatts = 250, weightKg = 75.0, onlineMap = true))
    }

    @Test fun settingsReminders() = capture("settings-reminders", before = { tick(R.string.ride_and_sounds) }) {
        Settings()
    }

    @Test fun settingsEasingBack() = capture(
        "settings-easing-back",
        scrollTo = text(R.string.end_easing_back),
        before = { tick(R.string.training) },
    ) {
        Settings(intensity = IntensitySetting(percent = 100, comebackPercent = 95))
    }

    private fun settingsWithHealth(name: String, health: HealthSetting) =
        capture(name, before = { tick(R.string.health_connect) }) { Settings(health = health) }

    @Test fun garmin() = capture("garmin", before = { tick(R.string.garmin_title) }) { Settings() }

    @Test fun garminActive() = capture("garmin-active", before = { tick(R.string.garmin_title) }) {
        Settings(source = garminSource(isActive = true))
    }

    @Test fun settingsHealthOff() = settingsWithHealth("settings-health-off", HealthSetting(HealthAvailability.AVAILABLE))

    @Test fun settingsHealthOn() = settingsWithHealth(
        "settings-health-on",
        HealthSetting(HealthAvailability.AVAILABLE, isOn = true, setOf(HealthAccess.EXERCISE, HealthAccess.SLEEP)),
    )

    @Test fun settingsHealthMissing() =
        settingsWithHealth("settings-health-missing", HealthSetting(HealthAvailability.UNSUPPORTED))

    @Test fun settingsRouteRides() = capture("settings-route-rides", before = { tick(R.string.routes_and_map) }) {
        Settings()
    }

    @Test fun trainerPicker() = capture("trainer-picker") {
        DevicePickerScreen(
            title = text(R.string.choose_trainer),
            hint = text(R.string.search_trainer_hint),
            withoutDevice = text(R.string.simulated_trainer),
            search = DeviceSearch.Searching(listOf(NearbyDevice("C4:12:9A:03:77:1E", "DIRETO XR 0412"))),
            actions = DevicePickerActions({}, {}, {}),
        )
    }

    @Test fun onboarding() = capture("onboarding-rider") { Onboarding() }

    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun onboardingSmallPhone() = capture("onboarding-rider-small") { Onboarding() }

    @Test fun onboardingFtpUnknown() = capture("onboarding-ftp-unknown", before = {
        type(R.string.weight_kg, "72")
        tick(R.string.ftp_unknown)
    }) { Onboarding() }

    @Test fun onboardingTraining() = capture("onboarding-training", before = {
        type(R.string.weight_kg, "72")
        type(R.string.ftp_watts, "230")
        tap(R.string.next)
    }) { Onboarding() }

    @Test fun onboardingDevices() = capture("onboarding-devices", before = {
        type(R.string.weight_kg, "72")
        tick(R.string.ftp_unknown)
        tap(R.string.next)
        tap(R.string.next)
    }) { Onboarding() }

    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun onboardingDevicesSmallPhone() = capture("onboarding-devices-small", before = {
        type(R.string.weight_kg, "72")
        tick(R.string.ftp_unknown)
        tap(R.string.next)
        tap(R.string.next)
    }) { Onboarding() }

    @Composable
    private fun Onboarding() = OnboardingScreen(null, null, OnboardingActions({}, {}, {}, { _, _ -> }))

    @Test fun about() = capture("about") { AboutScreen {} }

    @Test fun settings() = capture("settings") { Settings() }

    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun settingsSmallPhone() = capture("settings-small") { Settings() }

    @Test
    @Config(qualifiers = SMALL_LANDSCAPE)
    fun settingsSmallLandscape() = capture("settings-small-landscape") { Settings() }

    @Test fun settingsRider() = capture("settings-rider", before = { tick(R.string.rider_profile) }) { Settings() }

    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun settingsRiderSmallPhone() =
        capture("settings-rider-small", before = { tick(R.string.rider_profile) }) { Settings() }

    @Test fun settingsTraining() = capture("settings-training", before = { tick(R.string.training) }) { Settings() }

    @Test
    @Config(qualifiers = SMALL_LANDSCAPE)
    fun settingsTrainingSmallLandscape() =
        capture("settings-training-small-landscape", before = { tick(R.string.training) }) { Settings() }

    @Test fun settingsBackup() = capture("settings-backup", before = { tick(R.string.backup) }) { Settings() }

    @Test fun settingsUnsaved() = capture("settings-unsaved", before = {
        tick(R.string.ride_and_sounds)
        tick(R.string.fan_reminder)
        tap(R.string.back)
    }) { Settings() }

    @Test fun settingsUnusable() = capture("settings-unusable", before = {
        tick(R.string.rider_profile)
        compose.onNodeWithText(text(R.string.ftp_watts)).performTextClearance()
        tap(R.string.back)
    }) { Settings() }

    @Test fun analysisExport() = analysis("analysis-export")

    @Test fun analysisExportBottom() = analysis("analysis-export-bottom", scrollTo = text(R.string.analysis_distance_hint))

    @Test fun analysisExportOneRide() = analysis("analysis-export-one-ride") { tap(R.string.analysis_one_ride) }

    @Test fun analysisExportWithoutHeartRate() = analysis(
        "analysis-export-without-heart-rate",
        scrollTo = text(R.string.analysis_distance_hint),
    ) { tick(R.string.analysis_include_heart_rate) }

    @Test fun analysisExportNoRides() = analysis("analysis-export-no-rides", rides = emptyList())

    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun analysisExportSmallPhone() = analysis("analysis-export-small") { tap(R.string.analysis_one_ride) }

    @Test
    @Config(qualifiers = SMALL_LANDSCAPE)
    fun analysisExportSmallLandscape() = analysis("analysis-export-small-landscape")

    private fun analysis(
        name: String,
        rides: List<SessionEntry> = exportable,
        scrollTo: String? = null,
        then: () -> Unit = {},
    ) = capture(name, scrollTo = scrollTo, before = {
        tick(R.string.analysis_export)
        then()
    }) { Settings(rides = ExportableRides(rides, today)) }

    private val today = LocalDate.of(2026, 12, 26)

    private val exportable = List(14) {
        val day = today.minusDays(4L * it)
        val title = listOf(sweetSpot.name, route.name, intervals.name, "Free ride")[it % 4]
        SessionEntry(it + 1L, title, day, "${day.dayOfMonth}.${day.monthValue}.${day.year}", (45L + it) * 60)
    }

    @Test fun whatsNew() = capture("whats-new", before = { tick(R.string.whats_new) }) { Settings() }

    @Test
    @Config(qualifiers = SMALL_LANDSCAPE)
    fun whatsNewSmallLandscape() =
        capture("whats-new-small-landscape", before = { tick(R.string.whats_new) }) { Settings() }

    @Composable
    private fun Settings(
        settings: RiderSettings = RiderSettings(ftpWatts = 250, weightKg = 75.0),
        intensity: IntensitySetting = IntensitySetting(),
        health: HealthSetting = HealthSetting(),
        source: SourceSetting = garminSource(),
        rides: ExportableRides = ExportableRides(),
    ) = SettingsScreen(
        settings,
        SettingsActions({ _, _ -> }, {}, {}, {}),
        intensity,
        health,
        listOf(source),
        exportableRides = rides,
    )

    private fun garminSource(isActive: Boolean = false) =
        SourceSetting(R.string.garmin_title, R.string.source_terms, R.string.privacy_garmin, active = isActive)
}

/** The same screens in German, where words are longer. */
class GermanSettingsScreenshotTest : SettingsScreenshotTest() {
    override val language = GERMAN
}
