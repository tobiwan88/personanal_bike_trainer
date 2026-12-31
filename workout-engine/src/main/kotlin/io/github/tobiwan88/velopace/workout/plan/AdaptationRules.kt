package io.github.tobiwan88.velopace.workout.plan

import io.github.tobiwan88.velopace.domain.Adaptation
import io.github.tobiwan88.velopace.domain.Comeback
import io.github.tobiwan88.velopace.domain.Condition
import io.github.tobiwan88.velopace.domain.FtpChange
import io.github.tobiwan88.velopace.domain.FtpTest
import io.github.tobiwan88.velopace.domain.PastRide
import io.github.tobiwan88.velopace.domain.ProposalKind
import io.github.tobiwan88.velopace.domain.RideDifficulty
import io.github.tobiwan88.velopace.domain.RideLimiter
import io.github.tobiwan88.velopace.domain.RideRecord
import io.github.tobiwan88.velopace.domain.RiderSettings
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.seconds

/** What made a hard workout a struggle. */
enum class StruggleSign { CUT_SHORT, ERG_OFF, EASED, ALL_OUT, TOO_HARD }

/** [rideDays] are those of all training rides, [records] need to reach back [AdaptationRules.LOOKBACK_DAYS]. */
data class AdaptationInput(
    val settings: RiderSettings,
    val adaptation: Adaptation,
    val rideDays: List<LocalDate>,
    val records: List<RideRecord>,
    val ftpChanges: List<FtpChange>,
    val condition: Condition?,
    val today: LocalDate,
    val lastIllDay: LocalDate? = null,
    val holdBack: Boolean = false,
)

/**
 * Plain rules of thumb over the rider's own rides, one proposal at a time. They are careful, most of all
 * upwards: nothing harder is proposed to a rider who is or recently was ill, is tired, coming back or not
 * medically cleared.
 */
object AdaptationRules {
    const val LOOKBACK_DAYS = 42L

    /** After an answer, the same kind of proposal waits this long, and then only counts later rides. */
    private const val QUIET_DAYS = 14L

    private const val BREAK_DAYS = 14L
    private const val LONG_BREAK_DAYS = 28L
    private const val COMEBACK_STEP = 5
    private const val DAYS_HELD_BACK_AFTER_ILLNESS = 7L

    private const val FTP_RISE_NEEDED = 1.03
    private const val FTP_FALL_NEEDED = 0.95
    private const val SMALLEST_FTP_RISE_WATTS = 5
    private const val LARGEST_FTP_RISE = 1.05
    private const val LARGEST_FTP_FALL = 0.90
    private const val FTP_STRUGGLE_FALL = 0.95

    private const val INTENSITY_STEP = 5
    private const val RECENT_HARD_WORKOUTS = 3
    private const val STRUGGLES_NEEDED = 2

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

    /** An FTP test is always ridden as it is, whatever workouts start with [today]. */
    fun startingPercent(ftpTest: FtpTest?, today: Int): Int = if (ftpTest == null) today else 100

    fun accept(adaptation: Adaptation, proposal: Proposal.EaseBackIn, today: LocalDate): Adaptation =
        adaptation.copy(comeback = Comeback(today, proposal.percent))

    fun accept(adaptation: Adaptation, proposal: Proposal.Intensity, today: LocalDate): Adaptation =
        if (proposal.restartsComeback) {
            adaptation.copy(comeback = Comeback(today, proposal.toPercent))
        } else {
            adaptation.copy(intensityPercent = proposal.toPercent, intensitySince = today)
        }

    /** The kinds of proposal that accepting [proposal] counts as answered. */
    fun answeredByAccepting(proposal: Proposal): List<ProposalKind> = when (proposal) {
        // The comeback itself keeps it from being proposed again.
        is Proposal.EaseBackIn -> emptyList()
        is Proposal.Intensity -> listOf(proposal.kind)
        // The rides behind it must not move the new FTP again right away.
        is Proposal.Ftp -> listOf(ProposalKind.EASIER, ProposalKind.LOWER_FTP, ProposalKind.RAISE_FTP)
    }

    /** A higher FTP raises every target already, so workouts no longer start above 100 % on top of that. */
    fun afterFtpChange(adaptation: Adaptation, fromWatts: Int, toWatts: Int, today: LocalDate): Adaptation =
        if (intensityEndedByFtp(adaptation, fromWatts, toWatts) != null) {
            adaptation.copy(intensityPercent = 100, intensitySince = today)
        } else {
            adaptation
        }

    /** The chosen intensity that [afterFtpChange] would take away, null if it stays. */
    fun intensityEndedByFtp(adaptation: Adaptation, fromWatts: Int, toWatts: Int): Int? =
        adaptation.intensityPercent.takeIf { toWatts > fromWatts && it > 100 }

    fun propose(input: AdaptationInput): Proposal? {
        if (input.condition == Condition.ILL) return null
        return easeBackIn(input)
            ?: easier(input)
            ?: lowerFtp(input)
            ?: raiseFtp(input).takeIf { mayGoUp(input) && !isStruggling(input) }
            ?: harder(input).takeIf { mayGoUp(input) }
    }

    private fun mayGoUp(input: AdaptationInput): Boolean {
        if (input.holdBack) return false
        val daysSinceRide = daysSinceRide(input)
        val daysSinceIll = input.lastIllDay?.let { ChronoUnit.DAYS.between(it, input.today) }
        return !input.settings.needsMedicalClearance &&
            (daysSinceIll == null || daysSinceIll >= DAYS_HELD_BACK_AFTER_ILLNESS) &&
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
        // An equipment fault can invalidate measured power, including a completed FTP test.
        return input.records.filter { it.limiter != RideLimiter.EQUIPMENT && it.day in oldest..input.today && (after == null || it.day > after) }
    }

    /** Rides from before the latest break say nothing about going up. */
    private fun sinceLastBreak(input: AdaptationInput, records: List<RideRecord>): List<RideRecord> {
        val backSince = input.rideDays.sorted()
            .zipWithNext()
            .lastOrNull { (before, after) -> ChronoUnit.DAYS.between(before, after) >= BREAK_DAYS }
            ?.second
        return records.filter { backSince == null || it.day >= backSince }
    }

    private fun hardWorkouts(records: List<RideRecord>) = records
        .filter { it.limiter?.external != true }
        .filter { it.ftpTest == null && it.ridingTime >= PastRide.SHORTEST_TRAINING }
        .filter { ride -> ride.outcome.let { it != null && it.hardPlanned >= PastRide.HARD_SECONDS.seconds } }
        .sortedByDescending { it.startedAtMs }

    private fun isStruggling(input: AdaptationInput): Boolean =
        hardWorkouts(recent(input)).take(RECENT_HARD_WORKOUTS).count { struggleSigns(it).isNotEmpty() } >= STRUGGLES_NEEDED

    fun struggleSigns(ride: RideRecord): List<StruggleSign> {
        if (ride.limiter?.external == true) return emptyList()
        val outcome = ride.outcome ?: return emptyList()
        val attempted = outcome.hardRidden + outcome.hardErgOff
        return listOfNotNull(
            StruggleSign.CUT_SHORT.takeIf { attempted < outcome.hardPlanned * CUT_SHORT_SHARE },
            StruggleSign.ERG_OFF.takeIf { outcome.hardErgOff >= ERG_OFF_TOLERATED },
            StruggleSign.EASED.takeIf { outcome.intensityDropPercent >= DROP_PERCENT },
            StruggleSign.TOO_HARD.takeIf { ride.difficulty == RideDifficulty.TOO_HARD },
            StruggleSign.ALL_OUT.takeIf { (ride.effort ?: 0) >= ALL_OUT_EFFORT },
        )
    }

    private fun isEasy(ride: RideRecord): Boolean {
        val outcome = ride.outcome ?: return false
        return outcome.hardRidden >= outcome.hardPlanned * COMPLETE_SHARE &&
            !outcome.hardErgOff.isPositive() &&
            outcome.intensityDropPercent <= 0 &&
            when (ride.difficulty) {
                RideDifficulty.TOO_EASY -> (ride.effort ?: 0) <= EASY_EFFORT
                RideDifficulty.JUST_RIGHT, RideDifficulty.TOO_HARD -> false
                null -> ride.effort.let { it != null && it <= EASY_EFFORT }
            }
    }

    private fun easier(input: AdaptationInput): Proposal? {
        val records = evidence(input, ProposalKind.EASIER, input.adaptation.intensitySince)
        val struggles = hardWorkouts(records).take(RECENT_HARD_WORKOUTS).filter { struggleSigns(it).isNotEmpty() }
        if (struggles.size < STRUGGLES_NEEDED) return null
        val lowest = Adaptation.INTENSITY_CHOICES.first()
        val current = intensityPercent(input.settings, input.adaptation, input.rideDays, input.today)
        val lower = current - INTENSITY_STEP
        val isComingBack = comebackPercent(input.adaptation, input.rideDays, input.today) < 100
        // A comeback is temporary, so it is what starts over or holds, as long as the chosen intensity can still drop.
        if (isComingBack && input.adaptation.intensityPercent > lowest) {
            val held = maxOf(lower, lowest)
            return Proposal.Intensity(ProposalKind.EASIER, current, held, struggles, restartsComeback = true)
        }
        if (lower >= lowest) return Proposal.Intensity(ProposalKind.EASIER, current, lower, struggles)
        // Easing further would not help, so the FTP itself is probably too high.
        val ftp = input.settings.ftpWatts
        val watts = (ftp * FTP_STRUGGLE_FALL).roundToInt()
        return Proposal.Ftp(ProposalKind.EASIER, ftp, watts, FtpBasis.Struggles(struggles, current))
            .takeIf { watts in RiderSettings.FTP_RANGE_WATTS }
    }

    private fun harder(input: AdaptationInput): Proposal? {
        val percent = input.adaptation.intensityPercent
        val higher = percent + INTENSITY_STEP
        if (higher > Adaptation.INTENSITY_CHOICES.last()) return null
        val records = evidence(input, ProposalKind.HARDER, input.adaptation.intensitySince)
        val recent = hardWorkouts(sinceLastBreak(input, records)).take(RECENT_HARD_WORKOUTS)
        // A ride that started easier says nothing about going harder.
        val allEasy = recent.all { isEasy(it) && (it.outcome?.startIntensityPercent ?: 0) >= percent }
        if (recent.size < RECENT_HARD_WORKOUTS || !allEasy) return null
        return Proposal.Intensity(ProposalKind.HARDER, percent, higher, recent)
    }

    private fun tests(records: List<RideRecord>): List<FtpBasis.Test> = records.mapNotNull { ride ->
        val test: FtpTest = ride.ftpTest ?: return@mapNotNull null
        val estimate = test.estimateWatts(ride.testBestWatts) ?: return@mapNotNull null
        FtpBasis.Test(test, ride.testBestWatts.getValue(test.window), estimate, ride)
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
        val records = sinceLastBreak(input, evidence(input, ProposalKind.RAISE_FTP))
        val ftp = input.settings.ftpWatts
        val newestTest = tests(records).maxByOrNull { it.ride.startedAtMs }
        // A newer test below the FTP outweighs other efforts.
        if (newestTest != null && newestTest.estimateWatts < ftp) return null
        // Efforts from before the newest test are outdated by it.
        val efforts = efforts(records.filter { it.startedAtMs >= (newestTest?.ride?.startedAtMs ?: 0) })
        val testWatts = newestTest?.estimateWatts ?: 0
        val effortWatts = efforts?.estimateWatts ?: 0
        val estimate = maxOf(testWatts, effortWatts)
        if (estimate < ftp * FTP_RISE_NEEDED || estimate - ftp < SMALLEST_FTP_RISE_WATTS) return null
        val basis = if (testWatts >= effortWatts) newestTest else efforts
        val watts = minOf(estimate, (ftp * LARGEST_FTP_RISE).toInt(), RiderSettings.FTP_RANGE_WATTS.last)
        val ended = intensityEndedByFtp(input.adaptation, ftp, watts)
        return basis?.let { Proposal.Ftp(ProposalKind.RAISE_FTP, ftp, watts, it, ended) }.takeIf { watts > ftp }
    }
}
