package io.github.tobiwan88.biketrainer

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tobiwan88.biketrainer.home.HomeRoute
import io.github.tobiwan88.biketrainer.home.HomeViewModel
import io.github.tobiwan88.biketrainer.ride.ActiveRideRoute
import io.github.tobiwan88.biketrainer.ui.theme.BikeTrainerTheme
import kotlin.system.exitProcess

class MainActivity : ComponentActivity() {
    private val viewModel: HomeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        drawBehindSystemBars(isRiding = false)
        setContent {
            val activeRide by viewModel.activeRide.collectAsStateWithLifecycle()
            val isRiding = activeRide != null
            LaunchedEffect(isRiding) {
                keepScreenOn(isRiding)
                drawBehindSystemBars(isRiding)
            }
            LaunchedEffect(Unit) {
                viewModel.messages.collect { Toast.makeText(this@MainActivity, it, Toast.LENGTH_LONG).show() }
            }
            BikeTrainerTheme {
                activeRide?.let { ActiveRideRoute(it, viewModel::stopRide) } ?: HomeRoute(viewModel, ::restartApp)
            }
        }
    }

    /** The status bar lies on the bright instruction band during a ride and on black everywhere else. */
    private fun drawBehindSystemBars(isRiding: Boolean) {
        val onBlack = SystemBarStyle.dark(Color.TRANSPARENT)
        val onInstructionBand = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(if (isRiding) onInstructionBand else onBlack, navigationBarStyle = onBlack)
    }

    private fun keepScreenOn(isOn: Boolean) {
        val flag = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        if (isOn) window.addFlags(flag) else window.clearFlags(flag)
    }

    private fun restartApp() {
        startActivity(Intent.makeRestartActivityTask(componentName))
        exitProcess(0)
    }
}
