package io.github.tobiwan88.biketrainer.home

import android.Manifest.permission.BLUETOOTH_CONNECT
import android.Manifest.permission.BLUETOOTH_SCAN
import android.app.Application
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.tobiwan88.biketrainer.BikeTrainerApplication
import io.github.tobiwan88.biketrainer.domain.Adaptation
import io.github.tobiwan88.biketrainer.domain.Comeback
import io.github.tobiwan88.biketrainer.domain.Condition
import io.github.tobiwan88.biketrainer.domain.FtpChange
import io.github.tobiwan88.biketrainer.domain.FtpTest
import io.github.tobiwan88.biketrainer.domain.HealthData
import io.github.tobiwan88.biketrainer.domain.InputException
import io.github.tobiwan88.biketrainer.domain.PastRide
import io.github.tobiwan88.biketrainer.domain.Problem
import io.github.tobiwan88.biketrainer.domain.ProposalKind
import io.github.tobiwan88.biketrainer.domain.Ride
import io.github.tobiwan88.biketrainer.domain.RideRecord
import io.github.tobiwan88.biketrainer.domain.RiderSettings
import io.github.tobiwan88.biketrainer.domain.Route
import io.github.tobiwan88.biketrainer.domain.TimeSpan
import io.github.tobiwan88.biketrainer.domain.Trainer
import io.github.tobiwan88.biketrainer.domain.TrainingPlan
import io.github.tobiwan88.biketrainer.domain.TrainingWeek
import io.github.tobiwan88.biketrainer.fit.FitActivity
import io.github.tobiwan88.biketrainer.ftms.FtmsTrainer
import io.github.tobiwan88.biketrainer.ftms.GattFtmsTransport
import io.github.tobiwan88.biketrainer.gatt.BluetoothPeripheral
import io.github.tobiwan88.biketrainer.gatt.BluetoothScanner
import io.github.tobiwan88.biketrainer.health.HealthConnect
import io.github.tobiwan88.biketrainer.heartrate.HeartRateStrap
import io.github.tobiwan88.biketrainer.map.forgetMapTiles
import io.github.tobiwan88.biketrainer.ride.ActiveRide
import io.github.tobiwan88.biketrainer.route.GradeSettings
import io.github.tobiwan88.biketrainer.route.RouteRide
import io.github.tobiwan88.biketrainer.simulator.SimulatedFtmsTransport
import io.github.tobiwan88.biketrainer.storage.adaptation.answer
import io.github.tobiwan88.biketrainer.storage.adaptation.observeAdaptation
import io.github.tobiwan88.biketrainer.storage.adaptation.saveAdaptation
import io.github.tobiwan88.biketrainer.storage.backup.DatabaseBackup
import io.github.tobiwan88.biketrainer.storage.plan.observePlan
import io.github.tobiwan88.biketrainer.storage.plan.savePlan
import io.github.tobiwan88.biketrainer.storage.route.RouteEntity
import io.github.tobiwan88.biketrainer.storage.route.add
import io.github.tobiwan88.biketrainer.storage.route.load
import io.github.tobiwan88.biketrainer.storage.session.RideRow
import io.github.tobiwan88.biketrainer.storage.session.SessionEntity
import io.github.tobiwan88.biketrainer.storage.session.observeBestWatts
import io.github.tobiwan88.biketrainer.storage.session.observeRecords
import io.github.tobiwan88.biketrainer.storage.session.profilePercents
import io.github.tobiwan88.biketrainer.storage.session.recordedSamples
import io.github.tobiwan88.biketrainer.storage.settings.CheckInEntity
import io.github.tobiwan88.biketrainer.storage.settings.observeFtpHistory
import io.github.tobiwan88.biketrainer.storage.settings.observeSettings
import io.github.tobiwan88.biketrainer.storage.settings.saveSettings
import io.github.tobiwan88.biketrainer.storage.workout.add
import io.github.tobiwan88.biketrainer.storage.workout.load
import io.github.tobiwan88.biketrainer.storage.workout.update
import io.github.tobiwan88.biketrainer.ui.R
import io.github.tobiwan88.biketrainer.ui.component.explain
import io.github.tobiwan88.biketrainer.ui.component.workoutTitle
import io.github.tobiwan88.biketrainer.ui.home.DeviceSearch
import io.github.tobiwan88.biketrainer.ui.home.HealthSetting
import io.github.tobiwan88.biketrainer.ui.home.HomeContent
import io.github.tobiwan88.biketrainer.ui.home.NearbyDevice
import io.github.tobiwan88.biketrainer.ui.home.RouteEntry
import io.github.tobiwan88.biketrainer.ui.home.SessionEntry
import io.github.tobiwan88.biketrainer.ui.home.Today
import io.github.tobiwan88.biketrainer.ui.home.WorkoutEntry
import io.github.tobiwan88.biketrainer.ui.plan.PlanContent
import io.github.tobiwan88.biketrainer.ui.progress.ProgressContent
import io.github.tobiwan88.biketrainer.workout.FreeRide
import io.github.tobiwan88.biketrainer.workout.WorkoutRide
import io.github.tobiwan88.biketrainer.workout.plan.AdaptationInput
import io.github.tobiwan88.biketrainer.workout.plan.AdaptationRules
import io.github.tobiwan88.biketrainer.workout.plan.HealthRules
import io.github.tobiwan88.biketrainer.workout.plan.Proposal
import io.github.tobiwan88.biketrainer.workout.plan.TrainingAdvisor
import io.github.tobiwan88.biketrainer.workout.plan.WorkoutCatalogue
import io.github.tobiwan88.biketrainer.workout.toBlocks
import io.github.tobiwan88.biketrainer.workout.toWorkout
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
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.text.DateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

/** Percent of their targets that workouts start with. [comeback] is set while easing back in after a break. */
data class WorkoutIntensity(val today: Int = 100, val chosen: Int = 100, val comeback: Int? = null)

sealed interface SettingsState {
    data object Loading : SettingsState
    data class Loaded(val settings: RiderSettings?) : SettingsState
}

/** What the proposals are built from, besides today's rides and check-in. */
private data class Evidence(
    val adaptation: Adaptation,
    val records: List<RideRecord>,
    val ftpChanges: List<FtpChange>,
    val lastIllDay: LocalDate?,
)

class HomeViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as BikeTrainerApplication
    private val database = app.database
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

    private val pastRides: Flow<List<PastRide>> = database.sessions()
        .observeRides(SHORTEST_RIDE.inWholeMilliseconds)
        .map { rows -> rows.map { it.toPastRide() } }

    val healthSetting: StateFlow<HealthSetting> = health.map { it.setting }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), health.value.setting)

    /** What Health Connect adds to the rides known here. */
    private val healthHint: Flow<HealthData?> = combine(health, database.sessions().observeFinished()) { state, rides ->
        state.data?.withoutDuplicates(rides.map { TimeSpan(it.startedAtMs, it.endedAtMs) })
    }

    private val todayCard: Flow<Today> = flow {
        val today = LocalDate.now()
        val oldestEvidence = today.minusDays(AdaptationRules.LOOKBACK_DAYS).atStartOfDay(ZoneId.systemDefault())
        val evidence = combine(
            database.adaptation().observeAdaptation(),
            database.sessions().observeRecords(oldestEvidence.toInstant().toEpochMilli()),
            database.riderSettings().observeFtpHistory(),
            database.checkIns().observeLastIllDay().map { it?.let(LocalDate::ofEpochDay) },
            ::Evidence,
        )
        val advised = combine(
            database.riderSettings().observeSettings().filterNotNull(),
            pastRides,
            database.checkIns().observe(today.toEpochDay()),
            database.trainingPlan().observePlan(),
            combine(evidence, healthHint, ::Pair),
        ) { settings, rides, checkIn, plan, (evidence, health) ->
            val condition = checkIn?.let { Condition.valueOf(it.condition) }
            val advice = TrainingAdvisor.advise(settings, rides, condition, today, plan, health)
            val suggested = advice.workout?.let { WorkoutEntry(null, it, kind = advice.today.kind) }
            val rideDays = rides.map { it.day }
            val (adaptation, records, ftpChanges, lastIllDay) = evidence
            val input =
                AdaptationInput(settings, adaptation, rideDays, records, ftpChanges, condition, today, lastIllDay)
            val intensity = AdaptationRules.intensityPercent(settings, adaptation, rideDays, today)
            Today(condition, advice, suggested, plan, AdaptationRules.propose(input), intensity, health)
        }
        emitAll(advised)
    }

    val intensity: StateFlow<WorkoutIntensity> = combine(
        database.riderSettings().observeSettings().filterNotNull(),
        database.adaptation().observeAdaptation(),
        pastRides,
    ) { settings, adaptation, rides ->
        val today = LocalDate.now()
        val rideDays = rides.map { it.day }
        WorkoutIntensity(
            today = AdaptationRules.intensityPercent(settings, adaptation, rideDays, today),
            chosen = adaptation.intensityPercent,
            comeback = AdaptationRules.comebackPercent(adaptation, rideDays, today).takeIf { it < 100 },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), WorkoutIntensity())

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
    private val ftpTests = FtpTest.entries.map { WorkoutEntry(null, WorkoutCatalogue.ftpTest(it), it) }

    val content: StateFlow<HomeContent> = combine(overview, todayCard, settings) { content, today, settings ->
        content.copy(
            today = today,
            workouts = content.workouts + catalogue,
            ftpTests = ftpTests,
            needsMedicalClearance = (settings as? SettingsState.Loaded)?.settings?.needsMedicalClearance == true,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), HomeContent())

    val planContent: StateFlow<PlanContent?> = combine(
        database.riderSettings().observeSettings().filterNotNull(),
        database.trainingPlan().observePlan(),
        pastRides,
        todayCard,
    ) { settings, plan, rides, today ->
        PlanContent(
            settings,
            plan,
            rides,
            LocalDate.now(),
            ftpTests,
            today.advice.today.reason,
            today.health?.let(HealthRules::outsideRideDays).orEmpty(),
            today.advice.isHeldBack,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    val progress: StateFlow<ProgressContent> = combine(
        database.sessions().observeRidingTimes(),
        database.sessions().observeBestWatts(),
        database.riderSettings().observeFtpHistory(),
    ) { rides, bestWatts, ftpChanges ->
        val times = rides.map { dayOf(it.startedAtMs) to it.ridingMs.milliseconds }
        ProgressContent(TrainingWeek.upTo(LocalDate.now(), times, atLeast = WEEKS_A_YEAR), bestWatts, ftpChanges)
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
        database.riderSettings().saveSettings(settings)
        val adaptation = currentAdaptation()
        if (intensityPercent != adaptation.intensityPercent) {
            val chosen = adaptation.copy(intensityPercent = intensityPercent, intensitySince = LocalDate.now())
            database.adaptation().saveAdaptation(chosen)
        }
        navigateTo(HomeDestination.Overview)
    }

    /** Onboarding may lead straight to an FTP test, which the rider still has to start. */
    fun finishOnboarding(settings: RiderSettings, ftpTest: FtpTest?) = launchReporting {
        database.riderSettings().saveSettings(settings)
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

    fun acceptProposal(proposal: Proposal) = launchReporting {
        val today = LocalDate.now()
        val adaptation = currentAdaptation()
        when (proposal) {
            is Proposal.EaseBackIn ->
                database.adaptation().saveAdaptation(adaptation.copy(comeback = Comeback(today, proposal.percent)))
            is Proposal.Intensity -> {
                database.adaptation().saveAdaptation(AdaptationRules.accept(adaptation, proposal, today))
                database.adaptation().answer(proposal.kind, today)
            }
            is Proposal.Ftp -> {
                changeFtp(proposal.toWatts)
                // The rides behind it must not move the new FTP again right away.
                listOf(ProposalKind.EASIER, ProposalKind.LOWER_FTP, ProposalKind.RAISE_FTP)
                    .forEach { database.adaptation().answer(it, today) }
            }
        }
    }

    fun declineProposal(proposal: Proposal) = launchReporting {
        database.adaptation().answer(proposal.kind, LocalDate.now())
    }

    fun endComeback() = launchReporting {
        database.adaptation().saveAdaptation(currentAdaptation().copy(comeback = null))
        database.adaptation().answer(ProposalKind.EASE_BACK_IN, LocalDate.now())
    }

    fun useFtp(ftpWatts: Int) = launchReporting {
        changeFtp(ftpWatts)
        navigateTo(HomeDestination.Overview)
    }

    private suspend fun changeFtp(ftpWatts: Int) {
        val settings = currentSettings() ?: return
        database.riderSettings().saveSettings(settings.copy(ftpWatts = ftpWatts))
        val adaptation = currentAdaptation()
        val changed = AdaptationRules.afterFtpChange(adaptation, settings.ftpWatts, ftpWatts, LocalDate.now())
        if (changed != adaptation) database.adaptation().saveAdaptation(changed)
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
        // An FTP test is always ridden as it is.
        val percent = if (plan.ftpTest == null) intensity.value.today else 100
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
        backup.stageRestoreFrom(document)
        // A restore leaves the map off.
        if (currentSettings()?.onlineMap == true) forgetMapTiles(app)
        onStaged()
    }

    private suspend fun outlineOf(row: RouteEntity): Route = routeOutlines.getOrPut(row.id) {
        val points = requireNotNull(database.routes().load(row.id)).points
        val stride = points.size / OUTLINE_POINTS + 1
        Route(row.name, points.filterIndexed { index, _ -> index % stride == 0 || index == points.lastIndex })
    }

    private suspend fun currentAdaptation(): Adaptation = database.adaptation().observeAdaptation().first()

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

/** Anything shorter is a try-out, not training. */
private val SHORTEST_RIDE = 10.minutes

private fun RiderSettings.gradeSettings() = GradeSettings(
    difficultyPercent = trainerDifficultyPercent,
    smoothingMeters = gradeSmoothingMeters,
    maxGradePercent = maxGradePercent,
)

private fun RideRow.toPastRide() =
    PastRide(dayOf(startedAtMs), hardSeconds, effort, title, isFtpTest = ftpTest != null)

private fun dayOf(epochMs: Long): LocalDate = Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalDate()
