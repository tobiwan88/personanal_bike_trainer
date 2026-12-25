package io.github.tobiwan88.biketrainer.home

import android.Manifest.permission.BLUETOOTH_CONNECT
import android.Manifest.permission.BLUETOOTH_SCAN
import android.app.Application
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.tobiwan88.biketrainer.BikeTrainerApplication
import io.github.tobiwan88.biketrainer.domain.Ride
import io.github.tobiwan88.biketrainer.domain.RiderSettings
import io.github.tobiwan88.biketrainer.domain.Trainer
import io.github.tobiwan88.biketrainer.fit.FitActivity
import io.github.tobiwan88.biketrainer.ftms.FtmsTrainer
import io.github.tobiwan88.biketrainer.ftms.GattFtmsTransport
import io.github.tobiwan88.biketrainer.gatt.BluetoothPeripheral
import io.github.tobiwan88.biketrainer.gatt.BluetoothScanner
import io.github.tobiwan88.biketrainer.heartrate.HeartRateStrap
import io.github.tobiwan88.biketrainer.ride.ActiveRide
import io.github.tobiwan88.biketrainer.route.GpxParser
import io.github.tobiwan88.biketrainer.route.GradeSettings
import io.github.tobiwan88.biketrainer.route.RouteRide
import io.github.tobiwan88.biketrainer.simulator.SimulatedFtmsTransport
import io.github.tobiwan88.biketrainer.storage.backup.DatabaseBackup
import io.github.tobiwan88.biketrainer.storage.route.add
import io.github.tobiwan88.biketrainer.storage.route.load
import io.github.tobiwan88.biketrainer.storage.session.SessionEntity
import io.github.tobiwan88.biketrainer.storage.session.recordedSamples
import io.github.tobiwan88.biketrainer.storage.settings.observeSettings
import io.github.tobiwan88.biketrainer.storage.settings.saveSettings
import io.github.tobiwan88.biketrainer.storage.workout.add
import io.github.tobiwan88.biketrainer.storage.workout.load
import io.github.tobiwan88.biketrainer.ui.DeviceSearch
import io.github.tobiwan88.biketrainer.ui.HomeContent
import io.github.tobiwan88.biketrainer.ui.ListEntry
import io.github.tobiwan88.biketrainer.ui.NearbyDevice
import io.github.tobiwan88.biketrainer.workout.WorkoutRide
import io.github.tobiwan88.biketrainer.workout.file.ErgParser
import io.github.tobiwan88.biketrainer.workout.file.ZwoParser
import java.io.IOException
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class HomeDestination { HOME, TRAINER, STRAP, SETTINGS }

sealed interface SettingsState {
    data object Loading : SettingsState
    data class Loaded(val settings: RiderSettings?) : SettingsState
}

class HomeViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as BikeTrainerApplication
    private val database = app.database
    private val rides = app.rideController
    private val devices = DevicePreferences(application)
    private val scanner = BluetoothScanner(application)
    private val backup = DatabaseBackup(application, database)

    val activeRide = rides.active

    private val mutableDestination = MutableStateFlow(HomeDestination.HOME)
    val destination: StateFlow<HomeDestination> = mutableDestination.asStateFlow()

    private val messageQueue = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = messageQueue.receiveAsFlow()

    val settings: StateFlow<SettingsState> = database.riderSettings().observeSettings()
        .map(SettingsState::Loaded)
        .stateIn(viewModelScope, SharingStarted.Eagerly, SettingsState.Loading)

    val content: StateFlow<HomeContent> = combine(
        devices.trainer.device,
        devices.strap.device,
        database.workouts().observeAll(),
        database.routes().observeAll(),
        database.sessions().observeFinished(),
    ) { trainer, strap, workouts, routes, sessions ->
        HomeContent(
            trainerName = trainer?.name,
            strapName = strap?.name,
            workouts = listOf(ListEntry(null, starterWorkout.name, "${starterWorkout.duration}")) +
                workouts.map { ListEntry(it.id, it.name, "") },
            routes = routes.map { ListEntry(it.id, it.name, "%.1f km · %.0f m".format(it.distanceMeters / 1000, it.ascentMeters)) },
            sessions = sessions.map { ListEntry(it.id, it.title, it.describe()) },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), HomeContent())

    fun navigateTo(destination: HomeDestination) {
        mutableDestination.value = destination
    }

    fun searchTrainers(): Flow<DeviceSearch> = search { scanner.trainers() }

    fun searchStraps(): Flow<DeviceSearch> = search { scanner.heartRateMonitors() }

    fun selectTrainer(device: NearbyDevice?) {
        devices.trainer.remember(device)
        navigateTo(HomeDestination.HOME)
    }

    fun selectStrap(device: NearbyDevice?) {
        devices.strap.remember(device)
        navigateTo(HomeDestination.HOME)
    }

    fun saveSettings(settings: RiderSettings) = launchReporting {
        database.riderSettings().saveSettings(settings)
        navigateTo(HomeDestination.HOME)
    }

    fun rideWorkout(entry: ListEntry) = launchReporting {
        val settings = currentSettings() ?: return@launchReporting
        val workout = entry.id?.let { database.workouts().load(it) } ?: starterWorkout
        startRide(entry.title, settings, workoutId = entry.id) { WorkoutRide(it, workout, settings.ftpWatts) }
    }

    fun rideRoute(entry: ListEntry) = launchReporting {
        val settings = currentSettings() ?: return@launchReporting
        val routeId = entry.id ?: return@launchReporting
        val route = database.routes().load(routeId) ?: return@launchReporting
        val gradeSettings = GradeSettings(
            difficultyPercent = settings.trainerDifficultyPercent,
            smoothingMeters = settings.gradeSmoothingMeters,
            maxGradePercent = settings.maxGradePercent,
        )
        startRide(entry.title, settings, routeId = routeId) { RouteRide(it, route, settings.weightKg, gradeSettings) }
    }

    fun stopRide() = rides.stop()

    fun deleteWorkout(id: Long) = launchReporting { database.workouts().delete(id) }

    fun deleteRoute(id: Long) = launchReporting { database.routes().delete(id) }

    fun deleteSession(id: Long) = launchReporting { database.sessions().delete(id) }

    fun importFile(document: Uri) = launchReporting {
        val ftpWatts = currentSettings()?.ftpWatts ?: return@launchReporting
        withContext(Dispatchers.IO) {
            val fileName = displayName(document)
            val name = fileName.substringBeforeLast('.')
            val importedAtMs = System.currentTimeMillis()
            val input = app.contentResolver.openInputStream(document) ?: throw IOException("File cannot be read")
            input.use {
                when (fileName.substringAfterLast('.').lowercase()) {
                    "zwo" -> database.workouts().add(ZwoParser.parse(it, name), importedAtMs)
                    "erg", "mrc" -> {
                        val text = it.bufferedReader().readText()
                        database.workouts().add(ErgParser.parse(text, name, ftpWatts), importedAtMs)
                    }
                    "gpx" -> database.routes().add(GpxParser.parse(it, name), importedAtMs)
                    else -> throw IllegalArgumentException("Unsupported file type: $fileName")
                }
            }
        }
    }

    fun exportSession(sessionId: Long, document: Uri) = launchReporting {
        val session = database.sessions().find(sessionId) ?: return@launchReporting
        val samples = database.sessions().recordedSamples(sessionId)
        withContext(Dispatchers.IO) {
            val isVirtualRoute = samples.any { it.distanceMeters != null }
            val file = FitActivity.encode(samples, session.ftpWatts, isVirtualRoute)
            val output = app.contentResolver.openOutputStream(document, "wt") ?: throw IOException("File cannot be written")
            output.use { it.write(file) }
        }
    }

    fun exportBackup(document: Uri) = launchReporting { backup.exportTo(document) }

    fun restoreBackup(document: Uri, onStaged: () -> Unit) = launchReporting {
        backup.stageRestoreFrom(document)
        onStaged()
    }

    private suspend fun currentSettings(): RiderSettings? = database.riderSettings().observeSettings().first()

    private fun startRide(
        title: String,
        settings: RiderSettings,
        workoutId: Long? = null,
        routeId: Long? = null,
        createRide: (Trainer) -> Ride,
    ) {
        val trainerAddress = devices.trainer.device.value?.address
        val transport = trainerAddress?.let { GattFtmsTransport(app, it) } ?: SimulatedFtmsTransport()
        val trainer = FtmsTrainer(transport)
        val strap = devices.strap.device.value?.let { HeartRateStrap(app, it.address) }
        rides.start(
            ActiveRide(createRide(trainer), trainer, strap),
            SessionEntity(
                title = title,
                startedAtMs = System.currentTimeMillis(),
                workoutId = workoutId,
                routeId = routeId,
                ftpWatts = settings.ftpWatts,
                weightKg = settings.weightKg,
            ),
        )
    }

    private fun search(scan: () -> Flow<List<BluetoothPeripheral>>): Flow<DeviceSearch> {
        val isPermitted = listOf(BLUETOOTH_SCAN, BLUETOOTH_CONNECT).all { app.checkSelfPermission(it) == PERMISSION_GRANTED }
        if (!isPermitted) return flowOf(DeviceSearch.PermissionMissing)
        return scan()
            .map<_, DeviceSearch> { found -> DeviceSearch.Searching(found.map { NearbyDevice(it.address, it.name) }) }
            .catch { emit(DeviceSearch.Failed(it.message ?: "Bluetooth search failed")) }
    }

    private fun displayName(document: Uri): String {
        val columns = arrayOf(OpenableColumns.DISPLAY_NAME)
        return app.contentResolver.query(document, columns, null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
            ?: throw IOException("File has no name")
    }

    private fun launchReporting(action: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                action()
            } catch (e: IOException) {
                messageQueue.send(e.message ?: "File access failed")
            } catch (e: IllegalArgumentException) {
                messageQueue.send(e.message ?: "Invalid file")
            }
        }
    }
}

private fun SessionEntity.describe(): String {
    val date = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(startedAtMs))
    val minutes = ((endedAtMs ?: startedAtMs) - startedAtMs).milliseconds.inWholeSeconds / 60.0
    return "$date · ${minutes.roundToInt()} min"
}
