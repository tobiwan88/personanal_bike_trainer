package io.github.tobiwan88.biketrainer.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.tobiwan88.biketrainer.ui.R

/** Puts a workout into one of the [folders], into a new one or, with null, into none. */
@Composable
internal fun ChooseFolderDialog(current: String?, folders: List<String>, move: (String?) -> Unit, dismiss: () -> Unit) {
    var newName by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(R.string.move_to_folder)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                (listOf(null) + folders).forEach { folder ->
                    val isCurrent = folder == current
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .selectable(isCurrent, role = Role.RadioButton) { move(folder) },
                        Arrangement.spacedBy(12.dp),
                        Alignment.CenterVertically,
                    ) {
                        RadioButton(isCurrent, onClick = null)
                        Text(folder ?: stringResource(R.string.no_folder), style = MaterialTheme.typography.titleMedium)
                    }
                }
                OutlinedTextField(
                    newName,
                    { newName = it },
                    Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.new_folder)) },
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton({ move(newName.trim()) }, enabled = newName.isNotBlank()) {
                Text(stringResource(R.string.create_folder))
            }
        },
        dismissButton = { TextButton(dismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** [change] gets the new name, or null to delete the folder. */
@Composable
internal fun EditFolderDialog(folder: String, change: (String?) -> Unit, dismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(folder) }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(R.string.edit_folder)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    name,
                    { name = it },
                    Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.folder_name)) },
                    singleLine = true,
                )
                Text(stringResource(R.string.delete_folder_hint))
                TextButton({ change(null) }) {
                    Text(stringResource(R.string.delete_folder), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton({ change(name.trim()) }, enabled = name.isNotBlank()) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(dismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
