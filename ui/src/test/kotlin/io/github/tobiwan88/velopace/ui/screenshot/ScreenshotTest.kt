package io.github.tobiwan88.velopace.ui.screenshot

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import io.github.tobiwan88.velopace.domain.PastRide
import io.github.tobiwan88.velopace.domain.RiderSettings
import io.github.tobiwan88.velopace.domain.Route
import io.github.tobiwan88.velopace.domain.RoutePoint
import io.github.tobiwan88.velopace.domain.StepTarget.FreeRide
import io.github.tobiwan88.velopace.domain.StepTarget.FtpPercent
import io.github.tobiwan88.velopace.domain.TrainingPlan
import io.github.tobiwan88.velopace.domain.Workout
import io.github.tobiwan88.velopace.domain.WorkoutStep
import io.github.tobiwan88.velopace.ui.chart.MapBackdrop
import io.github.tobiwan88.velopace.ui.theme.VeloPaceTheme
import java.io.File
import java.time.LocalDate
import kotlin.math.sin
import kotlin.test.assertNotNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import org.junit.Rule
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/** Renders screens with realistic data into build/screenshots. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = PORTRAIT)
abstract class ScreenshotTest {
    /** Added to each test's screen, and the folder its pictures go to. */
    protected open val language: String? = null

    /** The system's font size, 1 being its default. */
    protected open val fontScale = 1f

    /** Checks what a picture alone would not tell. */
    protected open fun inspect() {}

    /** Before the screen is created, or it would start in English. */
    @get:Rule(order = 0)
    val inLanguage = object : ExternalResource() {
        override fun before() {
            language?.let { RuntimeEnvironment.setQualifiers("+$it") }
            RuntimeEnvironment.setFontScale(fontScale)
        }
    }

    @get:Rule(order = 1)
    val compose = createComposeRule()

    protected fun text(id: Int, vararg arguments: Any) =
        RuntimeEnvironment.getApplication().getString(id, *arguments)

    protected val intervals = Workout(
        "4 × 4 min VO₂max",
        listOf(WorkoutStep(10.minutes, FtpPercent(45.0, 75.0))) +
            List(4) { listOf(WorkoutStep(4.minutes, FtpPercent(110.0)), WorkoutStep(3.minutes, FtpPercent(50.0))) }.flatten() +
            WorkoutStep(8.minutes, FtpPercent(65.0, 40.0)),
    )

    protected val sweetSpot = Workout(
        "Sweet spot 2 × 20",
        listOf(
            WorkoutStep(8.minutes, FtpPercent(50.0, 75.0)),
            WorkoutStep(20.minutes, FtpPercent(90.0)),
            WorkoutStep(5.minutes, FtpPercent(55.0)),
            WorkoutStep(20.minutes, FtpPercent(90.0)),
            WorkoutStep(7.minutes, FreeRide),
        ),
    )

    protected val route = Route(
        "Albula from Filisur",
        (0..160).map {
            val latitude = 46.6 + 0.0004 * it + 0.006 * sin(it / 11.0)
            val longitude = 9.6 + 0.0009 * it + 0.008 * sin(it / 6.0)
            RoutePoint(latitude, longitude, it * 100.0, 1000 + it * 7.5 + 60 * sin(it / 9.0))
        },
    )

    protected val planSettings = RiderSettings(ftpWatts = 250, weightKg = 75.0, minutesPerRide = 60)

    protected val planStart = LocalDate.of(2027, 1, 4)

    protected fun startedPlan(weeks: Int) = TrainingPlan.of(planSettings, planStart, weeks)

    /** Week 1 done, one ride in week 2. */
    protected val planRides = listOf(
        PastRide(planStart, hardSeconds = 900),
        PastRide(planStart.plusDays(2), hardSeconds = 0),
        PastRide(planStart.plusDays(4), hardSeconds = 900),
        PastRide(planStart.plusDays(7), hardSeconds = 900),
    )

    protected fun type(label: Int, typed: String) = compose.onNodeWithText(text(label)).performTextInput(typed)

    protected fun tap(label: Int) = compose.onNodeWithText(text(label)).performClick()

    /** Scrolls first: a tap on something below the fold is lost. */
    protected fun tick(label: Int) = compose.onNodeWithText(text(label)).performScrollTo().performClick()

    /** Stands in for the online map, which cannot run here. */
    protected val fakeMap = fakeBackdrop(isTopo = false)

    protected fun fakeBackdrop(isTopo: Boolean) =
        MapBackdrop(isTopo) { _, modifier -> Box(modifier.background(Color(0xFF17222E))) }

    protected fun capture(
        name: String,
        tap: String? = null,
        scrollTo: String? = null,
        before: () -> Unit = {},
        dialog: Boolean = false,
        content: @Composable () -> Unit,
    ) {
        compose.setContent { VeloPaceTheme(content) }
        before()
        // A text field in a dialog never counts as idle here: the clock is stepped by hand, and the
        // dialog's window is drawn directly, because capturing it would wait for idle.
        if (dialog) compose.mainClock.autoAdvance = false
        tap?.let { compose.onAllNodesWithText(it).onFirst().performClick() }
        if (dialog) {
            compose.mainClock.advanceTimeBy(1_000)
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1))
        }
        scrollTo?.let { compose.onNodeWithText(it).performScrollTo() }
        snapshot(name, dialog)
    }

    protected fun snapshot(name: String, dialog: Boolean = false) {
        if (java.lang.Boolean.getBoolean("velopace.skipPictures")) {
            compose.waitForIdle()
            inspect()
            return
        }
        val size = fontScale.takeIf { it != 1f }?.let { "font-${(it * 100).toInt()}" }
        val folder = listOfNotNull("build/screenshots", language?.substringBefore('-'), size).joinToString("/")
        val file = File("$folder/$name.png").apply { parentFile?.mkdirs() }
        val picture = if (dialog) drawDialog() else compose.onRoot().captureToImage().asAndroidBitmap()
        file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        inspect()
    }

    protected fun drawDialog(): Bitmap {
        val window = assertNotNull(ShadowDialog.getLatestDialog()?.window).decorView
        return Bitmap.createBitmap(window.width, window.height, Bitmap.Config.ARGB_8888).also { window.draw(Canvas(it)) }
    }
}

internal const val GERMAN = "de-rDE"

internal const val PORTRAIT = "w412dp-h892dp-port-xhdpi"
internal const val LANDSCAPE = "w892dp-h412dp-land-xhdpi"
internal const val SMALL_PHONE = "w360dp-h640dp-port-xhdpi"
internal const val MEDIUM_PHONE = "w360dp-h700dp-port-xhdpi"
internal const val NARROW_PHONE = "w360dp-h800dp-port-xhdpi"
internal const val SMALL_LANDSCAPE = "w640dp-h360dp-land-xhdpi"
/** A landscape phone once the system bars are taken off. */
internal const val LOW_LANDSCAPE = "w914dp-h340dp-land-xhdpi"
internal const val TABLET_PORTRAIT = "w800dp-h1280dp-port-xhdpi"
internal const val TABLET_LANDSCAPE = "w1280dp-h800dp-land-xhdpi"
