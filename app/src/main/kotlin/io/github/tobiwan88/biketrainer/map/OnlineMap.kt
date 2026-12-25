package io.github.tobiwan88.biketrainer.map

import android.content.Context
import android.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.tobiwan88.biketrainer.ui.chart.MapBackdrop
import io.github.tobiwan88.biketrainer.ui.chart.MapCamera
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.offline.OfflineManager

/** The map behind routes, or none unless the rider opted in, so that the app stays offline. */
fun mapBackdrop(isOptedIn: Boolean): MapBackdrop? =
    if (isOptedIn) { camera, modifier -> OpenFreeMap(camera, modifier) } else null

/** Removes the tiles loaded so far: they show where the rider's routes are. */
suspend fun forgetMapTiles(context: Context) {
    MapLibre.getInstance(context)
    suspendCoroutine { done ->
        OfflineManager.getInstance(context).clearAmbientCache(
            object : OfflineManager.FileSourceCallback {
                override fun onSuccess() = done.resume(Unit)

                override fun onError(message: String) = done.resumeWithException(IOException(message))
            },
        )
    }
}

/** Composing this is the only thing in the app that uses the network. */
@Composable
private fun OpenFreeMap(camera: MapCamera, modifier: Modifier) {
    val context = LocalContext.current
    val mapView = remember {
        MapLibre.getInstance(context)
        val options = MapLibreMapOptions.createFromAttributes(context)
            .textureMode(true)
            .foregroundLoadColor(Color.BLACK)
            .attributionEnabled(false)
            .logoEnabled(false)
            .compassEnabled(false)
        MapView(context, options).apply {
            getMapAsync { map ->
                map.uiSettings.setAllGesturesEnabled(false)
                map.setStyle(STYLE_URL)
            }
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(mapView, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_CREATE -> mapView.onCreate(null)
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) mapView.onPause()
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) mapView.onStop()
            mapView.onDestroy()
        }
    }
    AndroidView({ mapView }, modifier) { view ->
        view.getMapAsync { map ->
            map.cameraPosition = CameraPosition.Builder()
                .target(LatLng(camera.latitude, camera.longitude))
                .zoom(camera.zoom)
                .build()
        }
    }
}

private const val STYLE_URL = "https://tiles.openfreemap.org/styles/dark"
