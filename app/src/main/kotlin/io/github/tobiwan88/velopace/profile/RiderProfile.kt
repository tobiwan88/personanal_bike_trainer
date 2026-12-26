package io.github.tobiwan88.velopace.profile

import androidx.room3.withWriteTransaction
import io.github.tobiwan88.velopace.domain.Adaptation
import io.github.tobiwan88.velopace.domain.ProposalKind
import io.github.tobiwan88.velopace.domain.RiderSettings
import io.github.tobiwan88.velopace.storage.TrainingDatabase
import io.github.tobiwan88.velopace.storage.adaptation.adaptation
import io.github.tobiwan88.velopace.storage.adaptation.answer
import io.github.tobiwan88.velopace.storage.adaptation.saveAdaptation
import io.github.tobiwan88.velopace.storage.settings.saveSettings
import io.github.tobiwan88.velopace.storage.settings.settings
import io.github.tobiwan88.velopace.workout.plan.AdaptationRules
import io.github.tobiwan88.velopace.workout.plan.Proposal
import java.time.LocalDate

/**
 * The one writer of the rider's profile, FTP and adaptation. [AdaptationRules] decide what changes, and
 * what belongs together is stored together or not at all.
 */
class RiderProfile(private val database: TrainingDatabase, private val today: () -> LocalDate = LocalDate::now) {
    /** The first profile, from the setup. */
    suspend fun create(settings: RiderSettings) = database.riderSettings().saveSettings(settings, today())

    /** What the rider typed in the settings. Unlike [useFtp], a new FTP typed there keeps the intensity. */
    suspend fun edit(settings: RiderSettings, intensityPercent: Int) = database.withWriteTransaction {
        val day = today()
        database.riderSettings().saveSettings(settings, day)
        val adaptation = database.adaptation().adaptation()
        if (intensityPercent != adaptation.intensityPercent) {
            save(adaptation.copy(intensityPercent = intensityPercent, intensitySince = day))
        }
    }

    /** An FTP the app worked out, such as from a test. */
    suspend fun useFtp(ftpWatts: Int) = database.withWriteTransaction { changeFtp(ftpWatts, today()) }

    suspend fun accept(proposal: Proposal) = database.withWriteTransaction {
        val day = today()
        val adaptation = database.adaptation().adaptation()
        when (proposal) {
            is Proposal.EaseBackIn -> save(AdaptationRules.accept(adaptation, proposal, day))
            is Proposal.Intensity -> save(AdaptationRules.accept(adaptation, proposal, day))
            is Proposal.Ftp -> changeFtp(proposal.toWatts, day)
        }
        AdaptationRules.answeredByAccepting(proposal).forEach { database.adaptation().answer(it, day) }
    }

    suspend fun decline(proposal: Proposal) = database.adaptation().answer(proposal.kind, today())

    suspend fun endComeback() = database.withWriteTransaction {
        val adaptation = database.adaptation().adaptation()
        save(adaptation.copy(comeback = null))
        database.adaptation().answer(ProposalKind.EASE_BACK_IN, today())
    }

    private suspend fun changeFtp(ftpWatts: Int, day: LocalDate) {
        val settings = database.riderSettings().settings() ?: return
        database.riderSettings().saveSettings(settings.copy(ftpWatts = ftpWatts), day)
        val adaptation = database.adaptation().adaptation()
        val changed = AdaptationRules.afterFtpChange(adaptation, settings.ftpWatts, ftpWatts, day)
        if (changed != adaptation) save(changed)
    }

    private suspend fun save(adaptation: Adaptation) = database.adaptation().saveAdaptation(adaptation)
}
