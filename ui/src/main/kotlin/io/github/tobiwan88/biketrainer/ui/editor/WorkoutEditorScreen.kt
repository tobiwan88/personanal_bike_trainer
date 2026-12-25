package io.github.tobiwan88.biketrainer.ui.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.tobiwan88.biketrainer.domain.StepTarget
import io.github.tobiwan88.biketrainer.domain.WorkoutStep
import io.github.tobiwan88.biketrainer.ui.R
import io.github.tobiwan88.biketrainer.ui.chart.WorkoutProfile
import io.github.tobiwan88.biketrainer.ui.component.OutlineButton
import io.github.tobiwan88.biketrainer.ui.component.Page
import io.github.tobiwan88.biketrainer.ui.component.PrimaryButton
import io.github.tobiwan88.biketrainer.ui.component.QuietButton
import io.github.tobiwan88.biketrainer.ui.component.toClock
import io.github.tobiwan88.biketrainer.ui.home.Quiet
import io.github.tobiwan88.biketrainer.workout.NewBlock
import io.github.tobiwan88.biketrainer.workout.WorkoutBlock
import io.github.tobiwan88.biketrainer.workout.toWorkout
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class EditorActions(
    val change: (name: String, blocks: List<WorkoutBlock>) -> Unit,
    val save: () -> Unit,
    val back: () -> Unit,
)

@Composable
fun WorkoutEditorScreen(name: String, blocks: List<WorkoutBlock>, isChanged: Boolean, actions: EditorActions) {
    var isAsking by rememberSaveable { mutableStateOf(false) }
    val leave = { if (isChanged) isAsking = true else actions.back() }
    BackHandler(onBack = leave)
    if (isAsking) {
        AlertDialog(
            onDismissRequest = { isAsking = false },
            title = { Text(stringResource(R.string.discard_question)) },
            confirmButton = {
                TextButton({
                    isAsking = false
                    actions.back()
                }) { Text(stringResource(R.string.discard), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton({ isAsking = false }) { Text(stringResource(R.string.keep_editing)) } },
        )
    }
    EditorPage(name, blocks, actions, leave)
}

@Composable
private fun EditorPage(name: String, blocks: List<WorkoutBlock>, actions: EditorActions, leave: () -> Unit) = Page(
    title = stringResource(R.string.edit_workout),
    onBack = leave,
    bottomAction = {
        val canSave = name.isNotBlank() && blocks.isNotEmpty()
        PrimaryButton(stringResource(R.string.save), Modifier.fillMaxWidth(), canSave, actions.save)
    },
) {
    // The field keeps its own text, so that the cursor does not wait for the round trip through the view model.
    var text by rememberSaveable { mutableStateOf(name) }
    OutlinedTextField(
        value = text,
        onValueChange = {
            text = it
            actions.change(it, blocks)
        },
        label = { Text(stringResource(R.string.workout_name)) },
        supportingText = if (text.isBlank() && blocks.isNotEmpty()) {
            { Text(stringResource(R.string.name_needed)) }
        } else {
            null
        },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    if (blocks.isNotEmpty()) {
        val workout = blocks.toWorkout(name)
        WorkoutProfile(workout, Modifier.fillMaxWidth().height(96.dp))
        Quiet(stringResource(R.string.minutes, workout.duration.inWholeMinutes))
    }
    blocks.forEachIndexed { index, block ->
        BlockCard(
            block,
            change = { changed -> actions.change(name, blocks.toMutableList().apply { set(index, changed) }) },
            moveUp = { actions.change(name, blocks.toMutableList().apply { add(index - 1, removeAt(index)) }) }
                .takeIf { index > 0 },
            copy = { actions.change(name, blocks.toMutableList().apply { add(index, block) }) },
            remove = { actions.change(name, blocks.toMutableList().apply { removeAt(index) }) },
        )
    }
    AddButtons(
        warmUp = { actions.change(name, listOf(NewBlock.ramp(8.minutes, 45.0, 70.0)) + blocks) },
        add = { actions.change(name, blocks + it) },
    )
}

@Composable
private fun AddButtons(warmUp: () -> Unit, add: (WorkoutBlock) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.add_block), style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlineButton(stringResource(R.string.add_warm_up), Modifier.weight(1f), warmUp)
            OutlineButton(stringResource(R.string.add_cool_down), Modifier.weight(1f)) {
                add(NewBlock.ramp(5.minutes, 60.0, 40.0))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlineButton(stringResource(R.string.add_steady), Modifier.weight(1f)) {
                add(NewBlock.steady(5.minutes, 65.0))
            }
            OutlineButton(stringResource(R.string.add_intervals), Modifier.weight(1f)) {
                add(NewBlock.intervals(4, 4.minutes, 105.0, 2.minutes, 50.0))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlineButton(stringResource(R.string.add_ramp), Modifier.weight(1f)) {
                add(NewBlock.ramp(8.minutes, 45.0, 70.0))
            }
            OutlineButton(stringResource(R.string.add_free), Modifier.weight(1f)) { add(NewBlock.free(5.minutes)) }
        }
    }
}

@Composable
private fun BlockCard(
    block: WorkoutBlock,
    change: (WorkoutBlock) -> Unit,
    moveUp: (() -> Unit)?,
    copy: () -> Unit,
    remove: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(12.dp),
        Arrangement.spacedBy(8.dp),
    ) {
        when (block) {
            is WorkoutBlock.Single -> StepEditor(block.step) { change(WorkoutBlock.Single(it)) }
            is WorkoutBlock.Intervals -> {
                Stepper(
                    stringResource(R.string.repeats),
                    stringResource(R.string.times, block.times),
                    // Imported workouts may lie outside the limits: a button never moves the other way.
                    less = { change(block.copy(times = (block.times - 1).coerceAtLeast(2))) },
                    more = { change(block.copy(times = (block.times + 1).coerceAtMost(maxOf(block.times, MAX_REPEATS)))) },
                )
                Quiet(stringResource(R.string.effort_part))
                StepEditor(block.work) { change(block.copy(work = it)) }
                Quiet(stringResource(R.string.rest_part))
                StepEditor(block.rest) { change(block.copy(rest = it)) }
            }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.End) {
            moveUp?.let { TextButton(it) { Text(stringResource(R.string.move_up)) } }
            TextButton(copy) { Text(stringResource(R.string.duplicate)) }
            TextButton(remove) { Text(stringResource(R.string.remove), color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun StepEditor(step: WorkoutStep, change: (WorkoutStep) -> Unit) {
    Stepper(
        stringResource(R.string.duration),
        step.duration.toClock(),
        less = { change(step.copy(duration = step.duration.stepped(-1))) },
        more = { change(step.copy(duration = step.duration.stepped(1))) },
    )
    val target = step.target as? StepTarget.FtpPercent ?: return Quiet(stringResource(R.string.ride_as_you_like))
    val isRamp = target.start != target.end
    if (isRamp) {
        PercentStepper(R.string.from_ftp, target.start, avoid = target.end) {
            change(step.copy(target = StepTarget.FtpPercent(it, target.end)))
        }
        PercentStepper(R.string.to_ftp, target.end, avoid = target.start) {
            change(step.copy(target = StepTarget.FtpPercent(target.start, it)))
        }
    } else {
        PercentStepper(R.string.of_ftp, target.start) { change(step.copy(target = StepTarget.FtpPercent(it))) }
    }
}

/** [avoid] is the other end of a ramp: meeting it would turn the ramp into a steady block for good. */
@Composable
private fun PercentStepper(label: Int, percent: Double, avoid: Double? = null, change: (Double) -> Unit) {
    fun step(direction: Int) {
        var next = percent.stepped(direction)
        if (next == avoid) next = next.stepped(direction)
        if (next != avoid) change(next)
    }
    Stepper(stringResource(label), stringResource(R.string.percent, percent.roundToInt()), { step(-1) }, { step(1) })
}

private fun Double.stepped(direction: Int): Double = (this + PERCENT_STEP * direction)
    .coerceIn(minOf(this, PERCENT_RANGE.start), maxOf(this, PERCENT_RANGE.endInclusive))

/** Finer steps for short efforts, coarser ones for long blocks. */
private fun Duration.stepped(direction: Int): Duration {
    val from = if (direction < 0) this - 1.seconds else this
    val step = when {
        from < 1.minutes -> 5.seconds
        from < 5.minutes -> 30.seconds
        else -> 1.minutes
    }
    return (this + step * direction).coerceIn(minOf(this, 5.seconds), maxOf(this, 3.hours))
}

@Composable
private fun Stepper(label: String, value: String, less: () -> Unit, more: () -> Unit) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        val lessDescription = stringResource(R.string.less_of, label)
        QuietButton("−", Modifier.width(56.dp).heightIn(max = 48.dp).semantics { contentDescription = lessDescription }, less)
        Text(value, Modifier.width(72.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge)
        val moreDescription = stringResource(R.string.more_of, label)
        QuietButton("+", Modifier.width(56.dp).heightIn(max = 48.dp).semantics { contentDescription = moreDescription }, more)
    }
}

private const val PERCENT_STEP = 5.0
private val PERCENT_RANGE = 30.0..200.0
private const val MAX_REPEATS = 40
