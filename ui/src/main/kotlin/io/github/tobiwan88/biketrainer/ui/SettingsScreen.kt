package io.github.tobiwan88.biketrainer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.tobiwan88.biketrainer.domain.RiderSettings

class SettingsActions(
    val save: (RiderSettings) -> Unit,
    val exportBackup: () -> Unit,
    val restoreBackup: () -> Unit,
)

@Composable
fun SettingsScreen(settings: RiderSettings?, actions: SettingsActions) {
    val ftp = rememberSaveable { mutableStateOf(settings?.ftpWatts?.toString().orEmpty()) }
    val weight = rememberSaveable { mutableStateOf(settings?.weightKg?.toString().orEmpty()) }
    val difficulty = rememberSaveable { mutableStateOf("${settings?.trainerDifficultyPercent ?: 50}") }
    val smoothing = rememberSaveable { mutableStateOf("${settings?.gradeSmoothingMeters ?: 40.0}") }
    val maxGrade = rememberSaveable { mutableStateOf(settings?.maxGradePercent?.toString().orEmpty()) }
    val edited = parseSettings(ftp.value, weight.value, difficulty.value, smoothing.value, maxGrade.value)

    Column(
        Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        NumberField(R.string.ftp_watts, ftp)
        NumberField(R.string.weight_kg, weight)
        NumberField(R.string.trainer_difficulty, difficulty)
        NumberField(R.string.grade_smoothing, smoothing)
        NumberField(R.string.max_grade, maxGrade)
        edited.exceptionOrNull()?.message?.let { Text(it) }
        Button({ edited.onSuccess(actions.save) }, enabled = edited.isSuccess) { Text(stringResource(R.string.save)) }
        TextButton(actions.exportBackup) { Text(stringResource(R.string.export_backup)) }
        TextButton(actions.restoreBackup) { Text(stringResource(R.string.restore_backup)) }
    }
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

@Composable
private fun NumberField(label: Int, value: MutableState<String>) = OutlinedTextField(
    value = value.value,
    onValueChange = { value.value = it },
    label = { Text(stringResource(label)) },
    singleLine = true,
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    modifier = Modifier.fillMaxWidth(),
)
