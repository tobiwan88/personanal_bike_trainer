package io.github.tobiwan88.biketrainer.ui.ride

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.tobiwan88.biketrainer.domain.RideClock
import io.github.tobiwan88.biketrainer.ui.R
import io.github.tobiwan88.biketrainer.ui.component.DigitFigure
import io.github.tobiwan88.biketrainer.ui.component.Figure
import io.github.tobiwan88.biketrainer.ui.component.OutlineButton
import io.github.tobiwan88.biketrainer.ui.component.PrimaryButton
import io.github.tobiwan88.biketrainer.ui.component.QuietButton
import io.github.tobiwan88.biketrainer.ui.component.digitSizeFor
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay

/** From top to bottom: what to do, what the rider does, the plan, the controls. */
@Composable
internal fun RideLayout(
    instruction: Instruction,
    mainFigure: Figure,
    figures: List<Figure>,
    plan: @Composable ColumnScope.(chart: Modifier) -> Unit,
    controls: @Composable ColumnScope.() -> Unit,
) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val isLandscape = maxWidth > maxHeight
    val largestBandDigits = when {
        isLandscape -> 68.dp
        maxWidth < 400.dp -> 76.dp
        else -> 96.dp
    }
    val content = Modifier
        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
        .padding(horizontal = 20.dp, vertical = 16.dp)
    Column {
        InstructionBand(instruction, largestBandDigits)
        if (isLandscape) {
            Row(content.weight(1f), Arrangement.spacedBy(28.dp)) {
                LiveFigure(mainFigure, Modifier.weight(1.1f).fillMaxHeight())
                Column(Modifier.weight(0.5f).fillMaxHeight(), Arrangement.spacedBy(8.dp)) {
                    figures.forEach { LiveFigure(it, Modifier.weight(1f).fillMaxWidth(), figures.digits()) }
                }
                Column(Modifier.weight(1.2f).fillMaxHeight(), Arrangement.spacedBy(10.dp)) {
                    plan(Modifier.weight(1f).fillMaxWidth())
                    controls()
                }
            }
        } else {
            Column(content.weight(1f), Arrangement.spacedBy(12.dp)) {
                LiveFigure(mainFigure, Modifier.weight(1.9f).fillMaxWidth())
                Row(Modifier.weight(1.1f), Arrangement.spacedBy(20.dp)) {
                    figures.forEach { LiveFigure(it, Modifier.weight(1f).fillMaxHeight(), figures.digits()) }
                }
                plan(Modifier.weight(0.9f).fillMaxWidth())
                controls()
            }
        }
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
) = ControlRow {
    QuietButton(lessLabel, Modifier.weight(1f)) { adjust(-1) }
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.headlineSmall)
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
    QuietButton(moreLabel, Modifier.weight(1f)) { adjust(1) }
}

@Composable
internal fun HaltedControls(clock: RideClock, actions: RideActions) {
    var isArmed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(DOUBLE_TAP_GUARD)
        isArmed = true
    }
    ControlRow {
        if (clock.isPaused) {
            PrimaryButton(stringResource(R.string.resume), Modifier.weight(PRIMARY_WEIGHT)) { if (isArmed) actions.resume() }
        } else {
            QuietButton(stringResource(R.string.pause), Modifier.weight(PRIMARY_WEIGHT), actions.pause)
        }
        OutlineButton(stringResource(R.string.end_ride), Modifier.weight(1f)) { if (isArmed) actions.end() }
    }
}

/** Shares of the control row, so that Pause and Resume stay in the same place. */
internal const val PRIMARY_WEIGHT = 1.6f

/** A wet double tap on Pause must not also hit what replaces it. */
private val DOUBLE_TAP_GUARD = 500.milliseconds
