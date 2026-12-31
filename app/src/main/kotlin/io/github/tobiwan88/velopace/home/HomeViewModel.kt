package io.github.tobiwan88.velopace.home

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.tobiwan88.velopace.BuildConfig
import io.github.tobiwan88.velopace.VeloPaceApplication
import io.github.tobiwan88.velopace.device.DevicePreferences
import io.github.tobiwan88.velopace.device.NearbyDeviceSearch
import io.github.tobiwan88.velopace.domain.Condition
import io.github.tobiwan88.velopace.domain.FtpTest
import io.github.tobiwan88.velopace.domain.HealthData
import io.github.tobiwan88.velopace.domain.PreviousWorkout
import io.github.tobiwan88.velopace.domain.RideDifficulty
import io.github.tobiwan88.velopace.domain.RideLimiter
import io.github.tobiwan88.velopace.domain.RiderSettings
import io.github.tobiwan88.velopace.domain.TrainingPlan
import io.github.tobiwan88.velopace.garmin.Garmin
import io.github.tobiwan88.velopace.health.HealthConnect
import io.github.tobiwan88.velopace.health.HealthHints
import io.github.tobiwan88.velopace.map.forgetMapTiles
import io.github.tobiwan88.velopace.personalKey
import io.github.tobiwan88.velopace.profile.RiderProfile
import io.github.tobiwan88.velopace.ride.RideStarter
import io.github.tobiwan88.velopace.storage.backup.DatabaseBackup
import io.github.tobiwan88.velopace.storage.plan.savePlan
import io.github.tobiwan88.velopace.storage.route.load
import io.github.tobiwan88.velopace.storage.settings.CheckInEntity
import io.github.tobiwan88.velopace.storage.settings.observeSettings
import io.github.tobiwan88.velopace.training.TrainingState
import io.github.tobiwan88.velopace.training.WorkoutIntensity
import io.github.tobiwan88.velopace.training.ftpTestEntries
import io.github.tobiwan88.velopace.training.observeCurrentDay
import io.github.tobiwan88.velopace.training.observeProgress
import io.github.tobiwan88.velopace.training.observeTraining
import io.github.tobiwan88.velopace.training.toEntity
import io.github.tobiwan88.velopace.ui.R
import io.github.tobiwan88.velopace.ui.component.explain
import io.github.tobiwan88.velopace.ui.component.workoutTitle
import io.github.tobiwan88.velopace.ui.home.AnalysisRequest
import io.github.tobiwan88.velopace.ui.home.DeviceSearch
import io.github.tobiwan88.velopace.ui.home.HealthSetting
import io.github.tobiwan88.velopace.ui.home.HomeContent
import io.github.tobiwan88.velopace.ui.home.NearbyDevice
import io.github.tobiwan88.velopace.ui.home.WorkoutEntry
import io.github.tobiwan88.velopace.ui.progress.ProgressContent
import io.github.tobiwan88.velopace.workout.CadencePlan
import io.github.tobiwan88.velopace.workout.plan.Proposal
import io.github.tobiwan88.velopace.workout.plan.TrainingCalendar
import io.github.tobiwan88.velopace.workout.plan.WorkoutCatalogue
import io.github.tobiwan88.velopace.workout.toBlocks
import java.io.IOException
import java.time.LocalDate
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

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
    private val rideStarter = RideStarter(application, devices, rides)
    private val nearbyDevices = NearbyDeviceSearch(application)
    private val backup = DatabaseBackup(application, database)
    private val importer = FileImporter(application, database)
    val sources = listOf(
        SourceImport(
            application, importer, viewModelScope, "Garmin", R.string.garmin_title,
            R.string.source_terms, R.string.privacy_garmin, ::personalKey, { Garmin(it()) },
        ),
    )
    private val health = HealthHints(HealthConnect.of(application), viewModelScope)
    private val workoutSaver = WorkoutSaver(database.workouts(), ::launchReporting)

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

    val healthSetting: StateFlow<HealthSetting> = health.state.map { it.setting }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), health.state.value.setting)

    private val currentDay = app.observeCurrentDay()

    private val sourceHints = latestHints(sources)
    private val healthData = combine(health.state, sourceHints, currentDay) { health, hints, today ->
        hints.filterNotNull().filter { it.first == today }.fold(health.data) { data, (_, extra) ->
            (data ?: HealthData()).copy(
                lastNightSleep = data?.lastNightSleep ?: extra.lastNightSleep,
                restingHeartRate = data?.restingHeartRate ?: extra.restingHeartRate,
            )
        }
    }

    fun saveCalendar(calendar: TrainingCalendar) = launchReporting { database.trainingPlan().saveCalendar(calendar.toEntity()) }

    /** Null until it is read, and before the rider has a profile. */
    val training: StateFlow<TrainingState?> = database.observeTraining(currentDay, healthData)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    private val overview = OverviewLists(database).overview(devices, viewModelScope)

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

    val progress: StateFlow<ProgressContent> = database.observeProgress(currentDay)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), ProgressContent())

    init {
        viewModelScope.launch { rides.finishedSessions.collect(::openSession) }
        viewModelScope.launch { rides.failures.collect { messageQueue.send(app.getString(R.string.ride_failed)) } }
    }

    /** To be run only while the app is in front. */
    suspend fun keepHealthCurrent() = health.keepCurrent(currentDay)

    fun turnHealthConnectOff() = health.turnOff()

    fun healthPermissionsAnswered() {
        viewModelScope.launch {
            if (!health.turnOnIfAllowed()) messageQueue.send(app.getString(R.string.health_not_allowed))
        }
    }

    fun navigateTo(destination: HomeDestination) {
        mutableDestination.value = destination
    }

    fun searchTrainers(): Flow<DeviceSearch> = nearbyDevices.trainers()

    val meterDevice = devices.meter.device

    fun searchMeters() = nearbyDevices.powerMeters(trainerDevice.value?.address)

    fun selectMeter(device: NearbyDevice?) {
        devices.meter.remember(device)
        navigateTo(HomeDestination.Overview)
    }

    fun searchStraps(): Flow<DeviceSearch> = nearbyDevices.straps()

    fun selectTrainer(device: NearbyDevice?) {
        if (device?.address == meterDevice.value?.address) devices.meter.remember(null)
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
            ftpTest?.let { HomeDestination.WorkoutPreparation(null, WorkoutCatalogue.ftpTest(it), it) }
                ?: HomeDestination.Overview,
        )
    }

    fun openWorkout(entry: WorkoutEntry) {
        navigateTo(HomeDestination.WorkoutPreparation(entry.id, entry.workout, entry.ftpTest, destination.value))
    }

    fun startTrainingPlan(weeks: Int) = launchReporting {
        val settings = currentSettings() ?: return@launchReporting
        database.trainingPlan().savePlan(TrainingPlan.of(settings, LocalDate.now(), weeks))
    }

    fun stopTrainingPlan() = launchReporting { database.trainingPlan().delete() }

    fun reportCondition(condition: Condition) = launchReporting {
        database.checkIns().save(CheckInEntity(LocalDate.now().toEpochDay(), condition.name))
    }

    fun rate(session: HomeDestination.Session, effort: Int) = launchReporting {
        database.sessions().rate(session.id, effort)
        updateSession(session.id) { it.copy(effort = effort) }
    }

    fun setDifficulty(id: Long, difficulty: RideDifficulty?) = launchReporting {
        database.sessions().setDifficulty(id, difficulty)
        updateSession(id) { it.copy(difficulty = difficulty) }
    }

    fun setLimiter(id: Long, limiter: RideLimiter?) = launchReporting {
        database.sessions().setLimiter(id, limiter)
        updateSession(id) { it.copy(limiter = limiter) }
    }

    fun saveNote(id: Long, note: String) = launchReporting {
        database.sessions().saveNote(id, note.ifBlank { null })
        updateSession(id) { it.copy(note = note) }
    }

    private fun updateSession(id: Long, change: (HomeDestination.Session) -> HomeDestination.Session) {
        mutableDestination.update { if (it is HomeDestination.Session && it.id == id) change(it) else it }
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
    fun editWorkout(preparation: HomeDestination.WorkoutPreparation) {
        val name = if (preparation.id == null) {
            app.getString(R.string.copy_name, app.resources.workoutTitle(preparation.workout.name))
        } else {
            preparation.workout.name
        }
        navigateTo(HomeDestination.Editor(preparation.id, name, preparation.workout.toBlocks(), preparation))
    }

    fun saveWorkout(editor: HomeDestination.Editor) = workoutSaver.save(editor, ::navigateTo)

    fun moveWorkout(id: Long, folder: String?) = launchReporting { database.workouts().move(id, folder) }

    /** With null for [to] the folder goes and its workouts stay. */
    fun renameFolder(from: String, to: String?) = launchReporting { database.workouts().moveAll(from, to) }

    fun openRoute(id: Long) = launchReporting {
        database.routes().load(id)?.let { navigateTo(HomeDestination.RoutePreparation(id, it)) }
    }

    private var comparisonJob: Job? = null

    fun compareWorkout(id: Long, previous: PreviousWorkout?) {
        comparisonJob?.cancel()
        comparisonJob = launchReporting {
            val result = previous?.let { database.sessions().loadComparison(it) }
            updateSession(id) { it.copy(comparison = result) }
        }
    }

    fun openSession(id: Long) = launchReporting {
        comparisonJob?.cancel()
        database.sessions().loadSession(id)?.let(::navigateTo)
    }

    fun rideWorkout(preparation: HomeDestination.WorkoutPreparation, settings: RiderSettings, cadencePlan: CadencePlan? = null) {
        val percent = (training.value?.intensity ?: WorkoutIntensity()).startingPercent(preparation.ftpTest)
        rideStarter.startWorkout(preparation.workout, preparation.id, preparation.ftpTest, percent, settings, cadencePlan)
    }

    fun rideRoute(preparation: HomeDestination.RoutePreparation, settings: RiderSettings) =
        rideStarter.startRoute(preparation.route, preparation.id, settings)

    fun startFreeRide(settings: RiderSettings) = rideStarter.startFreeRide(settings)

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
        if (single != null) {
            show(importer.import(single, settings))
        } else {
            messageQueue.send(importer.importAll(documents, settings).describe(app.resources))
        }
    }

    private suspend fun show(imported: Imported) {
        when (imported) {
            is Imported.Preparation -> navigateTo(imported.destination)
            is Imported.Ride -> {
                if (!imported.isNew) messageQueue.send(app.getString(R.string.already_in_history))
                openSession(imported.sessionId)
            }
        }
    }

    fun exportSession(sessionId: Long, document: Uri) = launchReporting {
        exportFit(database.sessions(), app.contentResolver, sessionId, document)
    }

    fun exportAnalysis(request: AnalysisRequest, document: Uri) = launchReporting {
        exportAnalysis(database.sessions(), app.contentResolver, request, BuildConfig.VERSION_NAME, document)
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

    private suspend fun currentSettings(): RiderSettings? = database.riderSettings().observeSettings().first()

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
