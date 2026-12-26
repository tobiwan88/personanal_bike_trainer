package io.github.tobiwan88.velopace.ui.ride

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.tobiwan88.velopace.domain.RideClock
import io.github.tobiwan88.velopace.ui.R
import io.github.tobiwan88.velopace.ui.component.ButtonLabel
import io.github.tobiwan88.velopace.ui.component.ControlButton
import io.github.tobiwan88.velopace.ui.component.HoldButton
import io.github.tobiwan88.velopace.ui.component.PrimaryButton
import io.github.tobiwan88.velopace.ui.component.TouchHeight
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay

@Composable
internal fun ControlRow(content: @Composable RowScope.() -> Unit) = Row(
    Modifier.fillMaxWidth(),
    Arrangement.spacedBy(12.dp),
    Alignment.CenterVertically,
    content,
)

/** Less and more around the current value. */
@Composable
internal fun AdjustRow(
    lessLabel: String,
    moreLabel: String,
    value: String,
    label: String,
    adjust: (direction: Int) -> Unit,
    extra: @Composable RowScope.() -> Unit = {},
) = ControlRow {
    ControlButton(lessLabel, Modifier.weight(1f)) { adjust(-1) }
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        OneLine(value, MaterialTheme.typography.headlineSmall)
        OneLine(label, MaterialTheme.typography.bodySmall, MaterialTheme.colorScheme.onSurfaceVariant)
    }
    ControlButton(moreLabel, Modifier.weight(1f)) { adjust(1) }
    extra()
}

/** Smaller where it would not fit: a word broken in two cannot be read at a glance. */
@Composable
private fun OneLine(text: String, style: TextStyle, color: Color = Color.Unspecified) {
    val sizes = TextAutoSize.StepBased(SmallestText, style.fontSize)
    Text(text, color = color, style = style, maxLines = 1, softWrap = false, autoSize = sizes)
}

/** The [riding] controls, or Resume or Pause and finishing while the ride stands. */
@Composable
internal fun HaltableControls(
    clock: RideClock,
    actions: RideActions,
    extra: @Composable RowScope.() -> Unit = {},
    saysSaved: Boolean = true,
    riding: @Composable () -> Unit,
) {
    // A turn of the crank must not take Finish away from under the finger.
    var isFinishHeld by remember { mutableStateOf(false) }
    if (clock.isHalted || isFinishHeld) {
        HaltedControls(clock, actions, extra, saysSaved) { isFinishHeld = it }
    } else {
        riding()
    }
}

@Composable
private fun HaltedControls(
    clock: RideClock,
    actions: RideActions,
    extra: @Composable RowScope.() -> Unit,
    saysSaved: Boolean,
    onFinishHold: (Boolean) -> Unit,
) {
    // Armed anew when Resume takes the place of Pause.
    val isArmed = key(clock.isPaused) { isPastDoubleTap() }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // A ride nobody has pedalled is not kept, so only a ridden one is said to be saved.
        if (saysSaved && clock.ridden > Duration.ZERO) {
            Text(
                stringResource(R.string.finish_saves),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
            )
        }
        ControlRow {
            if (clock.isPaused) {
                PrimaryButton(stringResource(R.string.resume), Modifier.weight(PRIMARY_WEIGHT)) { if (isArmed) actions.resume() }
            } else {
                PauseButton(actions.pause)
            }
            extra()
            FinishButton(actions.end, onFinishHold)
        }
    }
}

/** For the controls of a ride without a plan. */
@Composable
internal fun PauseAndLock(pause: () -> Unit, lock: () -> Unit) = ControlRow {
    PauseButton(pause)
    LockButton(lock)
}

@Composable
internal fun RowScope.PauseButton(pause: () -> Unit) =
    PrimaryButton(stringResource(R.string.pause), Modifier.weight(PRIMARY_WEIGHT), onClick = pause)

@Composable
internal fun RowScope.LockButton(lock: () -> Unit) =
    ControlButton(stringResource(R.string.lock), Modifier.weight(1f), lock)

@Composable
private fun RowScope.FinishButton(finish: () -> Unit, onHoldChange: (Boolean) -> Unit) =
    HoldButton(Modifier.weight(1f), finish, onHoldChange = onHoldChange) {
        Text(stringResource(R.string.hold_to_finish), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    }

/**
 * Hides the controls behind the ones that have to be held: to get them back, or to [pause] at once,
 * which unlocks too so that Resume is within reach. [pause] is null where the ride is paused already.
 */
@Composable
internal fun LockCover(modifier: Modifier, pause: (() -> Unit)?, unlock: () -> Unit) = Box(modifier) {
    // A sibling, not the parent: consuming the button's moves would cancel the hold.
    Box(Modifier.matchParentSize().background(MaterialTheme.colorScheme.background).blockTouches())
    Column(Modifier.matchParentSize(), Arrangement.spacedBy(LockGap, Alignment.Bottom)) {
        if (pause != null) {
            val onHeld = {
                pause()
                unlock()
            }
            HoldButton(Modifier.fillMaxWidth().weight(1f), onHeld, isLight = true) {
                Text(
                    stringResource(R.string.hold_to_pause),
                    style = MaterialTheme.typography.headlineMedium,
                    textAlign = TextAlign.Center,
                )
            }
        }
        HoldButton(Modifier.fillMaxWidth(), unlock) { ButtonLabel(stringResource(R.string.hold_to_unlock)) }
    }
}

private val SmallestText = 10.sp
private val LockGap = 8.dp
internal val LockCoverHeight = TouchHeight * 2 + LockGap

internal fun Modifier.blockTouches() = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) awaitPointerEvent().changes.forEach { it.consume() }
    }
}

/** False at first: a wet double tap must not also hit what has just replaced the tapped button. */
@Composable
internal fun isPastDoubleTap(): Boolean {
    var isPast by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(DOUBLE_TAP_GUARD)
        isPast = true
    }
    return isPast
}

/** Shares of the control row, so that Pause and Resume stay in the same place. */
internal const val PRIMARY_WEIGHT = 1.6f

private val DOUBLE_TAP_GUARD = 500.milliseconds
