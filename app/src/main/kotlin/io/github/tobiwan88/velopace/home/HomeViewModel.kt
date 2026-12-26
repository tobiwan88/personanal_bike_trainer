package io.github.tobiwan88.velopace.home

import android.Manifest.permission.BLUETOOTH_CONNECT
import android.Manifest.permission.BLUETOOTH_SCAN
import android.app.Application
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.tobiwan88.velopace.VeloPaceApplication
import io.github.tobiwan88.velopace.domain.Condition
import io.github.tobiwan88.velopace.domain.FtpTest
import io.github.tobiwan88.velopace.domain.InputException
import io.github.tobiwan88.velopace.domain.Problem
import io.github.tobiwan88.velopace.domain.Ride
import io.github.tobiwan88.velopace.domain.RiderSettings
import io.github.tobiwan88.velopace.domain.Route
import io.github.tobiwan88.velopace.domain.Trainer
import io.github.tobiwan88.velopace.domain.TrainingPlan
import io.github.tobiwan88.velopace.domain.TrainingWeek
import io.github.tobiwan88.velopace.fit.FitActivity
import io.github.tobiwan88.velopace.ftms.FtmsTrainer
import io.github.tobiwan88.velopace.ftms.GattFtmsTransport
import io.github.tobiwan88.velopace.gatt.BluetoothPeripheral
import io.github.tobiwan88.velopace.gatt.BluetoothScanner
import io.github.tobiwan88.velopace.health.HealthConnect
import io.github.tobiwan88.velopace.heartrate.HeartRateStrap
import io.github.tobiwan88.velopace.map.forgetMapTiles
import io.github.tobiwan88.velopace.profile.RiderProfile
import io.github.tobiwan88.velopace.ride.ActiveRide
import io.github.tobiwan88.velopace.route.GradeSettings
import io.github.tobiwan88.velopace.route.RouteRide
import io.github.tobiwan88.velopace.simulator.SimulatedFtmsTransport
import io.github.tobiwan88.velopace.storage.backup.DatabaseBackup
import io.github.tobiwan88.velopace.storage.plan.savePlan
import io.github.tobiwan88.velopace.storage.route.RouteEntity
import io.github.tobiwan88.velopace.storage.route.add
import io.github.tobiwan88.velopace.storage.route.load
import io.github.tobiwan88.velopace.storage.session.SessionEntity
import io.github.tobiwan88.velopace.storage.session.observeBestWatts
import io.github.tobiwan88.velopace.storage.session.profilePercents
import io.github.tobiwan88.velopace.storage.session.recordedSamples
import io.github.tobiwan88.velopace.storage.settings.CheckInEntity
import io.github.tobiwan88.velopace.storage.settings.observeFtpHistory
import io.github.tobiwan88.velopace.storage.settings.observeSettings
import io.github.tobiwan88.velopace.storage.workout.add
import io.github.tobiwan88.velopace.storage.workout.load
import io.github.tobiwan88.velopace.storage.workout.update
import io.github.tobiwan88.velopace.training.TrainingState
import io.github.tobiwan88.velopace.training.WorkoutIntensity
import io.github.tobiwan88.velopace.training.dayOf
import io.github.tobiwan88.velopace.training.ftpTestEntries
import io.github.tobiwan88.velopace.training.observeCurrentDay
import io.github.tobiwan88.velopace.training.observeTraining
import io.github.tobiwan88.velopace.ui.R
import io.github.tobiwan88.velopace.ui.component.explain
import io.github.tobiwan88.velopace.ui.component.workoutTitle
import io.github.tobiwan88.velopace.ui.home.DeviceSearch
import io.github.tobiwan88.velopace.ui.home.HealthSetting
import io.github.tobiwan88.velopace.ui.home.HomeContent
import io.github.tobiwan88.velopace.ui.home.NearbyDevice
import io.github.tobiwan88.velopace.ui.home.RouteEntry
import io.github.tobiwan88.velopace.ui.home.SessionEntry
import io.github.tobiwan88.velopace.ui.home.WorkoutEntry
import io.github.tobiwan88.velopace.ui.progress.ProgressContent
import io.github.tobiwan88.velopace.workout.FreeRide
import io.github.tobiwan88.velopace.workout.WorkoutRide
import io.github.tobiwan88.velopace.workout.plan.Proposal
import io.github.tobiwan88.velopace.workout.plan.WorkoutCatalogue
import io.github.tobiwan88.velopace.workout.toBlocks
import io.github.tobiwan88.velopace.workout.toWorkout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.text.DateFormat
import java.time.LocalDate
import java.util.Date
import kotlin.time.Duration.Companion.milliseconds

sealed interface SettingsState {
    data object Loading : SettingsState
    data class Loaded(val settings: RiderSettings?) : SettingsState
}

class HomeViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as VeloPaceApplication
    private val database = app.database
    private val profile = RiderProfile(database)
    private val rides = app.rideController
    private val devices = DevicePreferences(application)
    private val scanner = BluetoothScanner(application)
    private val backup = DatabaseBackup(application, database)
    private val importer = FileImporter(application, database)
    private val healthConnect = HealthConnect.of(application)
    private val health = MutableStateFlow(healthConnect.current())
    private var readingHealth: Job? = null

    /** Imported routes never change, so their thumbnails are only read once. */
    private val routeOutlines = mutableMapOf<Long, Route>()

    /** Keeps a double tap on save from storing a new workout twice. */
    private var saving: Job? = null

    val activeRide = rides.active
    val trainerDevice = devices.trainer.device
    val strapDevice = devices.strap.device

    private val mutableDestination = MutableStateFlow<HomeDestination>(HomeDestination.Overview)
    val destination: StateFlow<HomeDestination> = mutableDestination.asStateFlow()

    private val messageQueue = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = messageQueue.receiveAsFlow()

    val settings: StateFlow<SettingsState> = database.riderSettings().observeSettings()
        .map(SettingsState::Loaded)
        .stateIn(viewModelScope, SharingStarted.Eagerly, SettingsState.Loading)

    val healthSetting: StateFlow<HealthSetting> = health.map { it.setting }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), health.value.setting)

    private val currentDay = app.observeCurrentDay()

    /** Null until it is read, and before the rider has a profile. */
    val training: StateFlow<TrainingState?> = database.observeTraining(currentDay, health.map { it.data })
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    private val overview: Flow<HomeContent> = combine(
        devices.trainer.device,
        devices.strap.device,
        database.workouts().observeAll(),
        database.routes().observeAll(),
        database.sessions().observeFinished(),
    ) { trainer, strap, workouts, routes, sessions ->
        val date = DateFormat.getDateInstance()
        HomeContent(
            trainerName = trainer?.name,
            strapName = strap?.name,
            workouts = workouts.mapNotNull { row ->
                database.workouts().load(row.id)?.let { WorkoutEntry(row.id, it, folder = row.folder) }
            },
            routes = routes.map { RouteEntry(it.id, outlineOf(it), it.distanceMeters, it.ascentMeters) },
            sessions = sessions.map {
                val minutes = (it.endedAtMs - it.startedAtMs).milliseconds.inWholeMinutes
                SessionEntry(it.id, it.title, date.format(Date(it.startedAtMs)), minutes, it.profilePercents())
            },
        )
    }.flowOn(Dispatchers.Default)

    private val catalogue = WorkoutCatalogue.workouts.map { WorkoutEntry(null, it.workout, kind = it.kind) }

    val content: StateFlow<HomeContent> =
        combine(overview, training.filterNotNull(), settings) { content, training, settings ->
            content.copy(
                today = training.today,
                workouts = content.workouts + catalogue,
                ftpTests = ftpTestEntries,
                needsMedicalClearance = (settings as? SettingsState.Loaded)?.settings?.needsMedicalClearance == true,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), HomeContent())

    val progress: StateFlow<ProgressContent> = combine(
        database.sessions().observeRidingTimes(),
        database.sessions().observeBestWatts(),
        database.riderSettings().observeFtpHistory(),
        currentDay,
    ) { rides, bestWatts, ftpChanges, day ->
        val times = rides.map { dayOf(it.startedAtMs) to it.ridingMs.milliseconds }
        ProgressContent(TrainingWeek.upTo(day, times, atLeast = WEEKS_A_YEAR), bestWatts, ftpChanges)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(), ProgressContent())

    init {
        viewModelScope.launch { rides.finishedSessions.collect(::openSession) }
    }

    /** Only called with the app in front: Health Connect refuses to be read from the background. */
    fun refreshHealth() {
        readingHealth?.cancel()
        readingHealth = viewModelScope.launch { health.value = healthConnect.read() }
    }

    fun turnHealthConnectOff() {
        healthConnect.isOn = false
        refreshHealth()
    }

    /** After the rider answered the request: it is on if anything is allowed. */
    fun healthPermissionsAnswered() {
        viewModelScope.launch {
            healthConnect.isOn = healthConnect.allowed().isNotEmpty()
            if (!healthConnect.isOn) messageQueue.send(app.getString(R.string.health_not_allowed))
            refreshHealth()
        }
    }

    fun navigateTo(destination: HomeDestination) {
        mutableDestination.value = destination
    }

    fun searchTrainers(): Flow<DeviceSearch> = search { scanner.trainers() }

    fun searchStraps(): Flow<DeviceSearch> = search { scanner.heartRateMonitors() }

    fun selectTrainer(device: NearbyDevice?) {
        devices.trainer.remember(device)
        navigateTo(HomeDestination.Overview)
    }

    fun selectStrap(device: NearbyDevice?) {
        devices.strap.remember(device)
        navigateTo(HomeDestination.Overview)
    }

    fun saveSettings(settings: RiderSettings, intensityPercent: Int) = launchReporting {
        val old = currentSettings()
        if (old != null && (old.onlineMap && !settings.onlineMap || old.topoMap && !settings.topoMap)) {
            forgetMapTiles(app)
        }
        profile.edit(settings, intensityPercent)
        navigateTo(HomeDestination.Overview)
    }

    /** Onboarding may lead straight to an FTP test, which the rider still has to start. */
    fun finishOnboarding(settings: RiderSettings, ftpTest: FtpTest?) = launchReporting {
        profile.create(settings)
        navigateTo(
            ftpTest?.let { HomeDestination.WorkoutPlan(null, WorkoutCatalogue.ftpTest(it), it) }
                ?: HomeDestination.Overview,
        )
    }

    fun openWorkout(entry: WorkoutEntry) {
        navigateTo(HomeDestination.WorkoutPlan(entry.id, entry.workout, entry.ftpTest, destination.value))
    }

    fun startPlan(weeks: Int) = launchReporting {
        val settings = currentSettings() ?: return@launchReporting
        database.trainingPlan().savePlan(TrainingPlan.of(settings, LocalDate.now(), weeks))
    }

    fun stopPlan() = launchReporting { database.trainingPlan().delete() }

    fun reportCondition(condition: Condition) = launchReporting {
        database.checkIns().save(CheckInEntity(LocalDate.now().toEpochDay(), condition.name))
    }

    fun rate(session: HomeDestination.Session, effort: Int) = launchReporting {
        database.sessions().rate(session.id, effort)
        navigateTo(session.copy(effort = effort))
    }

    fun acceptProposal(proposal: Proposal) = launchReporting { profile.accept(proposal) }

    fun declineProposal(proposal: Proposal) = launchReporting { profile.decline(proposal) }

    fun endComeback() = launchReporting { profile.endComeback() }

    fun useFtp(ftpWatts: Int) = launchReporting {
        profile.useFtp(ftpWatts)
        navigateTo(HomeDestination.Overview)
    }

    fun newWorkout() = navigateTo(HomeDestination.Editor(null, "", emptyList(), HomeDestination.Workouts))

    /** Built-in workouts are edited as a copy. */
    fun editWorkout(plan: HomeDestination.WorkoutPlan) {
        val name = if (plan.id == null) {
            app.getString(R.string.copy_name, app.resources.workoutTitle(plan.workout.name))
        } else {
            plan.workout.name
        }
        navigateTo(HomeDestination.Editor(plan.id, name, plan.workout.toBlocks(), plan))
    }

    fun saveWorkout(editor: HomeDestination.Editor) {
        if (saving?.isActive != true) saving = launchReporting { store(editor) }
    }

    private suspend fun store(editor: HomeDestination.Editor) {
        val workout = editor.blocks.toWorkout(editor.name.trim())
        val id = editor.id?.also { database.workouts().update(it, workout) }
            ?: database.workouts().add(workout, System.currentTimeMillis())
        navigateTo(HomeDestination.WorkoutPlan(id, workout, origin = HomeDestination.Workouts))
    }

    fun moveWorkout(id: Long, folder: String?) = launchReporting { database.workouts().move(id, folder) }

    /** With null for [to] the folder goes and its workouts stay. */
    fun renameFolder(from: String, to: String?) = launchReporting { database.workouts().moveAll(from, to) }

    fun openRoute(id: Long) = launchReporting {
        database.routes().load(id)?.let { navigateTo(HomeDestination.RoutePlan(id, it)) }
    }

    fun openSession(id: Long) = launchReporting {
        val session = database.sessions().find(id) ?: return@launchReporting
        val samples = database.sessions().recordedSamples(id)
        // The simulated trainer's power says nothing about the rider.
        val test = session.ftpTest?.takeUnless { session.simulated }
        val estimate = test?.let { FtpTest.valueOf(it).estimateWatts(samples) }
        navigateTo(
            HomeDestination.Session(
                id,
                session.title,
                session.startedAtMs,
                samples,
                session.ftpWatts,
                session.effort,
                estimate,
                session.imported,
            ),
        )
    }

    fun rideWorkout(plan: HomeDestination.WorkoutPlan, settings: RiderSettings) {
        val percent = (training.value?.intensity ?: WorkoutIntensity()).startingPercent(plan.ftpTest)
        startRide(plan.workout.name, settings, workoutId = plan.id, ftpTest = plan.ftpTest) {
            WorkoutRide(it, plan.workout, settings.ftpWatts, intensityPercent = percent)
        }
    }

    fun rideRoute(plan: HomeDestination.RoutePlan, settings: RiderSettings) =
        startRide(plan.route.name, settings, routeId = plan.id) {
            RouteRide(it, plan.route, settings.weightKg, settings.gradeSettings())
        }

    fun startFreeRide(settings: RiderSettings) = startRide(FreeRide.TITLE, settings) {
        FreeRide(it, settings.weightKg, settings.ftpWatts, settings.gradeSettings())
    }

    fun stopRide() = rides.stop()

    fun deleteWorkout(id: Long) = deleteAndReturn { database.workouts().delete(id) }

    fun deleteRoute(id: Long) = deleteAndReturn { database.routes().delete(id) }

    fun deleteSession(id: Long) = deleteAndReturn { database.sessions().delete(id) }

    private fun deleteAndReturn(delete: suspend () -> Unit) = launchReporting {
        delete()
        navigateTo(HomeDestination.Overview)
    }

    fun importFiles(documents: List<Uri>) = launchReporting {
        val settings = currentSettings() ?: return@launchReporting
        val single = documents.singleOrNull()
        if (single != null) show(importer.import(single, settings)) else importAll(documents, settings)
    }

    private suspend fun show(imported: Imported) {
        when (imported) {
            is Imported.Plan -> navigateTo(imported.destination)
            is Imported.Ride -> {
                if (!imported.isNew) messageQueue.send(app.getString(R.string.already_in_history))
                openSession(imported.sessionId)
            }
        }
    }

    /** One bad file does not stop the others. */
    private suspend fun importAll(documents: List<Uri>, settings: RiderSettings) {
        var added = 0
        var known = 0
        val failed = mutableListOf<String>()
        for (document in documents) {
            try {
                val imported = importer.import(document, settings)
                if (imported is Imported.Ride && !imported.isNew) known++ else added++
            } catch (e: IOException) {
                failed += importer.nameOf(document) ?: document.toString()
            } catch (e: IllegalArgumentException) {
                failed += importer.nameOf(document) ?: document.toString()
            }
        }
        val summary = listOfNotNull(
            app.getString(R.string.imported_count, added),
            app.getString(R.string.known_count, known).takeIf { known > 0 },
            app.getString(R.string.failed_count, failed.size, failed.firstOrNull()).takeIf { failed.isNotEmpty() },
        )
        messageQueue.send(summary.joinToString(", "))
    }

    fun exportSession(sessionId: Long, document: Uri) = launchReporting {
        val session = database.sessions().find(sessionId) ?: return@launchReporting
        val samples = database.sessions().recordedSamples(sessionId)
        withContext(Dispatchers.IO) {
            val isVirtualRoute = samples.any { it.distanceMeters != null }
            val file = FitActivity.encode(samples, session.ftpWatts, isVirtualRoute)
            val output = app.contentResolver.openOutputStream(document, "wt")
                ?: throw InputException(Problem.FILE_UNWRITABLE, "File cannot be written")
            output.use { it.write(file) }
        }
    }

    fun exportBackup(document: Uri) = launchReporting { backup.exportTo(document) }

    fun restoreBackup(document: Uri, onStaged: () -> Unit) = launchReporting {
        restoreAndRestart(
            // A restore leaves the map off.
            forgetTiles = { if (currentSettings()?.onlineMap == true) forgetMapTiles(app) },
            stage = { backup.stageRestoreFrom(document) },
            restart = onStaged,
        )
    }

    private suspend fun outlineOf(row: RouteEntity): Route = routeOutlines.getOrPut(row.id) {
        val points = requireNotNull(database.routes().load(row.id)).points
        val stride = points.size / OUTLINE_POINTS + 1
        Route(row.name, points.filterIndexed { index, _ -> index % stride == 0 || index == points.lastIndex })
    }

    private suspend fun currentSettings(): RiderSettings? = database.riderSettings().observeSettings().first()

    private fun startRide(
        title: String,
        settings: RiderSettings,
        workoutId: Long? = null,
        routeId: Long? = null,
        ftpTest: FtpTest? = null,
        createRide: (Trainer) -> Ride,
    ) {
        val trainerAddress = devices.trainer.device.value?.address
        val transport = trainerAddress?.let { GattFtmsTransport(app, it) } ?: SimulatedFtmsTransport()
        val trainer = FtmsTrainer(transport)
        val strap = devices.strap.device.value?.let { HeartRateStrap(app, it.address) }
        rides.start(
            ActiveRide(createRide(trainer), trainer, strap, settings),
            SessionEntity(
                title = title,
                startedAtMs = System.currentTimeMillis(),
                workoutId = workoutId,
                routeId = routeId,
                ftpWatts = settings.ftpWatts,
                weightKg = settings.weightKg,
                ftpTest = ftpTest?.name,
                simulated = trainerAddress == null,
            ),
        )
    }

    private fun search(scan: () -> Flow<List<BluetoothPeripheral>>): Flow<DeviceSearch> {
        val isPermitted = listOf(BLUETOOTH_SCAN, BLUETOOTH_CONNECT).all { app.checkSelfPermission(it) == PERMISSION_GRANTED }
        if (!isPermitted) return flowOf(DeviceSearch.PermissionMissing)
        return scan()
            .map<_, DeviceSearch> { found -> DeviceSearch.Searching(found.map { NearbyDevice(it.address, it.name) }) }
            .catch { emit(DeviceSearch.Failed(app.resources.explain(it, R.string.problem_bluetooth))) }
    }

    private fun launchReporting(action: suspend () -> Unit): Job =
        viewModelScope.launch {
            try {
                action()
            } catch (e: IOException) {
                messageQueue.send(app.resources.explain(e, R.string.problem_file_access))
            } catch (e: IllegalArgumentException) {
                messageQueue.send(app.resources.explain(e, R.string.problem_invalid_file))
            }
        }
}

private const val OUTLINE_POINTS = 80
private const val WEEKS_A_YEAR = 52

private fun RiderSettings.gradeSettings() = GradeSettings(
    difficultyPercent = trainerDifficultyPercent,
    smoothingMeters = gradeSmoothingMeters,
    maxGradePercent = maxGradePercent,
)
