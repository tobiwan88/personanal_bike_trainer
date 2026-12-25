package io.github.tobiwan88.biketrainer.workout.plan

import io.github.tobiwan88.biketrainer.domain.Adaptation
import io.github.tobiwan88.biketrainer.domain.Comeback
import io.github.tobiwan88.biketrainer.domain.Condition
import io.github.tobiwan88.biketrainer.domain.FtpChange
import io.github.tobiwan88.biketrainer.domain.FtpTest
import io.github.tobiwan88.biketrainer.domain.ProposalKind
import io.github.tobiwan88.biketrainer.domain.RideRecord
import io.github.tobiwan88.biketrainer.domain.RiderSettings
import io.github.tobiwan88.biketrainer.domain.WorkoutOutcome
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit

class AdaptationRulesTest {
    private val today = LocalDate.of(2027, 3, 1)
    private val settings = RiderSettings(ftpWatts = 200, weightKg = 75.0)

    private fun day(daysAgo: Long) = today.minusDays(daysAgo)

    private fun ride(
        daysAgo: Long,
        vararg bests: Pair<Duration, Int>,
        ridingTime: Duration = 60.minutes,
        effort: Int? = null,
        ftpTest: FtpTest? = null,
        outcome: WorkoutOutcome? = null,
    ) = RideRecord(
        startedAtMs = day(daysAgo).atStartOfDay().toEpochSecond(ZoneOffset.UTC) * 1000,
        day = day(daysAgo),
        title = "Ride $daysAgo",
        ridingTime = ridingTime,
        bestWatts = bests.toMap(),
        effort = effort,
        ftpTest = ftpTest,
        outcome = outcome,
    )

    private fun workout(
        daysAgo: Long,
        ridden: Duration = 24.minutes,
        ergOff: Duration = Duration.ZERO,
        drop: Int = 0,
        effort: Int? = 7,
        start: Int = 100,
    ) = ride(daysAgo, effort = effort, outcome = WorkoutOutcome(start, 24.minutes, ridden, ergOff, drop))

    private fun struggled(daysAgo: Long) = workout(daysAgo, ridden = 10.minutes)

    private fun easy(daysAgo: Long, start: Int = 100) = workout(daysAgo, effort = 3, start = start)

    private fun propose(
        vararg records: RideRecord,
        settings: RiderSettings = this.settings,
        adaptation: Adaptation = Adaptation(),
        rideDays: List<LocalDate> = records.map { it.day },
        ftpChanges: List<FtpChange> = listOf(FtpChange(day(300), settings.ftpWatts)),
        condition: Condition? = null,
    ) = AdaptationRules.propose(
        AdaptationInput(settings, adaptation, rideDays, records.toList(), ftpChanges, condition, today),
    )

    private fun breakOf(days: Long, adaptation: Adaptation = Adaptation()) =
        propose(adaptation = adaptation, rideDays = listOf(day(days)))

    @Test
    fun `nothing is proposed without rides, or from rides without power`() {
        assertNull(propose())
        assertNull(propose(ride(2), ride(5), ride(9)))
    }

    @Test
    fun `after a break lower targets are proposed, lower after a longer one`() {
        assertNull(breakOf(13))
        assertEquals(Proposal.EaseBackIn(14, 95), breakOf(14))
        assertEquals(Proposal.EaseBackIn(27, 95), breakOf(27))
        assertEquals(Proposal.EaseBackIn(28, 90), breakOf(28))
    }

    @Test
    fun `a break proposal that was turned down stays away until the next ride`() {
        val answered = Adaptation(answered = mapOf(ProposalKind.EASE_BACK_IN to day(1)))

        assertNull(breakOf(40, answered))
        assertEquals(Proposal.EaseBackIn(20, 95), breakOf(20, Adaptation(answered = mapOf(ProposalKind.EASE_BACK_IN to day(30)))))
    }

    @Test
    fun `no break proposal when workouts already start that low`() {
        assertNull(breakOf(20, Adaptation(intensityPercent = 90)))
    }

    @Test
    fun `targets come back by five percent a week from the first ride back`() {
        val adaptation = Adaptation(comeback = Comeback(day(21), 90))
        fun percent(vararg rideDays: LocalDate) =
            AdaptationRules.intensityPercent(settings, adaptation, rideDays.toList(), today)

        assertEquals(90, percent(day(60)))
        assertEquals(90, percent(day(60), day(6)))
        assertEquals(95, percent(day(60), day(7), day(1)))
        assertEquals(100, percent(day(60), day(14)))
    }

    @Test
    fun `the lower of the chosen intensity and the comeback counts, and no more than 100 without clearance`() {
        val eased = Adaptation(intensityPercent = 90, comeback = Comeback(day(1), 95))
        val raised = Adaptation(intensityPercent = 105)
        val cleared = settings.copy(needsMedicalClearance = true)

        assertEquals(90, AdaptationRules.intensityPercent(settings, eased, emptyList(), today))
        assertEquals(105, AdaptationRules.intensityPercent(settings, raised, emptyList(), today))
        assertEquals(100, AdaptationRules.intensityPercent(cleared, raised, emptyList(), today))
    }

    @Test
    fun `two struggles in the last three hard workouts propose easier ones`() {
        assertNull(propose(struggled(2), easy(4), easy(6), struggled(9)))

        val proposal = assertIs<Proposal.Intensity>(propose(struggled(2), workout(4), struggled(6)))

        assertEquals(ProposalKind.EASIER, proposal.kind)
        assertEquals(100 to 95, proposal.fromPercent to proposal.toPercent)
        assertEquals(listOf("Ride 2", "Ride 6"), proposal.rides.map { it.title })
    }

    @Test
    fun `each sign of a struggle is named`() {
        assertEquals(listOf(StruggleSign.CUT_SHORT), AdaptationRules.struggleSigns(struggled(1)))
        assertEquals(
            listOf(StruggleSign.ERG_OFF),
            AdaptationRules.struggleSigns(workout(1, ridden = 22.minutes, ergOff = 2.minutes)),
        )
        assertEquals(listOf(StruggleSign.EASED), AdaptationRules.struggleSigns(workout(1, drop = 5)))
        assertEquals(listOf(StruggleSign.ALL_OUT), AdaptationRules.struggleSigns(workout(1, effort = 9)))
        assertEquals(emptyList(), AdaptationRules.struggleSigns(workout(1, ergOff = 30.seconds, effort = null)))
    }

    @Test
    fun `try-outs, FTP tests and old workouts say nothing about struggling`() {
        val tryOut = struggled(1).copy(ridingTime = 9.minutes)
        val test = struggled(2).copy(ftpTest = FtpTest.RAMP)

        assertNull(propose(tryOut, test, struggled(3)))
        assertNull(propose(struggled(3), struggled(42)))
    }

    @Test
    fun `at the lowest intensity further struggles propose a lower FTP`() {
        val proposal = propose(struggled(1), struggled(3), adaptation = Adaptation(intensityPercent = 90))

        val ftp = assertIs<Proposal.Ftp>(proposal)
        assertEquals(200 to 190, ftp.fromWatts to ftp.toWatts)
        assertIs<FtpBasis.Struggles>(ftp.basis)
    }

    @Test
    fun `three easy hard workouts in a row propose harder ones`() {
        assertNull(propose(easy(1), easy(3)))
        assertNull(propose(easy(1), workout(3, effort = 5), easy(5)))
        assertNull(propose(easy(1), workout(3, effort = null), easy(5)))

        val proposal = assertIs<Proposal.Intensity>(propose(easy(1), easy(3), easy(5)))

        assertEquals(ProposalKind.HARDER, proposal.kind)
        assertEquals(105, proposal.toPercent)
    }

    @Test
    fun `easy rides that started below the chosen intensity do not count as easy`() {
        assertNull(propose(easy(1, start = 95), easy(3, start = 95), easy(5, start = 95)))
    }

    @Test
    fun `nothing harder than the highest choice`() {
        val adaptation = Adaptation(intensityPercent = 105)

        assertNull(propose(easy(1, 105), easy(3, 105), easy(5, 105), adaptation = adaptation))
    }

    private val strong = ride(3, 20.minutes to 230)

    @Test
    fun `a best 20 minutes well above the FTP proposes a small step up`() {
        val proposal = assertIs<Proposal.Ftp>(propose(strong))

        assertEquals(ProposalKind.RAISE_FTP, proposal.kind)
        assertEquals(210, proposal.toWatts)
        val basis = assertIs<FtpBasis.Efforts>(proposal.basis)
        assertEquals(219, basis.estimateWatts)
        assertNull(basis.criticalPower)
    }

    @Test
    fun `a slightly higher estimate is noise`() {
        assertNull(propose(ride(3, 20.minutes to 216)))
    }

    @Test
    fun `short efforts alone say nothing about the FTP`() {
        assertNull(propose(ride(3, 1.minutes to 500, 5.minutes to 320)))
    }

    @Test
    fun `efforts of enough lengths from several rides use the critical power model`() {
        fun watts(length: Duration) = (230 + 15_000 / length.toDouble(DurationUnit.SECONDS)).roundToInt()

        val proposal = assertIs<Proposal.Ftp>(
            propose(
                ride(3, 2.minutes to watts(2.minutes)),
                ride(8, 5.minutes to watts(5.minutes)),
                ride(9, 10.minutes to watts(10.minutes)),
            ),
        )

        val basis = assertIs<FtpBasis.Efforts>(proposal.basis)
        assertEquals(230, basis.criticalPower?.watts)
        assertEquals(3, basis.efforts.size)
        assertEquals(210, proposal.toWatts)
    }

    @Test
    fun `a ramp test that was not taken over is proposed once`() {
        val test = ride(1, 1.minutes to 300, ridingTime = 14.minutes, ftpTest = FtpTest.RAMP)

        val proposal = assertIs<Proposal.Ftp>(propose(test))

        assertIs<FtpBasis.Test>(proposal.basis)
        assertEquals(210, proposal.toWatts)
        assertNull(propose(test, adaptation = Adaptation(answered = mapOf(ProposalKind.RAISE_FTP to day(1)))))
    }

    @Test
    fun `only a test lowers the FTP from efforts, and not against stronger rides`() {
        val weak = ride(3, 20.minutes to 150)
        val test = ride(2, 1.minutes to 240, ridingTime = 12.minutes, ftpTest = FtpTest.RAMP)

        assertNull(propose(weak))
        val proposal = assertIs<Proposal.Ftp>(propose(weak, test))
        assertEquals(ProposalKind.LOWER_FTP, proposal.kind)
        assertEquals(180, proposal.toWatts)
        assertNull(propose(test, ride(5, 20.minutes to 210)))
    }

    @Test
    fun `an FTP falls by ten percent at most in one step`() {
        val test = ride(2, 1.minutes to 160, ridingTime = 10.minutes, ftpTest = FtpTest.RAMP)

        assertEquals(180, assertIs<Proposal.Ftp>(propose(test)).toWatts)
    }

    @Test
    fun `an abandoned test lowers nothing`() {
        assertNull(propose(ride(2, 1.minutes to 160, ridingTime = 6.minutes, ftpTest = FtpTest.RAMP)))
    }

    @Test
    fun `only rides after the last FTP change count, unless the FTP was never changed`() {
        val changed = listOf(FtpChange(day(100), 180), FtpChange(day(3), 200))

        assertNull(propose(strong, ftpChanges = changed))
        assertIs<Proposal.Ftp>(propose(strong, ftpChanges = changed.dropLast(1)))
    }

    @Test
    fun `an answer keeps the same proposal away for two weeks and then needs a newer ride`() {
        fun answered(daysAgo: Long) = Adaptation(answered = mapOf(ProposalKind.RAISE_FTP to day(daysAgo)))

        assertNull(propose(strong, adaptation = answered(13)))
        assertNull(propose(ride(25, 20.minutes to 230), ride(1), adaptation = answered(20)))
        assertIs<Proposal.Ftp>(propose(ride(3, 20.minutes to 230), adaptation = answered(20)))
    }

    @Test
    fun `nothing goes up when ill, tired, not cleared or coming back`() {
        val tests = listOf(arrayOf(strong), arrayOf(easy(1), easy(3), easy(5)))
        tests.forEach { rides ->
            assertNull(propose(*rides, condition = Condition.ILL))
            assertNull(propose(*rides, condition = Condition.TIRED))
            assertNull(propose(*rides, settings = settings.copy(needsMedicalClearance = true)))
            assertNull(propose(*rides, adaptation = Adaptation(comeback = Comeback(day(2), 95))))
        }
    }

    @Test
    fun `nothing goes up during a break, even after its proposal was turned down`() {
        val adaptation = Adaptation(answered = mapOf(ProposalKind.EASE_BACK_IN to day(1)))

        assertNull(propose(ride(20, 20.minutes to 230), adaptation = adaptation))
    }

    @Test
    fun `struggling hard workouts hold back a higher FTP`() {
        val adaptation = Adaptation(answered = mapOf(ProposalKind.EASIER to day(0)))

        assertNull(propose(strong, struggled(1), struggled(4), adaptation = adaptation))
    }

    @Test
    fun `easing is still proposed when tired or not cleared`() {
        val struggles = arrayOf(struggled(1), struggled(3))

        assertIs<Proposal.Intensity>(propose(*struggles, condition = Condition.TIRED))
        assertIs<Proposal.Intensity>(propose(*struggles, settings = settings.copy(needsMedicalClearance = true)))
        assertNull(propose(*struggles, condition = Condition.ILL))
    }
}
