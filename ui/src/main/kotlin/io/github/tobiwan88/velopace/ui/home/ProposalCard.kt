package io.github.tobiwan88.velopace.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.tobiwan88.velopace.domain.FtpTest
import io.github.tobiwan88.velopace.domain.ProposalKind
import io.github.tobiwan88.velopace.domain.RideRecord
import io.github.tobiwan88.velopace.ui.R
import io.github.tobiwan88.velopace.ui.component.OutlineButton
import io.github.tobiwan88.velopace.ui.component.PrimaryButton
import io.github.tobiwan88.velopace.ui.component.toDecimals
import io.github.tobiwan88.velopace.ui.component.workoutTitle
import io.github.tobiwan88.velopace.workout.plan.AdaptationRules
import io.github.tobiwan88.velopace.workout.plan.FtpBasis
import io.github.tobiwan88.velopace.workout.plan.Proposal
import io.github.tobiwan88.velopace.workout.plan.StruggleSign
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** A change the rider can take or leave, with what it is based on. */
@Composable
internal fun ProposalCard(
    proposal: Proposal,
    intensityPercent: Int,
    accept: () -> Unit,
    decline: () -> Unit,
    importRides: () -> Unit,
) {
    Column(
        Modifier
            .padding(vertical = 4.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(14.dp),
        Arrangement.spacedBy(10.dp),
    ) {
        Text(proposal.title(), style = MaterialTheme.typography.titleLarge)
        when (proposal) {
            is Proposal.EaseBackIn -> {
                val days = proposal.daysWithoutRide
                Body(pluralStringResource(R.plurals.ease_back_why, days, days, proposal.percent))
                Quiet(stringResource(R.string.ease_back_note))
                TextButton(importRides) { Text(stringResource(R.string.ease_back_import)) }
            }
            is Proposal.Intensity -> IntensityReason(proposal)
            is Proposal.Ftp -> {
                FtpReason(proposal)
                proposal.endsIntensityPercent?.let { Quiet(stringResource(R.string.ftp_rise_intensity, it)) }
            }
        }
        val (keep, take) = when (proposal) {
            is Proposal.EaseBackIn -> stringResource(R.string.keep_percent, intensityPercent) to
                stringResource(R.string.start_percent, proposal.percent)
            is Proposal.Intensity -> if (proposal.restartsComeback) {
                stringResource(R.string.keep_rising) to stringResource(R.string.start_percent, proposal.toPercent)
            } else {
                stringResource(R.string.keep_percent, proposal.fromPercent) to
                    stringResource(R.string.use_percent, proposal.toPercent)
            }
            is Proposal.Ftp -> stringResource(R.string.keep_watts, proposal.fromWatts) to
                stringResource(R.string.use_ftp, proposal.toWatts)
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
            OutlineButton(keep, Modifier.weight(1f), decline)
            PrimaryButton(take, Modifier.weight(1f), onClick = accept)
        }
    }
}

@Composable
private fun Proposal.title(): String = when (this) {
    is Proposal.EaseBackIn -> stringResource(R.string.ease_back_title)
    is Proposal.Intensity ->
        stringResource(if (kind == ProposalKind.HARDER) R.string.harder_title else R.string.easier_title)
    is Proposal.Ftp ->
        stringResource(if (toWatts > fromWatts) R.string.raise_ftp_title else R.string.lower_ftp_title, toWatts)
}

@Composable
private fun IntensityReason(proposal: Proposal.Intensity) {
    val isHarder = proposal.kind == ProposalKind.HARDER
    Body(stringResource(if (isHarder) R.string.harder_why else R.string.easier_why))
    proposal.rides.forEach { RideLine(it, showSigns = !isHarder) }
    Quiet(
        if (proposal.restartsComeback) {
            stringResource(R.string.comeback_restart, proposal.toPercent)
        } else {
            stringResource(R.string.intensity_change, proposal.toPercent, proposal.fromPercent)
        },
    )
}

@Composable
private fun FtpReason(proposal: Proposal.Ftp) {
    when (val basis = proposal.basis) {
        is FtpBasis.Test -> {
            val test = stringResource(if (basis.test == FtpTest.RAMP) R.string.ramp_test else R.string.twenty_minute_test)
            Body(
                stringResource(
                    R.string.test_why,
                    test,
                    basis.ride.date(),
                    basis.test.window.inWholeMinutes,
                    basis.bestWatts,
                    basis.test.share.toDecimals(2),
                    basis.estimateWatts,
                ),
            )
            StepLimit(proposal, basis.estimateWatts)
        }
        is FtpBasis.Efforts -> {
            Body(stringResource(R.string.efforts_why))
            basis.efforts.forEach { effort ->
                Column {
                    Body(stringResource(R.string.effort_line, effort.length.inWholeMinutes, effort.watts))
                    Quiet(effort.ride.description())
                }
            }
            val model = basis.criticalPower
            Body(
                if (model == null) {
                    stringResource(R.string.from_twenty_minutes, basis.estimateWatts)
                } else {
                    val reserve = (model.reserveJoules / 1000.0).toDecimals(1)
                    stringResource(R.string.from_critical_power, model.watts, reserve)
                },
            )
            StepLimit(proposal, basis.estimateWatts)
        }
        is FtpBasis.Struggles -> {
            Body(stringResource(R.string.struggles_at_lowest, basis.atPercent))
            basis.rides.forEach { RideLine(it, showSigns = true) }
            Quiet(stringResource(R.string.struggles_rule))
        }
    }
}

@Composable
private fun StepLimit(proposal: Proposal.Ftp, estimateWatts: Int) {
    Quiet(stringResource(R.string.estimate_note))
    if (proposal.toWatts != estimateWatts) {
        val limit = if (proposal.toWatts > proposal.fromWatts) R.string.rise_limit else R.string.fall_limit
        Quiet(stringResource(limit))
    }
}

@Composable
private fun RideLine(ride: RideRecord, showSigns: Boolean) {
    Column {
        Body(workoutTitle(ride.title))
        val rating = ride.effort?.let { stringResource(R.string.rated, it) }
        val signs = if (showSigns) AdaptationRules.struggleSigns(ride).map { it.text(ride) } else listOfNotNull(rating)
        Quiet((listOf(ride.date()) + signs).joinToString(" · "))
    }
}

@Composable
private fun StruggleSign.text(ride: RideRecord): String = when (this) {
    StruggleSign.CUT_SHORT -> stringResource(R.string.sign_cut_short)
    StruggleSign.ERG_OFF -> stringResource(R.string.erg_off)
    StruggleSign.EASED -> stringResource(R.string.sign_eased, ride.outcome?.intensityDropPercent ?: 0)
    StruggleSign.TOO_HARD -> stringResource(R.string.too_hard)
    StruggleSign.ALL_OUT -> stringResource(R.string.rated, ride.effort ?: 0)
}

private fun RideRecord.date(): String = day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))

@Composable
private fun RideRecord.description(): String {
    val name = if (isImported) stringResource(R.string.imported_ride, title) else workoutTitle(title)
    return "${date()} · $name"
}

@Composable
private fun Body(text: String) = Text(text, style = MaterialTheme.typography.bodyMedium)
