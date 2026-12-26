package io.github.tobiwan88.velopace.ui.ride

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.tobiwan88.velopace.domain.RideClock
import io.github.tobiwan88.velopace.ui.R
import io.github.tobiwan88.velopace.ui.component.DigitFigure
import io.github.tobiwan88.velopace.ui.component.Figure
import io.github.tobiwan88.velopace.ui.component.HoldButton
import io.github.tobiwan88.velopace.ui.component.OutlineButton
import io.github.tobiwan88.velopace.ui.component.PrimaryButton
import io.github.tobiwan88.velopace.ui.component.QuietButton
import io.github.tobiwan88.velopace.ui.component.digitSizeFor
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay

class RideArrangement(val isLandscape: Boolean, val lock: () -> Unit)

/**
 * From top to bottom: what to do, what the rider does, the plan, the controls.
 * In landscape the plan and the controls move into a second column.
 */
@Composable
internal fun RideLayout(
    instruction: Instruction,
    mainFigure: Figure,
    figures: List<Figure>,
    plan: @Composable ColumnScope.(chart: Modifier) -> Unit,
    planWeight: Float = 1.15f,
    note: String? = null,
    controls: @Composable ColumnScope.(RideArrangement) -> Unit,
) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val isLandscape = maxWidth > maxHeight
    val largestBandDigits = when {
        isLandscape -> 64.dp
        maxWidth < 400.dp -> 76.dp
        else -> 96.dp
    }
    var isLocked by rememberSaveable { mutableStateOf(false) }
    // A sweaty swipe from the edge must not leave the ride either.
    BackHandler(isLocked) {}
    val content = Modifier
        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
        .padding(horizontal = 20.dp, vertical = if (isLandscape) 8.dp else 16.dp)

    val values: @Composable ColumnScope.() -> Unit = {
        LiveFigure(mainFigure, Modifier.weight(1.9f).fillMaxWidth())
        Row(Modifier.weight(1.1f), Arrangement.spacedBy(20.dp)) {
            figures.forEach { LiveFigure(it, Modifier.weight(1f).fillMaxHeight(), figures.digits()) }
        }
    }
    val planArea: @Composable (Modifier) -> Unit = { modifier ->
        Box(modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxSize(), Arrangement.spacedBy(8.dp)) { plan(Modifier.weight(1f).fillMaxWidth()) }
            if (isLocked) Box(Modifier.matchParentSize().blockTouches())
        }
    }
    val controlArea: @Composable () -> Unit = {
        Box {
            Column(verticalArrangement = Arrangement.spacedBy(if (isLandscape) 8.dp else 12.dp)) {
                note?.let { TrainerNote(it) }
                controls(RideArrangement(isLandscape) { isLocked = true })
            }
            if (isLocked) LockCover(Modifier.matchParentSize()) { isLocked = false }
        }
    }

    Column {
        InstructionBand(instruction, largestBandDigits, if (isLandscape) 8.dp else 14.dp)
        if (isLandscape) {
            Row(content.weight(1f), Arrangement.spacedBy(28.dp)) {
                Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(8.dp), content = values)
                Column(Modifier.weight(1.15f).fillMaxHeight(), Arrangement.spacedBy(8.dp)) {
                    planArea(Modifier.weight(1f))
                    controlArea()
                }
            }
        } else {
            Column(content.weight(1f), Arrangement.spacedBy(12.dp)) {
                values()
                planArea(Modifier.weight(planWeight))
                controlArea()
            }
        }
    }
}

@Composable
private fun TrainerNote(text: String) =
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)

/** Hides the controls behind the one that has to be held to get them back. */
@Composable
private fun LockCover(modifier: Modifier, unlock: () -> Unit) = Box(modifier, Alignment.BottomCenter) {
    // A sibling, not the parent: consuming the button's moves would cancel the hold.
    Box(Modifier.matchParentSize().background(MaterialTheme.colorScheme.background).blockTouches())
    HoldButton(stringResource(R.string.hold_to_unlock), Modifier.fillMaxWidth(), unlock)
}

private fun Modifier.blockTouches() = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) awaitPointerEvent().changes.forEach { it.consume() }
    }
}

/** Reserves room for [digits] so that the size stays the same while the value changes. */
@Composable
private fun LiveFigure(figure: Figure, modifier: Modifier, digits: Int = LIVE_DIGITS) {
    BoxWithConstraints(modifier, Alignment.CenterStart) {
        DigitFigure(figure, digitSizeFor(maxOf(digits, figure.value.length), maxWidth, maxHeight))
    }
}

private fun List<Figure>.digits() = maxOf(LIVE_DIGITS, maxOf { it.value.length })

private const val LIVE_DIGITS = 3

/** The line above the chart: what comes next and how much is left. */
@Composable
internal fun PlanLine(text: String, remaining: String) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
    Text(text, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge)
    Text(remaining, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleLarge)
}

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
    QuietButton(lessLabel, Modifier.weight(1f)) { adjust(-1) }
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.headlineSmall)
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
    QuietButton(moreLabel, Modifier.weight(1f)) { adjust(1) }
    extra()
}

@Composable
internal fun HaltedControls(clock: RideClock, actions: RideActions, extra: @Composable RowScope.() -> Unit = {}) {
    val isArmed = isPastDoubleTap()
    ControlRow {
        if (clock.isPaused) {
            PrimaryButton(stringResource(R.string.resume), Modifier.weight(PRIMARY_WEIGHT)) { if (isArmed) actions.resume() }
        } else {
            QuietButton(stringResource(R.string.pause), Modifier.weight(PRIMARY_WEIGHT), actions.pause)
        }
        extra()
        OutlineButton(stringResource(R.string.end_ride), Modifier.weight(1f)) { if (isArmed) actions.end() }
    }
}

/** For the controls of a ride without a plan. */
@Composable
internal fun PauseAndLock(pause: () -> Unit, lock: () -> Unit) = ControlRow {
    QuietButton(stringResource(R.string.pause), Modifier.weight(PRIMARY_WEIGHT), pause)
    QuietButton(stringResource(R.string.lock), Modifier.weight(1f), lock)
}

/** False at first: a wet double tap must not also hit the button that replaces the tapped one. */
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
