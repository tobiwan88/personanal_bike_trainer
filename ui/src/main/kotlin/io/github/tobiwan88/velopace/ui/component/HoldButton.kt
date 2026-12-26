package io.github.tobiwan88.velopace.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Acts only after being held, by finger or by Enter, for steps that cannot be undone mid-effort.
 * Accessibility services act with their click, which is deliberate enough there.
 */
@Composable
internal fun HoldButton(
    modifier: Modifier = Modifier,
    onHeld: () -> Unit,
    isLight: Boolean = false,
    onHoldChange: (Boolean) -> Unit = {},
    content: @Composable () -> Unit,
) {
    val currentOnHeld by rememberUpdatedState(onHeld)
    val currentOnHoldChange by rememberUpdatedState(onHoldChange)
    val haptics by rememberUpdatedState(LocalHapticFeedback.current)
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    val fill = colors.outline
    var holding by remember { mutableStateOf<Job?>(null) }
    var isFocused by remember { mutableStateOf(false) }
    fun press() {
        currentOnHoldChange(true)
        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
        holding = scope.launch(RealTime) {
            progress.animateTo(1f, tween(HOLD_MILLIS, easing = LinearEasing))
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            currentOnHeld()
            progress.snapTo(0f)
        }
    }
    fun release() {
        holding?.cancel() ?: return
        holding = null
        scope.launch { progress.snapTo(0f) }
        currentOnHoldChange(false)
    }
    Box(
        modifier
            .heightIn(min = TouchHeight)
            .clip(ButtonShape)
            .background(if (isLight) colors.primary else colors.background)
            .drawBehind { drawRect(fill, size = Size(size.width * progress.value, size.height)) }
            .border(if (isFocused) FocusStroke else ControlStroke, if (isLight != isFocused) colors.primary else colors.outline, ButtonShape)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                onClick {
                    currentOnHeld()
                    true
                }
            }
            .onFocusChanged {
                isFocused = it.isFocused
                if (!it.isFocused) release()
            }
            .onKeyEvent {
                if (it.key !in ConfirmKeys) return@onKeyEvent false
                // A held key repeats its press.
                if (it.type == KeyEventType.KeyUp) {
                    release()
                } else if (holding == null) {
                    press()
                }
                true
            }
            .focusable()
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown()
                    press()
                    try {
                        waitForUpOrCancellation()
                    } finally {
                        release()
                    }
                }
            }
            .padding(4.dp),
        Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides if (isLight) colors.onPrimary else colors.onSurface, content)
    }
}

/** With animations switched off, the hold would otherwise end at once and act like a tap. */
private object RealTime : MotionDurationScale {
    override val scaleFactor = 1f
}

private const val HOLD_MILLIS = 1000
private val FocusStroke = ControlStroke * 2
private val ConfirmKeys = setOf(Key.Enter, Key.NumPadEnter, Key.DirectionCenter)
