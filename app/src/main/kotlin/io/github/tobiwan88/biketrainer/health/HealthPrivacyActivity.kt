package io.github.tobiwan88.biketrainer.health

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.tobiwan88.biketrainer.ui.home.AboutScreen
import io.github.tobiwan88.biketrainer.ui.theme.BikeTrainerTheme

/** What Health Connect opens to show why the app asks for access. */
class HealthPrivacyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val onBlack = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(onBlack, navigationBarStyle = onBlack)
        setContent { BikeTrainerTheme { AboutScreen(::finish) } }
    }
}
