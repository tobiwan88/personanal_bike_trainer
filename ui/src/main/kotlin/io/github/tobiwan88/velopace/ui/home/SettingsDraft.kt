package io.github.tobiwan88.velopace.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import io.github.tobiwan88.velopace.domain.Problem
import io.github.tobiwan88.velopace.domain.RiderSettings
import io.github.tobiwan88.velopace.domain.requireInput
import io.github.tobiwan88.velopace.ui.R
import io.github.tobiwan88.velopace.ui.component.MissingInput
import java.time.LocalDate

/** Everything the settings pages edit, as typed. */
internal class SettingsDraft(
    val ftp: MutableState<String>,
    val weight: MutableState<String>,
    val difficulty: MutableState<String>,
    val smoothing: MutableState<String>,
    val maxGrade: MutableState<String>,
    val training: TrainingInput,
    val intervalSounds: MutableState<Boolean>,
    val onlineMap: MutableState<Boolean>,
    val topoMap: MutableState<Boolean>,
    val drinkMinutes: MutableIntState,
    val fanReminder: MutableState<Boolean>,
    val reminderSounds: MutableState<Boolean>,
    val maxHeartRate: MutableState<String>,
    val age: MutableState<String>,
    val intensityPercent: MutableIntState,
    private val year: Int,
) {
    /** A failure says what is not usable. */
    fun edited(): Result<RiderSettings> = runCatching {
        training.applyTo(
            RiderSettings(
                ftpWatts = ftp.value.toIntOrNull() ?: throw MissingInput(R.string.enter_ftp),
                weightKg = weight.value.toDecimalOrNull() ?: throw MissingInput(R.string.enter_weight),
                trainerDifficultyPercent = difficulty.value.toIntOrNull()
                    ?: throw MissingInput(R.string.enter_difficulty),
                gradeSmoothingMeters = smoothing.value.toDecimalOrNull()
                    ?: throw MissingInput(R.string.enter_smoothing),
                maxGradePercent = maxGrade.value.ifBlank { null }?.let {
                    it.toDecimalOrNull() ?: throw MissingInput(R.string.enter_max_grade)
                },
                intervalSounds = intervalSounds.value,
                onlineMap = onlineMap.value,
                topoMap = onlineMap.value && topoMap.value,
                drinkReminderMinutes = drinkMinutes.intValue,
                fanReminder = fanReminder.value,
                reminderSounds = reminderSounds.value,
                maxHeartRateBpm = parseMaxHeartRate(maxHeartRate.value),
                birthYear = parseAge(age.value)?.let { years -> year - years },
            ),
        )
    }
}

@Composable
internal fun rememberSettingsDraft(settings: RiderSettings, intensityPercent: Int): SettingsDraft {
    val year = LocalDate.now().year
    return SettingsDraft(
        ftp = rememberSaveable { mutableStateOf("${settings.ftpWatts}") },
        weight = rememberSaveable { mutableStateOf(settings.weightKg.toInput()) },
        difficulty = rememberSaveable { mutableStateOf("${settings.trainerDifficultyPercent}") },
        smoothing = rememberSaveable { mutableStateOf(settings.gradeSmoothingMeters.toInput()) },
        maxGrade = rememberSaveable { mutableStateOf(settings.maxGradePercent?.toInput().orEmpty()) },
        training = rememberTrainingInput(settings),
        intervalSounds = rememberSaveable { mutableStateOf(settings.intervalSounds) },
        onlineMap = rememberSaveable { mutableStateOf(settings.onlineMap) },
        topoMap = rememberSaveable { mutableStateOf(settings.topoMap) },
        drinkMinutes = rememberSaveable { mutableIntStateOf(settings.drinkReminderMinutes) },
        fanReminder = rememberSaveable { mutableStateOf(settings.fanReminder) },
        reminderSounds = rememberSaveable { mutableStateOf(settings.reminderSounds) },
        maxHeartRate = rememberSaveable { mutableStateOf(settings.maxHeartRateBpm?.toString().orEmpty()) },
        age = rememberSaveable { mutableStateOf(settings.birthYear?.let { "${year - it}" }.orEmpty()) },
        intensityPercent = rememberSaveable { mutableIntStateOf(intensityPercent) },
        year = year,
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
