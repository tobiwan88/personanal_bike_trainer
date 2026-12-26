package io.github.tobiwan88.velopace.profile

import androidx.room3.executeSQL
import androidx.room3.useWriterConnection
import io.github.tobiwan88.velopace.VeloPaceApplication
import io.github.tobiwan88.velopace.domain.Adaptation
import io.github.tobiwan88.velopace.domain.Comeback
import io.github.tobiwan88.velopace.domain.FtpChange
import io.github.tobiwan88.velopace.domain.ProposalKind
import io.github.tobiwan88.velopace.domain.RiderSettings
import io.github.tobiwan88.velopace.storage.adaptation.adaptation
import io.github.tobiwan88.velopace.storage.settings.observeFtpHistory
import io.github.tobiwan88.velopace.storage.settings.settings
import io.github.tobiwan88.velopace.workout.plan.FtpBasis
import io.github.tobiwan88.velopace.workout.plan.Proposal
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RiderProfileTest {
    private val database = (RuntimeEnvironment.getApplication() as VeloPaceApplication).database
    private val monday = LocalDate.of(2027, 1, 4)
    private var today = monday
    private val profile = RiderProfile(database) { today }
    private val settings = RiderSettings(ftpWatts = 200, weightKg = 75.0)

    @AfterTest
    fun close() = database.close()

    private suspend fun adaptation() = database.adaptation().adaptation()

    private suspend fun ftp() = database.riderSettings().settings()?.ftpWatts

    private suspend fun history() = database.riderSettings().observeFtpHistory().first()

    /** A rider who chose to start workouts above their targets, a week after the setup. */
    private suspend fun ridingAbove100() {
        profile.create(settings)
        profile.edit(settings, intensityPercent = 105)
        today = monday.plusWeeks(1)
    }

    private fun ftpProposal(toWatts: Int) =
        Proposal.Ftp(ProposalKind.RAISE_FTP, 200, toWatts, FtpBasis.Struggles(emptyList(), 100))

    @Test
    fun `an FTP typed in the settings keeps the intensity and answers no proposal`() = runBlocking {
        ridingAbove100()

        profile.edit(settings.copy(ftpWatts = 220), intensityPercent = 105)

        assertEquals(220, ftp())
        assertEquals(Adaptation(intensityPercent = 105, intensitySince = monday), adaptation())
        assertEquals(listOf(FtpChange(monday, 200), FtpChange(today, 220)), history())
    }

    @Test
    fun `a higher FTP from a test ends an intensity above 100 percent`() = runBlocking {
        ridingAbove100()

        profile.useFtp(220)

        assertEquals(220, ftp())
        assertEquals(Adaptation(intensityPercent = 100, intensitySince = today), adaptation())
        assertEquals(listOf(FtpChange(monday, 200), FtpChange(today, 220)), history())
    }

    @Test
    fun `an accepted FTP also counts as an answer to the proposals built on the same rides`() = runBlocking {
        ridingAbove100()

        profile.accept(ftpProposal(210))

        assertEquals(210, ftp())
        val answered = listOf(ProposalKind.EASIER, ProposalKind.LOWER_FTP, ProposalKind.RAISE_FTP).associateWith { today }
        assertEquals(Adaptation(intensitySince = today, answered = answered), adaptation())
    }

    @Test
    fun `an accepted intensity is stored with its answer`() = runBlocking {
        profile.create(settings)

        profile.accept(Proposal.Intensity(ProposalKind.HARDER, 100, 105, emptyList()))

        val answered = mapOf(ProposalKind.HARDER to today)
        assertEquals(Adaptation(intensityPercent = 105, intensitySince = today, answered = answered), adaptation())
    }

    @Test
    fun `easing back in is answered only once the rider ends it`() = runBlocking {
        profile.create(settings)

        profile.accept(Proposal.EaseBackIn(daysWithoutRide = 20, percent = 95))
        assertEquals(Adaptation(comeback = Comeback(today, 95)), adaptation())

        profile.endComeback()
        assertEquals(Adaptation(answered = mapOf(ProposalKind.EASE_BACK_IN to today)), adaptation())
    }

    @Test
    fun `a declined proposal changes nothing but its answer`() = runBlocking {
        profile.create(settings)

        profile.decline(ftpProposal(210))

        assertEquals(200, ftp())
        assertEquals(Adaptation(answered = mapOf(ProposalKind.RAISE_FTP to today)), adaptation())
    }

    @Test
    fun `if one write of an accepted FTP fails, none of them stays`() = runBlocking {
        ridingAbove100()
        database.useWriterConnection {
            it.executeSQL("CREATE TRIGGER fail BEFORE INSERT ON answered_proposals BEGIN SELECT RAISE(ABORT, 'no'); END")
        }

        assertFails { profile.accept(ftpProposal(210)) }

        assertEquals(200, ftp())
        assertEquals(listOf(FtpChange(monday, 200)), history())
        assertEquals(Adaptation(intensityPercent = 105, intensitySince = monday), adaptation())
    }
}
