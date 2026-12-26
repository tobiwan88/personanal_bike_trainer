package io.github.tobiwan88.biketrainer.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.tobiwan88.biketrainer.domain.Adaptation
import io.github.tobiwan88.biketrainer.domain.RiderSettings
import io.github.tobiwan88.biketrainer.ui.R
import io.github.tobiwan88.biketrainer.ui.component.ChoiceRow
import io.github.tobiwan88.biketrainer.ui.component.OutlineButton

@Composable
internal fun RiderPage(draft: SettingsDraft) {
    NumberField(R.string.ftp_watts, R.string.ftp_hint, draft.ftp)
    NumberField(R.string.weight_kg, R.string.weight_hint, draft.weight)
    Heading(R.string.heart_rate_notice)
    Quiet(stringResource(R.string.heart_rate_notice_hint))
    NumberField(R.string.max_heart_rate, R.string.max_heart_rate_hint, draft.maxHeartRate)
    NumberField(R.string.age, R.string.age_hint, draft.age)
}

@Composable
internal fun TrainingPage(draft: SettingsDraft, comebackPercent: Int?, endComeback: () -> Unit) {
    TrainingFields(draft.training)
    var intensityPercent by draft.intensityPercent
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.workout_intensity))
        val choices = Adaptation.INTENSITY_CHOICES
            .filter { it <= 100 || !draft.training.needsClearance.value }
            .map { it to stringResource(R.string.percent, it) }
        ChoiceRow(choices, intensityPercent, { intensityPercent = it })
        Quiet(stringResource(R.string.workout_intensity_hint))
        comebackPercent?.let {
            Quiet(stringResource(R.string.easing_back, it))
            TextButton(endComeback, Modifier.offset(x = (-12).dp)) {
                Text(stringResource(R.string.end_easing_back))
            }
        }
    }
}

@Composable
internal fun RidePage(draft: SettingsDraft) {
    var intervalSounds by draft.intervalSounds
    var drinkMinutes by draft.drinkMinutes
    var fanReminder by draft.fanReminder
    var reminderSounds by draft.reminderSounds
    CheckRow(R.string.interval_sounds, intervalSounds) { intervalSounds = it }
    Heading(R.string.reminders)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.drink_reminder))
        val choices = RiderSettings.DRINK_REMINDER_CHOICES.map {
            it to if (it == 0) stringResource(R.string.off) else stringResource(R.string.minutes, it)
        }
        ChoiceRow(choices, drinkMinutes, { drinkMinutes = it })
    }
    CheckRow(R.string.fan_reminder, fanReminder) { fanReminder = it }
    CheckRow(R.string.reminder_sounds, reminderSounds) { reminderSounds = it }
}

@Composable
internal fun RoutesPage(draft: SettingsDraft) {
    var onlineMap by draft.onlineMap
    var topoMap by draft.topoMap
    NumberField(R.string.trainer_difficulty, R.string.trainer_difficulty_hint, draft.difficulty)
    NumberField(R.string.grade_smoothing, R.string.grade_smoothing_hint, draft.smoothing)
    NumberField(R.string.max_grade, R.string.max_grade_hint, draft.maxGrade)
    CheckRow(R.string.online_map, onlineMap) {
        onlineMap = it
        // Turning the map off withdraws both consents.
        if (!it) topoMap = false
    }
    if (onlineMap) CheckRow(R.string.topo_map, topoMap) { topoMap = it }
}

/** Both act at once, without Save. */
@Composable
internal fun BackupPage(actions: SettingsActions) {
    OutlineButton(stringResource(R.string.export_backup), Modifier.fillMaxWidth(), actions.exportBackup)
    OutlineButton(stringResource(R.string.restore_backup), Modifier.fillMaxWidth(), actions.restoreBackup)
    Quiet(stringResource(R.string.restore_hint))
}

@Composable
private fun Heading(text: Int) = Text(stringResource(text), style = MaterialTheme.typography.titleLarge)
