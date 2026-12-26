package io.github.tobiwan88.velopace.ui.home

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import io.github.tobiwan88.velopace.ui.R
import io.github.tobiwan88.velopace.ui.component.OutlineButton
import io.github.tobiwan88.velopace.ui.component.PrimaryButton
import java.time.LocalDate

class SourceSetting(
    val title: Int,
    val terms: Int,
    val privacy: Int,
    val active: Boolean = false,
    val busy: Boolean = false,
    val message: String = "",
    val expiry: LocalDate? = null,
    val initial: () -> String = { "" },
    val enable: (String, LocalDate?) -> Unit = { _, _ -> },
    val disable: () -> Unit = {},
)

@Composable
internal fun SourceSection(source: SourceSetting, fetch: () -> Unit) {
    Text(stringResource(source.terms))
    Quiet(stringResource(source.privacy))
    if (source.message.isNotEmpty()) Text(source.message)
    if (source.active) {
        source.expiry?.takeIf { it <= LocalDate.now().plusDays(7) }?.let {
            Text(stringResource(R.string.source_due, it.toString()))
        }
        PrimaryButton(
            stringResource(if (source.busy) R.string.source_busy else R.string.source_fetch),
            Modifier.fillMaxWidth(), !source.busy, fetch,
        )
        if (!source.busy) OutlineButton(stringResource(R.string.source_off), Modifier.fillMaxWidth(), source.disable)
    } else {
        var key by remember { mutableStateOf(source.initial()) }
        var date by remember { mutableStateOf("") }
        val expiry = runCatching { LocalDate.parse(date) }.getOrNull()
        OutlinedTextField(
            key, { key = it.trim() }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text(stringResource(R.string.source_key)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            visualTransformation = PasswordVisualTransformation(),
        )
        OutlinedTextField(
            date, { date = it }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text(stringResource(R.string.source_date)) }, isError = date.isNotEmpty() && expiry == null,
        )
        PrimaryButton(
            stringResource(R.string.source_on), Modifier.fillMaxWidth(),
            !source.busy && key.isNotEmpty() && key.all { it.code in 33..126 } && (date.isEmpty() || expiry != null),
        ) {
            source.enable(key, expiry)
        }
    }
}
