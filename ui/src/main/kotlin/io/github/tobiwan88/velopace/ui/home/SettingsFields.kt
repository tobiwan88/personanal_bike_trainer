package io.github.tobiwan88.velopace.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.tobiwan88.velopace.domain.RiderSettings
import io.github.tobiwan88.velopace.domain.TrainingGoal
import io.github.tobiwan88.velopace.ui.R
import io.github.tobiwan88.velopace.ui.component.ChoiceRow
import io.github.tobiwan88.velopace.ui.component.MissingInput
import java.text.DecimalFormatSymbols

/** Inputs that the settings share with the setup on the first start. */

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
    rememberSaveable { mutableStateOf(settings?.goal ?: RiderSettings.DEFAULT_GOAL) },
    rememberSaveable { mutableStateOf("${settings?.ridesPerWeek ?: RiderSettings.DEFAULT_RIDES_PER_WEEK}") },
    rememberSaveable { mutableStateOf("${settings?.minutesPerRide ?: RiderSettings.DEFAULT_MINUTES_PER_RIDE}") },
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
