package io.github.tobiwan88.velopace.training

import io.github.tobiwan88.velopace.domain.Adaptation
import io.github.tobiwan88.velopace.domain.Condition
import io.github.tobiwan88.velopace.domain.FtpChange
import io.github.tobiwan88.velopace.domain.FtpTest
import io.github.tobiwan88.velopace.domain.HealthData
import io.github.tobiwan88.velopace.domain.LOAD_HISTORY_DAYS
import io.github.tobiwan88.velopace.domain.PastRide
import io.github.tobiwan88.velopace.domain.RideRecord
import io.github.tobiwan88.velopace.domain.RiderSettings
import io.github.tobiwan88.velopace.domain.TimeSpan
import io.github.tobiwan88.velopace.domain.TrainingPlan
import io.github.tobiwan88.velopace.domain.WorkoutOutcome
import io.github.tobiwan88.velopace.domain.trainingBalance
import io.github.tobiwan88.velopace.storage.TrainingDatabase
import io.github.tobiwan88.velopace.storage.adaptation.observeAdaptation
import io.github.tobiwan88.velopace.storage.plan.observePlan
import io.github.tobiwan88.velopace.storage.session.RideRow
import io.github.tobiwan88.velopace.storage.session.observeRecords
import io.github.tobiwan88.velopace.storage.settings.observeFtpHistory
import io.github.tobiwan88.velopace.storage.settings.observeSettings
import io.github.tobiwan88.velopace.ui.home.Today
import io.github.tobiwan88.velopace.ui.home.WorkoutEntry
import io.github.tobiwan88.velopace.ui.plan.TrainingPlanContent
import io.github.tobiwan88.velopace.workout.plan.AdaptationInput
import io.github.tobiwan88.velopace.workout.plan.AdaptationRules
import io.github.tobiwan88.velopace.workout.plan.HealthRules
import io.github.tobiwan88.velopace.workout.plan.TrainingAdvisor
import io.github.tobiwan88.velopace.workout.plan.TrainingCalendar
import io.github.tobiwan88.velopace.workout.plan.WorkoutCatalogue
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/** Percent of their targets that workouts start with. [comeback] is set while easing back in after a break. */
data class WorkoutIntensity(val today: Int = 100, val chosen: Int = 100, val comeback: Int? = null) {
    /** What a workout, or the FTP test [ftpTest], is shown and started with. */
    fun startingPercent(ftpTest: FtpTest?): Int = AdaptationRules.startingPercent(ftpTest, today)
}

/** Everything the app says about training, worked out from one reading of the data for one day. */
data class TrainingState(
    val today: Today,
    val intensity: WorkoutIntensity,
    val plan: TrainingPlanContent,
    private val adaptation: Adaptation,
) {
    /** The chosen intensity that changing the FTP to [watts] would end, null if it stays. */
    fun intensityEndedByFtp(watts: Int): Int? =
        AdaptationRules.intensityEndedByFtp(adaptation, plan.settings.ftpWatts, watts)
}

val ftpTestEntries = FtpTest.entries.map { WorkoutEntry(null, WorkoutCatalogue.ftpTest(it), it) }

fun dayOf(epochMs: Long): LocalDate = Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalDate()

/**
 * A new state whenever the stored data, what Health Connect says or the day changes. Nothing until the
 * rider has a profile.
 */
@OptIn(ExperimentalCoroutinesApi::class)
fun TrainingDatabase.observeTraining(days: Flow<LocalDate>, health: Flow<HealthData?>): Flow<TrainingState> {
    val calendars = trainingPlan().observeCalendar().map { it?.toCalendar() ?: TrainingCalendar() }
    val rides = sessions()
        .observeRides(PastRide.SHORTEST_TRAINING.inWholeMilliseconds)
        .map { rows -> rows.map { it.toPastRide() } }
    // What Health Connect adds to the rides known here.
    val outsideHealth = combine(health, sessions().observeFinished()) { data, finished ->
        data?.withoutDuplicates(finished.map { TimeSpan(it.startedAtMs, it.endedAtMs) })
    }
    return days.flatMapLatest { day ->
        val oldestEvidence = day.minusDays(AdaptationRules.LOOKBACK_DAYS).atStartOfDay(ZoneId.systemDefault())
        val evidence = combine(
            adaptation().observeAdaptation(),
            sessions().observeRecords(
                day.minusDays(LOAD_HISTORY_DAYS).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(),
                oldestEvidence.toInstant().toEpochMilli(),
            ),
            riderSettings().observeFtpHistory(),
            checkIns().observeLastIllDay().map { it?.let(LocalDate::ofEpochDay) },
            ::Evidence,
        )
        combine(
            riderSettings().observeSettings().filterNotNull(),
            rides,
            checkIns().observe(day.toEpochDay()),
            combine(trainingPlan().observePlan(), calendars, ::Pair),
            combine(evidence, outsideHealth, ::Pair),
        ) { settings, rides, checkIn, (plan, calendar), (evidence, health) ->
            val condition = checkIn?.let { Condition.valueOf(it.condition) }
            trainingState(day, settings, rides, condition, plan, evidence, health, calendar)
        }
    }.flowOn(Dispatchers.Default)
}

/** What the proposals are built from, besides the rides and the check-in. */
private data class Evidence(
    val adaptation: Adaptation,
    val records: List<RideRecord>,
    val ftpChanges: List<FtpChange>,
    val lastIllDay: LocalDate?,
)

private fun trainingState(
    day: LocalDate,
    settings: RiderSettings,
    rides: List<PastRide>,
    condition: Condition?,
    plan: TrainingPlan?,
    evidence: Evidence,
    health: HealthData?,
    calendar: TrainingCalendar,
): TrainingState {
    val (adaptation, records, ftpChanges, lastIllDay) = evidence
    val rideDays = rides.map { it.day }
    val advice = TrainingAdvisor.advise(settings, rides, condition, day, plan, health, calendar, highFatigue = trainingBalance(records, day).highFatigue)
    val weekStart = advice.planWeek?.firstDay ?: day.with(DayOfWeek.MONDAY)
    val timeRidden = records.filter { it.day in weekStart..day }.fold(Duration.ZERO) { time, ride -> time + ride.ridingTime }
    val suggested = advice.workout?.let { WorkoutEntry(null, it, kind = advice.today.kind) }
    val input = AdaptationInput(settings, adaptation, rideDays, records, ftpChanges, condition, day, lastIllDay, advice.isHeldBack)
    val intensity = WorkoutIntensity(
        today = AdaptationRules.intensityPercent(settings, adaptation, rideDays, day),
        chosen = adaptation.intensityPercent,
        comeback = AdaptationRules.comebackPercent(adaptation, rideDays, day).takeIf { it < 100 },
    )
    return TrainingState(
        Today(condition, advice, suggested, plan, AdaptationRules.propose(input), intensity.today, health, timeRidden, calendar, day),
        intensity,
        TrainingPlanContent(
            settings,
            plan,
            rides,
            day,
            ftpTestEntries,
            advice.today.reason,
            health?.let(HealthRules::outsideRideDays).orEmpty(),
            advice.isHeldBack,
            calendar,
        ),
        adaptation,
    )
}

private fun RideRow.toPastRide() = PastRide(
    dayOf(startedAtMs),
    hardSeconds,
    effort,
    title,
    isFtpTest = ftpTest != null,
    missedHardWork = missedHardWork(),
)

private fun RideRow.missedHardWork(): Boolean {
    val planned = hardPlannedMs?.milliseconds ?: return false
    val ridden = hardRiddenMs?.milliseconds ?: return false
    val ergOff = hardErgOffMs?.milliseconds ?: return false
    return !WorkoutOutcome.isHardWorkDone(planned, ridden, ergOff)
}
