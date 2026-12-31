package io.github.tobiwan88.velopace.ui.detail

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import io.github.tobiwan88.velopace.domain.Workout
import io.github.tobiwan88.velopace.ui.R
import io.github.tobiwan88.velopace.workout.CadencePlan

internal class CadenceSelection(
    val enabled: MutableState<Boolean>,
    val easy: MutableState<Int>,
    val hard: MutableState<Int>,
    val drill: MutableState<Boolean>,
) {
    val plan get() = if (enabled.value) CadencePlan(easy.value, hard.value, drill.value) else null
}

@Composable
internal fun rememberCadenceSelection(workout: Workout) = CadenceSelection(
    rememberSaveable(workout) { mutableStateOf(false) },
    rememberSaveable(workout) { mutableStateOf(80) },
    rememberSaveable(workout) { mutableStateOf(90) },
    rememberSaveable(workout) { mutableStateOf(false) },
)

@Composable
internal fun CadenceControls(selection: CadenceSelection) {
    Column {
        Toggle(stringResource(R.string.cadence_coaching), selection.enabled)
        if (selection.enabled.value) {
            Target(stringResource(R.string.cadence_easy), selection.easy)
            Target(stringResource(R.string.cadence_hard), selection.hard)
            Toggle(stringResource(R.string.cadence_drill), selection.drill)
        }
    }
}

@Composable
private fun Toggle(label: String, state: MutableState<Boolean>) {
    Row(
        Modifier.fillMaxWidth().toggleable(state.value, role = Role.Switch) { state.value = it },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f))
        Switch(state.value, onCheckedChange = null)
    }
}

@Composable
private fun Target(label: String, rpm: MutableState<Int>) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        TextButton({ rpm.value -= 5 }, enabled = rpm.value > CadencePlan.RANGE.first) { Text("−5") }
        Text(stringResource(R.string.cadence_rpm, rpm.value))
        TextButton({ rpm.value += 5 }, enabled = rpm.value < CadencePlan.RANGE.last) { Text("+5") }
    }
}
