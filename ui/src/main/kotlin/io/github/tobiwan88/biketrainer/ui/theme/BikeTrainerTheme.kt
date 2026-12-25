package io.github.tobiwan88.biketrainer.ui.theme

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle

@Composable
fun BikeTrainerTheme(content: @Composable () -> Unit) {
    MaterialTheme(Colors) {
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

/** Condensed digits stay readable at arm's length; equal widths keep live values from jumping. */
internal val NumberStyle = TextStyle(
    fontFamily = FontFamily(
        Font(DeviceFontFamilyName("sans-serif-condensed"), FontWeight.Medium),
        Font(DeviceFontFamilyName("sans-serif-condensed"), FontWeight.Bold),
    ),
    fontWeight = FontWeight.Medium,
    fontFeatureSettings = "tnum",
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
)
