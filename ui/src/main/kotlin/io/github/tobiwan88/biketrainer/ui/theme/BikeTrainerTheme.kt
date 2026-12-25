package io.github.tobiwan88.biketrainer.ui.theme

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import io.github.tobiwan88.biketrainer.ui.R

@Composable
fun BikeTrainerTheme(content: @Composable () -> Unit) {
    MaterialTheme(Colors, typography = Typography) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background, content = content)
    }
}

/** Color is reserved for training zones, so everything else stays neutral. */
private val Colors = darkColorScheme(
    background = Color.Black,
    onBackground = Color(0xFFF4F4F2),
    surface = Color.Black,
    onSurface = Color(0xFFF4F4F2),
    onSurfaceVariant = Color(0xFFA6A9AD),
    surfaceContainer = Color(0xFF1D1F22),
    surfaceContainerHigh = Color(0xFF1D1F22),
    outline = Color(0xFF6B6F75),
    outlineVariant = Color(0xFF2C2F33),
    primary = Color(0xFFF4F4F2),
    onPrimary = Color.Black,
    error = Color(0xFFFF8A80),
)

@OptIn(ExperimentalTextApi::class)
private val RobotoCondensed = FontFamily(
    Font(
        R.font.roboto_condensed,
        FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(FontWeight.Medium.weight)),
    ),
)

/** Condensed digits stay readable at arm's length; equal widths keep live values from jumping. */
internal val NumberStyle = condensed().copy(fontFeatureSettings = "tnum")

/** Condensed for everything read during a ride or scanned in a list, regular only for sentences. */
private val Typography = Typography().run {
    copy(
        displayMedium = condensed(56.sp),
        headlineMedium = condensed(34.sp),
        headlineSmall = condensed(28.sp),
        titleLarge = condensed(22.sp),
        titleMedium = condensed(20.sp),
        labelLarge = condensed(20.sp),
        bodyMedium = bodyMedium.copy(fontSize = 16.sp, lineHeight = 22.sp),
        bodySmall = bodySmall.copy(fontSize = 14.sp, lineHeight = 19.sp),
    )
}

private fun condensed(size: TextUnit = TextUnit.Unspecified) = TextStyle(
    fontFamily = RobotoCondensed,
    fontWeight = FontWeight.Medium,
    fontSize = size,
    lineHeight = if (size.isSpecified) size * 1.15f else TextUnit.Unspecified,
)
