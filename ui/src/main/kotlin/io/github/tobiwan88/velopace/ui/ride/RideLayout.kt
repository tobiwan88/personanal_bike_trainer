package io.github.tobiwan88.velopace.ui.ride

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.tobiwan88.velopace.ui.R
import io.github.tobiwan88.velopace.ui.component.DigitFigure
import io.github.tobiwan88.velopace.ui.component.Figure
import io.github.tobiwan88.velopace.ui.component.digitSizeFor

class RideArrangement(val isLandscape: Boolean, val isLowLandscape: Boolean, val lock: () -> Unit)

/**
 * From top to bottom: what to do, what the rider does, the plan, the controls.
 * In landscape the plan and the controls move into a second column.
 * Whatever [plan] offers to tap takes its `covered` modifier, which hides it while locked.
 */
@Composable
internal fun RideLayout(
    instruction: Instruction,
    mainFigure: Figure,
    figures: List<Figure>,
    plan: @Composable ColumnScope.(chart: Modifier, covered: Modifier) -> Unit,
    planWeight: Float = 1.15f,
    note: String? = null,
    pause: (() -> Unit)?,
    controls: @Composable ColumnScope.(RideArrangement) -> Unit,
) = FittingBox {
    val isLandscape = maxWidth > maxHeight
    val isLargeScreen = maxWidth >= LARGE_SCREEN_WIDTH && maxHeight >= LARGE_SCREEN_HEIGHT
    val isCompactLandscape = isLandscape && !isLargeScreen
    val largestBandDigits = when {
        isLandscape && isLargeScreen -> 96.dp
        isLandscape -> 64.dp
        isLargeScreen -> 108.dp
        maxWidth < 400.dp -> 76.dp
        else -> 96.dp
    }
    var isLocked by rememberSaveable { mutableStateOf(false) }
    // A sweaty swipe from the edge must not leave the ride either.
    BackHandler(isLocked) {}
    val isLowLandscape = isLandscape && maxHeight < LOW_SCREEN
    // Blocking touches is not enough: accessibility services and keyboards get around it.
    val covered = if (isLocked) Modifier.clearAndSetSemantics {}.focusProperties { canFocus = false } else Modifier
    val content = Modifier
        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
        .padding(horizontal = if (isLargeScreen) 28.dp else 20.dp, vertical = if (isCompactLandscape) 8.dp else 16.dp)

    val values: @Composable ColumnScope.() -> Unit = {
        LiveFigure(mainFigure, Modifier.weight(1.9f).fillMaxWidth())
        Row(Modifier.weight(1.1f), Arrangement.spacedBy(20.dp)) {
            figures.forEach { LiveFigure(it, Modifier.weight(1f).fillMaxHeight(), figures.digits()) }
        }
    }
    val planArea: @Composable (Modifier) -> Unit = { modifier ->
        Box(modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxSize(), Arrangement.spacedBy(8.dp)) { plan(Modifier.weight(1f).fillMaxWidth(), covered) }
            if (isLocked) Box(Modifier.matchParentSize().blockTouches())
        }
    }
    val controlArea: @Composable () -> Unit = {
        // Room for both hold buttons, also where the controls are a single row.
        Box(if (isLocked && pause != null) Modifier.heightIn(min = LockCoverHeight) else Modifier) {
            Column(covered, Arrangement.spacedBy(if (isCompactLandscape) 8.dp else 12.dp)) {
                note?.let { TrainerNote(it) }
                controls(RideArrangement(isLandscape, isLowLandscape) { isLocked = true })
            }
            if (isLocked) LockCover(Modifier.matchParentSize(), pause) { isLocked = false }
        }
    }

    Column {
        InstructionBand(instruction, largestBandDigits, if (isCompactLandscape) 8.dp else 14.dp)
        if (isLandscape) {
            val columnGap = if (isLargeScreen) 32.dp else 28.dp
            val rowGap = if (isLargeScreen) 12.dp else 8.dp
            Row(content.weight(1f), Arrangement.spacedBy(columnGap)) {
                Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(rowGap), content = values)
                Column(Modifier.weight(1.15f).fillMaxHeight(), Arrangement.spacedBy(rowGap)) {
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

/**
 * The ride screen does not scroll and its text is large to begin with, so the system's font size
 * counts only as far as the numbers and controls still fit.
 */
@Composable
private fun FittingBox(content: @Composable BoxWithConstraintsScope.() -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val density = LocalDensity.current
    // Upright, everything is stacked, so larger text runs out of height sooner.
    val medium = if (maxWidth > maxHeight) LOW_SCREEN else SHORT_SCREEN
    val largest = when {
        maxHeight >= TALL_SCREEN -> 1.5f
        maxHeight >= medium -> 1.3f
        else -> 1f
    }
    val used = if (density.fontScale > largest) Density(density.density, largest) else density
    CompositionLocalProvider(LocalDensity provides used) { content() }
}

private val LARGE_SCREEN_WIDTH = 600.dp
private val LARGE_SCREEN_HEIGHT = 550.dp
private val TALL_SCREEN = 800.dp
private val SHORT_SCREEN = 700.dp
private val LOW_SCREEN = 400.dp

@Composable
private fun TrainerNote(text: String) =
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)

/** Reserves room for [digits] so that the size stays the same while the value changes. */
@Composable
private fun LiveFigure(figure: Figure, modifier: Modifier, digits: Int = LIVE_DIGITS) {
    BoxWithConstraints(modifier, Alignment.CenterStart) {
        DigitFigure(figure, digitSizeFor(maxOf(digits, figure.value.length), maxWidth, maxHeight))
    }
}

private fun List<Figure>.digits() = maxOf(LIVE_DIGITS, maxOf { it.value.length })

private const val LIVE_DIGITS = 3

/** The line above the chart: what comes next, then how much is left, on its own line where both do not fit. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlanLine(text: String, remaining: String) = FlowRow(
    Modifier.fillMaxWidth(),
    Arrangement.SpaceBetween,
) {
    // Two lines, for a long route name of the rider's own.
    Text(text, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge)
    Text(remaining, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleLarge)
}
