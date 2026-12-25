package io.github.tobiwan88.biketrainer.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.tobiwan88.biketrainer.domain.RiderSettings
import io.github.tobiwan88.biketrainer.domain.TrainingGoal
import io.github.tobiwan88.biketrainer.ui.R
import io.github.tobiwan88.biketrainer.ui.component.ChoiceRow
import io.github.tobiwan88.biketrainer.ui.component.OutlineButton
import io.github.tobiwan88.biketrainer.ui.component.Page
import io.github.tobiwan88.biketrainer.ui.component.PrimaryButton

class SettingsActions(
    val save: (RiderSettings) -> Unit,
    val exportBackup: () -> Unit,
    val restoreBackup: () -> Unit,
    val back: () -> Unit,
)

/** Without [settings] this is the first start, which only asks for what a ride needs. */
@Composable
fun SettingsScreen(settings: RiderSettings?, actions: SettingsActions) {
    val isFirstStart = settings == null
    val ftp = rememberSaveable { mutableStateOf(settings?.ftpWatts?.toString().orEmpty()) }
    val weight = rememberSaveable { mutableStateOf(settings?.weightKg?.toInput().orEmpty()) }
    val difficulty = rememberSaveable { mutableStateOf("${settings?.trainerDifficultyPercent ?: 50}") }
    val smoothing = rememberSaveable { mutableStateOf((settings?.gradeSmoothingMeters ?: 40.0).toInput()) }
    val maxGrade = rememberSaveable { mutableStateOf(settings?.maxGradePercent?.toInput().orEmpty()) }
    var goal by rememberSaveable { mutableStateOf(settings?.goal ?: TrainingGoal.FTP) }
    val rides = rememberSaveable { mutableStateOf("${settings?.ridesPerWeek ?: 3}") }
    val minutes = rememberSaveable { mutableStateOf("${settings?.minutesPerRide ?: 45}") }
    var needsClearance by rememberSaveable { mutableStateOf(settings?.needsMedicalClearance ?: false) }
    var intervalSounds by rememberSaveable { mutableStateOf(settings?.intervalSounds ?: true) }
    var onlineMap by rememberSaveable { mutableStateOf(settings?.onlineMap ?: false) }
    var isAboutShown by rememberSaveable { mutableStateOf(false) }
    // Shown from here, so that what is typed above survives a look at it.
    if (isAboutShown) return AboutScreen { isAboutShown = false }
    val edited = parseSettings(ftp.value, weight.value, difficulty.value, smoothing.value, maxGrade.value)
        .mapCatching {
            it.copy(
                goal = goal,
                ridesPerWeek = requireNotNull(rides.value.toIntOrNull()) { "Enter your rides per week" },
                minutesPerRide = requireNotNull(minutes.value.toIntOrNull()) { "Enter your minutes per ride" },
                needsMedicalClearance = needsClearance,
                intervalSounds = intervalSounds,
                onlineMap = onlineMap,
            )
        }

    Page(
        title = stringResource(if (isFirstStart) R.string.about_you else R.string.settings),
        onBack = actions.back.takeUnless { isFirstStart },
        bottomAction = {
            edited.exceptionOrNull()?.message?.let { Quiet(it) }
            val label = stringResource(if (isFirstStart) R.string.get_started else R.string.save)
            PrimaryButton(label, Modifier.fillMaxWidth(), edited.isSuccess) { edited.onSuccess(actions.save) }
        },
    ) {
        if (isFirstStart) Text(stringResource(R.string.first_start))
        NumberField(R.string.ftp_watts, R.string.ftp_hint, ftp)
        NumberField(R.string.weight_kg, R.string.weight_hint, weight)
        Text(stringResource(R.string.training), style = MaterialTheme.typography.titleLarge)
        val goals = listOf(
            TrainingGoal.FTP to stringResource(R.string.goal_ftp),
            TrainingGoal.FITNESS to stringResource(R.string.goal_fitness),
        )
        ChoiceRow(goals, goal, { goal = it })
        NumberField(R.string.rides_per_week, R.string.rides_per_week_hint, rides)
        NumberField(R.string.minutes_per_ride, R.string.minutes_per_ride_hint, minutes)
        CheckRow(R.string.medical_question, needsClearance) { needsClearance = it }
        if (!isFirstStart) {
            Text(stringResource(R.string.riding), style = MaterialTheme.typography.titleLarge)
            CheckRow(R.string.interval_sounds, intervalSounds) { intervalSounds = it }
            Text(stringResource(R.string.route_rides), style = MaterialTheme.typography.titleLarge)
            NumberField(R.string.trainer_difficulty, R.string.trainer_difficulty_hint, difficulty)
            NumberField(R.string.grade_smoothing, R.string.grade_smoothing_hint, smoothing)
            NumberField(R.string.max_grade, R.string.max_grade_hint, maxGrade)
            CheckRow(R.string.online_map, onlineMap) { onlineMap = it }
        }
        if (isFirstStart) {
            TextButton(actions.restoreBackup, Modifier.offset(x = (-12).dp)) { Text(stringResource(R.string.restore_existing)) }
        } else {
            Text(stringResource(R.string.backup), style = MaterialTheme.typography.titleLarge)
            OutlineButton(stringResource(R.string.export_backup), Modifier.fillMaxWidth(), actions.exportBackup)
            OutlineButton(stringResource(R.string.restore_backup), Modifier.fillMaxWidth(), actions.restoreBackup)
            Quiet(stringResource(R.string.restore_hint))
        }
        TextButton({ isAboutShown = true }, Modifier.offset(x = (-12).dp)) {
            Text(stringResource(R.string.about_privacy_licences))
        }
    }
}

@Composable
private fun CheckRow(label: Int, isChecked: Boolean, onChange: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().toggleable(isChecked, role = Role.Checkbox, onValueChange = onChange),
    Arrangement.spacedBy(12.dp),
    Alignment.CenterVertically,
) {
    Checkbox(isChecked, onCheckedChange = null)
    Text(stringResource(label), Modifier.weight(1f))
}

private fun parseSettings(ftp: String, weight: String, difficulty: String, smoothing: String, maxGrade: String) =
    runCatching {
        RiderSettings(
            ftpWatts = requireNotNull(ftp.toIntOrNull()) { "Enter your FTP" },
            weightKg = requireNotNull(weight.toDecimalOrNull()) { "Enter your weight" },
            trainerDifficultyPercent = requireNotNull(difficulty.toIntOrNull()) { "Enter the trainer difficulty" },
            gradeSmoothingMeters = requireNotNull(smoothing.toDecimalOrNull()) { "Enter the grade smoothing" },
            maxGradePercent = maxGrade.ifBlank { null }?.let {
                requireNotNull(it.toDecimalOrNull()) { "Enter a valid maximum grade" }
            },
        )
    }

private fun String.toDecimalOrNull() = replace(',', '.').toDoubleOrNull()

private fun Double.toInput() = toString().removeSuffix(".0")

@Composable
private fun NumberField(label: Int, hint: Int, value: MutableState<String>) = OutlinedTextField(
    value = value.value,
    onValueChange = { value.value = it },
    label = { Text(stringResource(label)) },
    supportingText = { Text(stringResource(hint)) },
    singleLine = true,
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    modifier = Modifier.fillMaxWidth(),
)
