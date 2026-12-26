package io.github.tobiwan88.velopace.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.tobiwan88.velopace.domain.FtpTest
import io.github.tobiwan88.velopace.domain.RiderSettings
import io.github.tobiwan88.velopace.ui.R
import io.github.tobiwan88.velopace.ui.component.MissingInput
import io.github.tobiwan88.velopace.ui.component.OutlineButton
import io.github.tobiwan88.velopace.ui.component.Page
import io.github.tobiwan88.velopace.ui.component.PrimaryButton
import io.github.tobiwan88.velopace.ui.component.explain
import io.github.tobiwan88.velopace.ui.component.workoutTitle
import io.github.tobiwan88.velopace.workout.plan.WorkoutCatalogue

/** [finish] stores the rider's profile. With an FTP test it opens that test afterwards. */
class OnboardingActions(
    val chooseTrainer: () -> Unit,
    val chooseStrap: () -> Unit,
    val restoreBackup: () -> Unit,
    val finish: (RiderSettings, FtpTest?) -> Unit,
)

private enum class SetupStep(val title: Int) {
    RIDER(R.string.about_you),
    TRAINING(R.string.your_training),
    DEVICES(R.string.your_devices),
}

/** Asks on the first start for the rider's profile. Everything can be skipped and changed later. */
@Composable
fun OnboardingScreen(trainerName: String?, strapName: String?, actions: OnboardingActions) {
    val resources = LocalResources.current
    var stepIndex by rememberSaveable { mutableIntStateOf(0) }
    val step = SetupStep.entries[stepIndex]
    val weight = rememberSaveable { mutableStateOf("") }
    val ftp = rememberSaveable { mutableStateOf("") }
    var isFtpUnknown by rememberSaveable { mutableStateOf(false) }
    val training = rememberTrainingInput(null)
    var isAboutShown by rememberSaveable { mutableStateOf(false) }
    if (isAboutShown) return AboutScreen { isAboutShown = false }
    BackHandler(stepIndex > 0) { stepIndex-- }

    val weightKg = weight.value.toDecimalOrNull()?.takeIf { it in RiderSettings.WEIGHT_RANGE_KG }
    val carefulFtp = RiderSettings.carefulFtpWatts(weightKg ?: RiderSettings.DEFAULT_WEIGHT_KG)
    val rider = runCatching {
        val kilograms = weight.value.toDecimalOrNull() ?: throw MissingInput(R.string.enter_weight)
        val watts = if (isFtpUnknown) {
            RiderSettings.carefulFtpWatts(kilograms)
        } else {
            ftp.value.toIntOrNull() ?: throw MissingInput(R.string.enter_ftp_or_unknown)
        }
        RiderSettings(ftpWatts = watts, weightKg = kilograms)
    }
    val profile = rider.mapCatching(training::applyTo)
    val entered = if (step == SetupStep.RIDER) rider else profile
    // Skipping keeps what can be used of the answers so far.
    val skipped = RiderSettings(
        ftpWatts = ftp.value.toIntOrNull()?.takeIf { !isFtpUnknown && it in RiderSettings.FTP_RANGE_WATTS } ?: carefulFtp,
        weightKg = weightKg ?: RiderSettings.DEFAULT_WEIGHT_KG,
        goal = training.goal.value,
        ridesPerWeek = training.rides.value.toIntOrNull()?.takeIf { it in RiderSettings.RIDES_PER_WEEK_RANGE }
            ?: RiderSettings.DEFAULT_RIDES_PER_WEEK,
        minutesPerRide = training.minutes.value.toIntOrNull()?.takeIf { it in RiderSettings.MINUTES_PER_RIDE_RANGE }
            ?: RiderSettings.DEFAULT_MINUTES_PER_RIDE,
        needsMedicalClearance = training.needsClearance.value,
    )

    // Each step starts at its top.
    key(step) {
        Page(
            title = stringResource(step.title),
            onBack = if (stepIndex > 0) ({ stepIndex-- }) else null,
            topAction = {
                // The last step has nothing left to skip.
                if (step != SetupStep.DEVICES) {
                    TextButton({ actions.finish(skipped, null) }) { Text(stringResource(R.string.skip_setup)) }
                }
            },
            bottomAction = {
                // Nothing typed yet is not a mistake worth pointing out.
                val isUntouched = step == SetupStep.RIDER && weight.value.isEmpty() && ftp.value.isEmpty()
                entered.exceptionOrNull()?.takeUnless { isUntouched }?.let {
                    Quiet(resources.explain(it, R.string.enter_weight))
                }
                if (step == SetupStep.DEVICES) {
                    PrimaryButton(stringResource(R.string.get_started), Modifier.fillMaxWidth(), profile.isSuccess) {
                        profile.onSuccess { actions.finish(it, null) }
                    }
                } else {
                    PrimaryButton(stringResource(R.string.next), Modifier.fillMaxWidth(), entered.isSuccess) { stepIndex++ }
                }
            },
        ) {
            Quiet(stringResource(R.string.setup_step, stepIndex + 1, SetupStep.entries.size))
            when (step) {
                SetupStep.RIDER -> {
                    Text(stringResource(R.string.first_start))
                    NumberField(R.string.weight_kg, R.string.weight_hint, weight)
                    if (isFtpUnknown) {
                        Quiet(
                            weightKg?.let { stringResource(R.string.careful_ftp, carefulFtp) }
                                ?: stringResource(R.string.ftp_unknown_hint),
                        )
                    } else {
                        NumberField(R.string.ftp_watts, R.string.ftp_hint, ftp)
                    }
                    CheckRow(R.string.ftp_unknown, isFtpUnknown) { isFtpUnknown = it }
                    Quiet(stringResource(R.string.skip_setup_hint, skipped.weightKg.toInput(), skipped.ftpWatts))
                    Column {
                        TextButton(actions.restoreBackup, Modifier.offset(x = (-12).dp)) {
                            Text(stringResource(R.string.restore_existing))
                        }
                        TextButton({ isAboutShown = true }, Modifier.offset(x = (-12).dp)) {
                            Text(stringResource(R.string.about_privacy_licences))
                        }
                    }
                }
                SetupStep.TRAINING -> TrainingFields(training)
                SetupStep.DEVICES -> {
                    Text(stringResource(R.string.devices_hint))
                    Column {
                        val trainer = trainerName ?: stringResource(R.string.simulated_trainer)
                        ValueRow(stringResource(R.string.trainer), trainer, R.drawable.ic_trainer, actions.chooseTrainer)
                        ValueRow(stringResource(R.string.heart_rate), strapName ?: stringResource(R.string.none), R.drawable.ic_heart, actions.chooseStrap)
                    }
                    if (trainerName == null) Quiet(stringResource(R.string.sim_hint))
                    if (isFtpUnknown) profile.onSuccess { FtpTestOffer(it, actions.finish) }
                }
            }
        }
    }
}

@Composable
private fun FtpTestOffer(profile: RiderSettings, finish: (RiderSettings, FtpTest?) -> Unit) {
    if (profile.needsMedicalClearance) return Quiet(stringResource(R.string.ftp_test_blocked))
    Text(stringResource(R.string.ftp_test_offer, profile.ftpWatts))
    FtpTest.entries.forEach { test ->
        OutlineButton(workoutTitle(WorkoutCatalogue.ftpTest(test).name), Modifier.fillMaxWidth()) { finish(profile, test) }
    }
}
