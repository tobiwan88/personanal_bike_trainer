package io.github.tobiwan88.biketrainer.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** Acts only after being held, for steps that cannot be undone mid-effort. */
@Composable
internal fun HoldButton(label: String, modifier: Modifier = Modifier, onHeld: () -> Unit) {
    val currentOnHeld by rememberUpdatedState(onHeld)
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val fill = MaterialTheme.colorScheme.outline
    Box(
        modifier
            .heightIn(min = TouchHeight)
            .clip(ButtonShape)
            .drawBehind { drawRect(fill, size = Size(size.width * progress.value, size.height)) }
            .border(1.dp, MaterialTheme.colorScheme.outline, ButtonShape)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                onClick {
                    currentOnHeld()
                    true
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown()
                    val holding = scope.launch {
                        progress.animateTo(1f, tween(HOLD_MILLIS, easing = LinearEasing))
                        currentOnHeld()
                        progress.snapTo(0f)
                    }
                    waitForUpOrCancellation()
                    if (holding.isActive) {
                        holding.cancel()
                        scope.launch { progress.snapTo(0f) }
                    }
                }
            }
            .padding(horizontal = 8.dp),
        Alignment.Center,
    ) { Text(label, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium) }
}

private const val HOLD_MILLIS = 1000
