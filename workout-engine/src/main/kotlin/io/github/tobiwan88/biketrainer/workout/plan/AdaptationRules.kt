package io.github.tobiwan88.biketrainer.workout.plan

import io.github.tobiwan88.biketrainer.domain.Adaptation
import io.github.tobiwan88.biketrainer.domain.Condition
import io.github.tobiwan88.biketrainer.domain.FtpChange
import io.github.tobiwan88.biketrainer.domain.FtpTest
import io.github.tobiwan88.biketrainer.domain.ProposalKind
import io.github.tobiwan88.biketrainer.domain.RideRecord
import io.github.tobiwan88.biketrainer.domain.RiderSettings
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** What made a hard workout a struggle. */
enum class StruggleSign { CUT_SHORT, ERG_OFF, EASED, ALL_OUT }

/** [rideDays] are those of all training rides, [records] need to reach back [AdaptationRules.LOOKBACK_DAYS]. */
data class AdaptationInput(
    val settings: RiderSettings,
    val adaptation: Adaptation,
    val rideDays: List<LocalDate>,
    val records: List<RideRecord>,
    val ftpChanges: List<FtpChange>,
    val condition: Condition?,
    val today: LocalDate,
)

/**
 * Plain rules of thumb over the rider's own rides, one proposal at a time. They are careful, most of all
 * upwards: nothing harder is proposed to a rider who is ill, tired, coming back or not medically cleared.
 */
object AdaptationRules {
    const val LOOKBACK_DAYS = 42L

    /** After an answer, the same kind of proposal waits this long, and then only counts later rides. */
    private const val QUIET_DAYS = 14L

    private const val BREAK_DAYS = 14L
    private const val LONG_BREAK_DAYS = 28L
    private const val COMEBACK_STEP = 5

    private const val FTP_RISE_NEEDED = 1.03
    private const val FTP_FALL_NEEDED = 0.95
    private const val SMALLEST_FTP_RISE_WATTS = 5
    private const val LARGEST_FTP_RISE = 1.05
    private const val LARGEST_FTP_FALL = 0.90
    private const val FTP_STRUGGLE_FALL = 0.95

    private const val INTENSITY_STEP = 5
    private const val RECENT_HARD_WORKOUTS = 3
    private const val STRUGGLES_NEEDED = 2
    private val SHORTEST_WORKOUT = 10.minutes

    private const val CUT_SHORT_SHARE = 0.9
    private const val COMPLETE_SHARE = 0.95
    private val ERG_OFF_TOLERATED = 60.seconds
    private const val DROP_PERCENT = 5
    private const val ALL_OUT_EFFORT = 9
    private const val EASY_EFFORT = 4

    /** The share of their targets that workouts start with today. */
    fun intensityPercent(
        settings: RiderSettings,
        adaptation: Adaptation,
        rideDays: List<LocalDate>,
        today: LocalDate,
    ): Int {
        val comeback = comebackPercent(adaptation, rideDays, today)
        val chosen = if (comeback < 100) minOf(adaptation.intensityPercent, comeback) else adaptation.intensityPercent
        return if (settings.needsMedicalClearance) minOf(chosen, 100) else chosen
    }

    /** 100 unless the rider is still coming back from a break. */
    fun comebackPercent(adaptation: Adaptation, rideDays: List<LocalDate>, today: LocalDate): Int {
        val comeback = adaptation.comeback ?: return 100
        val firstBack = rideDays.filter { it >= comeback.since }.minOrNull() ?: return comeback.percent
        val weeks = (ChronoUnit.DAYS.between(firstBack, today) / 7).toInt()
        return (comeback.percent + weeks * COMEBACK_STEP).coerceAtMost(100)
    }

    fun propose(input: AdaptationInput): Proposal? {
        if (input.condition == Condition.ILL) return null
        return easeBackIn(input)
            ?: easier(input)
            ?: lowerFtp(input)
            ?: raiseFtp(input).takeIf { mayGoUp(input) && !isStruggling(input) }
            ?: harder(input).takeIf { mayGoUp(input) }
    }

    private fun mayGoUp(input: AdaptationInput): Boolean {
        val daysSinceRide = daysSinceRide(input)
        return !input.settings.needsMedicalClearance &&
            input.condition != Condition.TIRED &&
            comebackPercent(input.adaptation, input.rideDays, input.today) == 100 &&
            (daysSinceRide == null || daysSinceRide < BREAK_DAYS)
    }

    private fun daysSinceRide(input: AdaptationInput): Long? =
        input.rideDays.maxOrNull()?.let { ChronoUnit.DAYS.between(it, input.today) }

    private fun easeBackIn(input: AdaptationInput): Proposal? {
        val days = daysSinceRide(input) ?: return null
        if (days < BREAK_DAYS) return null
        val percent = if (days >= LONG_BREAK_DAYS) 90 else 95
        val current = intensityPercent(input.settings, input.adaptation, input.rideDays, input.today)
        // A no holds until the next ride.
        val answered = input.adaptation.answered[ProposalKind.EASE_BACK_IN]
        val isAnswered = answered != null && answered >= input.rideDays.max()
        return Proposal.EaseBackIn(days.toInt(), percent).takeIf { percent < current && !isAnswered }
    }

    /** Recent rides that may support [kind], or none while its last answer is still fresh. */
    private fun evidence(input: AdaptationInput, kind: ProposalKind, since: LocalDate? = null): List<RideRecord> {
        val answered = input.adaptation.answered[kind]
        if (answered != null && input.today < answered.plusDays(QUIET_DAYS)) return emptyList()
        return recent(input, listOfNotNull(answered, since).maxOrNull())
    }

    private fun recent(input: AdaptationInput, since: LocalDate? = null): List<RideRecord> {
        // Rides from before the FTP last changed say nothing about the new one. The first FTP is no change.
        val ftpChanged = input.ftpChanges.takeIf { it.size > 1 }?.last()?.day
        val after = listOfNotNull(since, ftpChanged).maxOrNull()
        val oldest = input.today.minusDays(LOOKBACK_DAYS - 1)
        return input.records.filter { it.day >= oldest && it.day <= input.today && (after == null || it.day > after) }
    }

    private fun hardWorkouts(records: List<RideRecord>) = records
        .filter { it.ftpTest == null && it.ridingTime >= SHORTEST_WORKOUT }
        .filter { it.outcome?.hardPlanned?.isPositive() == true }
        .sortedByDescending { it.startedAtMs }

    private fun isStruggling(input: AdaptationInput): Boolean =
        hardWorkouts(recent(input)).take(RECENT_HARD_WORKOUTS).count { struggleSigns(it).isNotEmpty() } >= STRUGGLES_NEEDED

    fun struggleSigns(ride: RideRecord): List<StruggleSign> {
        val outcome = ride.outcome ?: return emptyList()
        val attempted = outcome.hardRidden + outcome.hardErgOff
        return listOfNotNull(
            StruggleSign.CUT_SHORT.takeIf { attempted < outcome.hardPlanned * CUT_SHORT_SHARE },
            StruggleSign.ERG_OFF.takeIf { outcome.hardErgOff >= ERG_OFF_TOLERATED },
            StruggleSign.EASED.takeIf { outcome.intensityDropPercent >= DROP_PERCENT },
            StruggleSign.ALL_OUT.takeIf { (ride.effort ?: 0) >= ALL_OUT_EFFORT },
        )
    }

    private fun isEasy(ride: RideRecord): Boolean {
        val outcome = ride.outcome ?: return false
        return outcome.hardRidden >= outcome.hardPlanned * COMPLETE_SHARE &&
            !outcome.hardErgOff.isPositive() &&
            outcome.intensityDropPercent <= 0 &&
            ride.effort != null && ride.effort!! <= EASY_EFFORT
    }

    private fun easier(input: AdaptationInput): Proposal? {
        val records = evidence(input, ProposalKind.EASIER, input.adaptation.intensitySince)
        val struggles = hardWorkouts(records).take(RECENT_HARD_WORKOUTS).filter { struggleSigns(it).isNotEmpty() }
        if (struggles.size < STRUGGLES_NEEDED) return null
        val percent = input.adaptation.intensityPercent
        val lower = percent - INTENSITY_STEP
        if (lower >= Adaptation.INTENSITY_CHOICES.first()) {
            return Proposal.Intensity(ProposalKind.EASIER, percent, lower, struggles)
        }
        // Easing further would not help, so the FTP itself is probably too high.
        val ftp = input.settings.ftpWatts
        val watts = (ftp * FTP_STRUGGLE_FALL).roundToInt()
        return Proposal.Ftp(ProposalKind.EASIER, ftp, watts, FtpBasis.Struggles(struggles, percent))
            .takeIf { watts in RiderSettings.FTP_RANGE_WATTS }
    }

    private fun harder(input: AdaptationInput): Proposal? {
        val percent = input.adaptation.intensityPercent
        val higher = percent + INTENSITY_STEP
        if (higher > Adaptation.INTENSITY_CHOICES.last()) return null
        val records = evidence(input, ProposalKind.HARDER, input.adaptation.intensitySince)
        // A ride that started easier says nothing about going harder.
        val recent = hardWorkouts(records)
            .filter { (it.outcome?.startIntensityPercent ?: 0) >= percent }
            .take(RECENT_HARD_WORKOUTS)
        if (recent.size < RECENT_HARD_WORKOUTS || !recent.all(::isEasy)) return null
        return Proposal.Intensity(ProposalKind.HARDER, percent, higher, recent)
    }

    private fun tests(records: List<RideRecord>): List<FtpBasis.Test> = records.mapNotNull { ride ->
        val test: FtpTest = ride.ftpTest ?: return@mapNotNull null
        val estimate = test.estimateWatts(ride.bestWatts, ride.ridingTime) ?: return@mapNotNull null
        FtpBasis.Test(test, ride.bestWatts.getValue(test.window), estimate, ride)
    }

    /**
     * The critical power model if efforts of enough lengths fit it, the best 20 minutes as the 20 minute
     * test reads them otherwise, and the lower of both if there are both.
     */
    private fun efforts(records: List<RideRecord>): FtpBasis.Efforts? {
        val best = CriticalPower.WINDOWS.mapNotNull { length ->
            records.filter { length in it.bestWatts }
                .maxByOrNull { it.bestWatts.getValue(length) }
                ?.let { Effort(length, it.bestWatts.getValue(length), it) }
        }
        val model = CriticalPower.fit(best.associate { it.length to it.watts })
        val twentyMinutes = best.firstOrNull { it.length == FtpTest.TWENTY_MINUTES.window }
        val fromTwenty = twentyMinutes?.let { (it.watts * FtpTest.TWENTY_MINUTES.share).roundToInt() }
        return when {
            model != null && (fromTwenty == null || model.watts < fromTwenty) -> FtpBasis.Efforts(best, model, model.watts)
            fromTwenty != null -> FtpBasis.Efforts(listOf(twentyMinutes), null, fromTwenty)
            else -> null
        }
    }

    /** Only a test is surely all out, so only a test can lower the FTP from efforts. */
    private fun lowerFtp(input: AdaptationInput): Proposal? {
        val records = evidence(input, ProposalKind.LOWER_FTP)
        val test = tests(records).maxByOrNull { it.ride.startedAtMs } ?: return null
        val ftp = input.settings.ftpWatts
        val threshold = ftp * FTP_FALL_NEEDED
        if (test.estimateWatts > threshold) return null
        // Other rides show the old FTP is still there.
        if ((efforts(records)?.estimateWatts ?: 0) > threshold) return null
        val watts = maxOf(test.estimateWatts, (ftp * LARGEST_FTP_FALL).roundToInt())
        return Proposal.Ftp(ProposalKind.LOWER_FTP, ftp, watts, test)
    }

    private fun raiseFtp(input: AdaptationInput): Proposal? {
        val records = evidence(input, ProposalKind.RAISE_FTP)
        val ftp = input.settings.ftpWatts
        val tests = tests(records)
        // A newer test below the FTP outweighs older efforts.
        if (tests.maxByOrNull { it.ride.startedAtMs }?.let { it.estimateWatts < ftp } == true) return null
        val bestTest = tests.maxByOrNull { it.estimateWatts }
        val efforts = efforts(records)
        val testWatts = bestTest?.estimateWatts ?: 0
        val effortWatts = efforts?.estimateWatts ?: 0
        val estimate = maxOf(testWatts, effortWatts)
        if (estimate < ftp * FTP_RISE_NEEDED || estimate - ftp < SMALLEST_FTP_RISE_WATTS) return null
        val basis = if (testWatts >= effortWatts) bestTest else efforts
        val watts = minOf(estimate, (ftp * LARGEST_FTP_RISE).toInt(), RiderSettings.FTP_RANGE_WATTS.last)
        return basis?.let { Proposal.Ftp(ProposalKind.RAISE_FTP, ftp, watts, it) }.takeIf { watts > ftp }
    }
}
