package io.github.tobiwan88.biketrainer.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.tobiwan88.biketrainer.domain.Adaptation
import io.github.tobiwan88.biketrainer.domain.Problem
import io.github.tobiwan88.biketrainer.domain.RiderSettings
import io.github.tobiwan88.biketrainer.domain.TrainingGoal
import io.github.tobiwan88.biketrainer.domain.requireInput
import io.github.tobiwan88.biketrainer.ui.R
import io.github.tobiwan88.biketrainer.ui.component.ChoiceRow
import io.github.tobiwan88.biketrainer.ui.component.MissingInput
import io.github.tobiwan88.biketrainer.ui.component.OutlineButton
import io.github.tobiwan88.biketrainer.ui.component.Page
import io.github.tobiwan88.biketrainer.ui.component.PrimaryButton
import io.github.tobiwan88.biketrainer.ui.component.explain
import java.text.DecimalFormatSymbols
import java.time.LocalDate

class SettingsActions(
    val save: (RiderSettings, intensityPercent: Int) -> Unit,
    val exportBackup: () -> Unit,
    val restoreBackup: () -> Unit,
    val back: () -> Unit,
    val endComeback: () -> Unit = {},
    val health: HealthActions = HealthActions(),
)

/** [comebackPercent] is set while workouts start lower after a break. */
data class IntensitySetting(val percent: Int = 100, val comebackPercent: Int? = null)

@Composable
fun SettingsScreen(
    settings: RiderSettings,
    actions: SettingsActions,
    intensity: IntensitySetting = IntensitySetting(),
    health: HealthSetting = HealthSetting(),
) {
    val resources = LocalResources.current
    val ftp = rememberSaveable { mutableStateOf(settings.ftpWatts.toString()) }
    val weight = rememberSaveable { mutableStateOf(settings.weightKg.toInput()) }
    val difficulty = rememberSaveable { mutableStateOf("${settings.trainerDifficultyPercent}") }
    val smoothing = rememberSaveable { mutableStateOf(settings.gradeSmoothingMeters.toInput()) }
    val maxGrade = rememberSaveable { mutableStateOf(settings.maxGradePercent?.toInput().orEmpty()) }
    val training = rememberTrainingInput(settings)
    var intervalSounds by rememberSaveable { mutableStateOf(settings.intervalSounds) }
    var onlineMap by rememberSaveable { mutableStateOf(settings.onlineMap) }
    var topoMap by rememberSaveable { mutableStateOf(settings.topoMap) }
    var drinkMinutes by rememberSaveable { mutableIntStateOf(settings.drinkReminderMinutes) }
    var fanReminder by rememberSaveable { mutableStateOf(settings.fanReminder) }
    var reminderSounds by rememberSaveable { mutableStateOf(settings.reminderSounds) }
    val year = LocalDate.now().year
    val maxHeartRate = rememberSaveable { mutableStateOf(settings.maxHeartRateBpm?.toString().orEmpty()) }
    val age = rememberSaveable { mutableStateOf(settings.birthYear?.let { "${year - it}" }.orEmpty()) }
    var intensityPercent by rememberSaveable { mutableIntStateOf(intensity.percent) }
    var isAboutShown by rememberSaveable { mutableStateOf(false) }
    // Shown from here, so that what is typed above survives a look at it.
    if (isAboutShown) return AboutScreen { isAboutShown = false }
    val edited = parseSettings(ftp.value, weight.value, difficulty.value, smoothing.value, maxGrade.value)
        .mapCatching {
            training.applyTo(it).copy(
                intervalSounds = intervalSounds,
                onlineMap = onlineMap,
                topoMap = onlineMap && topoMap,
                drinkReminderMinutes = drinkMinutes,
                fanReminder = fanReminder,
                reminderSounds = reminderSounds,
                maxHeartRateBpm = parseMaxHeartRate(maxHeartRate.value),
                birthYear = parseAge(age.value)?.let { years -> year - years },
            )
        }

    Page(
        title = stringResource(R.string.settings),
        onBack = actions.back,
        bottomAction = {
            edited.exceptionOrNull()?.let { Quiet(resources.explain(it, R.string.enter_ftp)) }
            PrimaryButton(stringResource(R.string.save), Modifier.fillMaxWidth(), edited.isSuccess) {
                edited.onSuccess { actions.save(it, intensityPercent) }
            }
        },
    ) {
        NumberField(R.string.ftp_watts, R.string.ftp_hint, ftp)
        NumberField(R.string.weight_kg, R.string.weight_hint, weight)
        Text(stringResource(R.string.training), style = MaterialTheme.typography.titleLarge)
        TrainingFields(training)
        Text(stringResource(R.string.riding), style = MaterialTheme.typography.titleLarge)
        CheckRow(R.string.interval_sounds, intervalSounds) { intervalSounds = it }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.workout_intensity))
            val choices = Adaptation.INTENSITY_CHOICES
                .filter { it <= 100 || !training.needsClearance.value }
                .map { it to stringResource(R.string.percent, it) }
            ChoiceRow(choices, intensityPercent, { intensityPercent = it })
            Quiet(stringResource(R.string.workout_intensity_hint))
            intensity.comebackPercent?.let {
                Quiet(stringResource(R.string.easing_back, it))
                TextButton(actions.endComeback, Modifier.offset(x = (-12).dp)) {
                    Text(stringResource(R.string.end_easing_back))
                }
            }
        }
        Text(stringResource(R.string.reminders), style = MaterialTheme.typography.titleLarge)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.drink_reminder))
            val choices = RiderSettings.DRINK_REMINDER_CHOICES.map {
                it to if (it == 0) stringResource(R.string.off) else stringResource(R.string.minutes, it)
            }
            ChoiceRow(choices, drinkMinutes, { drinkMinutes = it })
        }
        CheckRow(R.string.fan_reminder, fanReminder) { fanReminder = it }
        CheckRow(R.string.reminder_sounds, reminderSounds) { reminderSounds = it }
        Text(stringResource(R.string.heart_rate_notice), style = MaterialTheme.typography.titleLarge)
        Quiet(stringResource(R.string.heart_rate_notice_hint))
        NumberField(R.string.max_heart_rate, R.string.max_heart_rate_hint, maxHeartRate)
        NumberField(R.string.age, R.string.age_hint, age)
        Text(stringResource(R.string.route_rides), style = MaterialTheme.typography.titleLarge)
        NumberField(R.string.trainer_difficulty, R.string.trainer_difficulty_hint, difficulty)
        NumberField(R.string.grade_smoothing, R.string.grade_smoothing_hint, smoothing)
        NumberField(R.string.max_grade, R.string.max_grade_hint, maxGrade)
        CheckRow(R.string.online_map, onlineMap) {
            onlineMap = it
            // Turning the map off withdraws both consents.
            if (!it) topoMap = false
        }
        if (onlineMap) CheckRow(R.string.topo_map, topoMap) { topoMap = it }
        HealthSection(health, actions.health)
        Text(stringResource(R.string.backup), style = MaterialTheme.typography.titleLarge)
        OutlineButton(stringResource(R.string.export_backup), Modifier.fillMaxWidth(), actions.exportBackup)
        OutlineButton(stringResource(R.string.restore_backup), Modifier.fillMaxWidth(), actions.restoreBackup)
        Quiet(stringResource(R.string.restore_hint))
        TextButton({ isAboutShown = true }, Modifier.offset(x = (-12).dp)) {
            Text(stringResource(R.string.about_privacy_licences))
        }
    }
}

/** What the suggestions and the plan are built from, as typed. */
internal class TrainingInput(
    val goal: MutableState<TrainingGoal>,
    val rides: MutableState<String>,
    val minutes: MutableState<String>,
    val needsClearance: MutableState<Boolean>,
) {
    /** Throws if something typed is not usable. */
    fun applyTo(settings: RiderSettings) = settings.copy(
        goal = goal.value,
        ridesPerWeek = rides.value.toIntOrNull() ?: throw MissingInput(R.string.enter_rides),
        minutesPerRide = minutes.value.toIntOrNull() ?: throw MissingInput(R.string.enter_minutes),
        needsMedicalClearance = needsClearance.value,
    )
}

@Composable
internal fun rememberTrainingInput(settings: RiderSettings?) = TrainingInput(
    rememberSaveable { mutableStateOf(settings?.goal ?: TrainingGoal.FTP) },
    rememberSaveable { mutableStateOf("${settings?.ridesPerWeek ?: 3}") },
    rememberSaveable { mutableStateOf("${settings?.minutesPerRide ?: 45}") },
    rememberSaveable { mutableStateOf(settings?.needsMedicalClearance ?: false) },
)

@Composable
internal fun TrainingFields(input: TrainingInput) {
    val goals = listOf(
        TrainingGoal.FTP to stringResource(R.string.goal_ftp),
        TrainingGoal.FITNESS to stringResource(R.string.goal_fitness),
    )
    ChoiceRow(goals, input.goal.value, { input.goal.value = it })
    NumberField(R.string.rides_per_week, R.string.rides_per_week_hint, input.rides)
    NumberField(R.string.minutes_per_ride, R.string.minutes_per_ride_hint, input.minutes)
    CheckRow(R.string.medical_question, input.needsClearance.value) { input.needsClearance.value = it }
}

@Composable
internal fun CheckRow(label: Int, isChecked: Boolean, onChange: (Boolean) -> Unit) = Row(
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
            ftpWatts = ftp.toIntOrNull() ?: throw MissingInput(R.string.enter_ftp),
            weightKg = weight.toDecimalOrNull() ?: throw MissingInput(R.string.enter_weight),
            trainerDifficultyPercent = difficulty.toIntOrNull() ?: throw MissingInput(R.string.enter_difficulty),
            gradeSmoothingMeters = smoothing.toDecimalOrNull() ?: throw MissingInput(R.string.enter_smoothing),
            maxGradePercent = maxGrade.ifBlank { null }?.let {
                it.toDecimalOrNull() ?: throw MissingInput(R.string.enter_max_grade)
            },
        )
    }

/** Null if left empty. */
private fun parseMaxHeartRate(typed: String): Int? =
    typed.ifBlank { null }?.let { it.toIntOrNull() ?: throw MissingInput(R.string.enter_max_heart_rate) }

private fun parseAge(typed: String): Int? = typed.ifBlank { null }?.let {
    val years = it.toIntOrNull() ?: throw MissingInput(R.string.enter_age)
    requireInput(years in RiderSettings.AGE_RANGE, Problem.AGE_OUT_OF_RANGE) { "Age must be between 10 and 100" }
    years
}

internal fun String.toDecimalOrNull() = replace(',', '.').toDoubleOrNull()

/** Written with the decimal separator of the rider's language, without grouping. */
internal fun Double.toInput() =
    toString().removeSuffix(".0").replace('.', DecimalFormatSymbols.getInstance().decimalSeparator)

@Composable
internal fun NumberField(label: Int, hint: Int, value: MutableState<String>) = OutlinedTextField(
    value = value.value,
    onValueChange = { value.value = it },
    label = { Text(stringResource(label)) },
    supportingText = { Text(stringResource(hint)) },
    singleLine = true,
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    modifier = Modifier.fillMaxWidth(),
)
