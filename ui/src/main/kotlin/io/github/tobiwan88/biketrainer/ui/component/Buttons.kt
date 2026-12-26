package io.github.tobiwan88.biketrainer.ui.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.tobiwan88.biketrainer.ui.R

internal val ButtonShape = RoundedCornerShape(4.dp)
internal val TouchHeight = 64.dp

/** Narrow, so that labels stay on one line when buttons share a row. */
private val LabelPadding = PaddingValues(horizontal = 8.dp)
private val SmallestLabel = 14.sp

/** On one line, smaller where the word would not fit: translations are longer. */
@Composable
private fun ButtonLabel(label: String) {
    val style = MaterialTheme.typography.titleLarge
    val sizes = TextAutoSize.StepBased(SmallestLabel, style.fontSize)
    Text(label, style = style, maxLines = 1, softWrap = false, autoSize = sizes)
}

@Composable
internal fun PrimaryButton(label: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick, modifier.heightIn(min = TouchHeight), enabled, shape = ButtonShape, contentPadding = LabelPadding) {
        ButtonLabel(label)
    }
}

@Composable
internal fun QuietButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Button(
        onClick,
        modifier.heightIn(min = TouchHeight),
        shape = ButtonShape,
        contentPadding = LabelPadding,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) { ButtonLabel(label) }
}

@Composable
internal fun OutlineButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    OutlinedButton(
        onClick,
        modifier.heightIn(min = TouchHeight),
        shape = ButtonShape,
        contentPadding = LabelPadding,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) { ButtonLabel(label) }
}

@Composable
internal fun DeleteButton(question: String, onConfirm: () -> Unit) =
    ConfirmButton(stringResource(R.string.delete), question, onConfirm)

/** A quiet action that asks [question] before it happens. */
@Composable
internal fun ConfirmButton(label: String, question: String, onConfirm: () -> Unit, modifier: Modifier = Modifier) {
    var isAsking by rememberSaveable { mutableStateOf(false) }
    TextButton({ isAsking = true }, modifier) { Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    if (isAsking) {
        AlertDialog(
            onDismissRequest = { isAsking = false },
            title = { Text(question) },
            confirmButton = {
                TextButton({
                    isAsking = false
                    onConfirm()
                }) { Text(label, color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton({ isAsking = false }) { Text(stringResource(R.string.keep)) } },
        )
    }
}
