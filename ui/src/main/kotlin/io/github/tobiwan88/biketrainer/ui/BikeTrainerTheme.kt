package io.github.tobiwan88.biketrainer.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

@Composable
fun BikeTrainerTheme(content: @Composable () -> Unit) {
    MaterialTheme(HighContrastColors) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background, content = content)
    }
}

private val HighContrastColors = darkColorScheme(
    background = Color.Black,
    onBackground = Color.White,
    primary = Color.Yellow,
    onPrimary = Color.Black,
)
