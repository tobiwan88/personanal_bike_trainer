package io.github.tobiwan88.biketrainer.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.tobiwan88.biketrainer.domain.Route
import io.github.tobiwan88.biketrainer.domain.Workout
import io.github.tobiwan88.biketrainer.domain.WorkoutStep
import io.github.tobiwan88.biketrainer.ui.R
import io.github.tobiwan88.biketrainer.ui.chart.ElevationProfile
import io.github.tobiwan88.biketrainer.ui.chart.LabelledChart
import io.github.tobiwan88.biketrainer.ui.chart.MapAttribution
import io.github.tobiwan88.biketrainer.ui.chart.MapBackdrop
import io.github.tobiwan88.biketrainer.ui.chart.RouteMap
import io.github.tobiwan88.biketrainer.ui.chart.WorkoutProfile
import io.github.tobiwan88.biketrainer.ui.component.ChooseFolderDialog
import io.github.tobiwan88.biketrainer.ui.component.DeleteButton
import io.github.tobiwan88.biketrainer.ui.component.Figure
import io.github.tobiwan88.biketrainer.ui.component.FigureGrid
import io.github.tobiwan88.biketrainer.ui.component.OutlineButton
import io.github.tobiwan88.biketrainer.ui.component.Page
import io.github.tobiwan88.biketrainer.ui.component.PrimaryButton
import io.github.tobiwan88.biketrainer.ui.component.describe
import io.github.tobiwan88.biketrainer.ui.component.toClock
import io.github.tobiwan88.biketrainer.ui.component.toDecimals
import io.github.tobiwan88.biketrainer.ui.component.workoutTitle
import io.github.tobiwan88.biketrainer.ui.home.Quiet
import io.github.tobiwan88.biketrainer.ui.home.ValueRow
import io.github.tobiwan88.biketrainer.ui.theme.NumberStyle
import io.github.tobiwan88.biketrainer.ui.theme.TrainingZone
import kotlin.math.roundToInt

/** [delete] is null for built-in workouts, [edit] where there is nothing to edit. */
class PlanActions(
    val start: () -> Unit,
    val delete: (() -> Unit)?,
    val back: () -> Unit,
    val edit: (() -> Unit)? = null,
)

/** Where one of the rider's own workouts is filed. */
class FolderChoice(val current: String?, val folders: List<String>, val move: (String?) -> Unit)

@Composable
fun WorkoutPlanScreen(
    workout: Workout,
    ftpWatts: Int,
    trainerName: String?,
    actions: PlanActions,
    intensityPercent: Int = 100,
    folder: FolderChoice? = null,
) =
    PlanPage(workoutTitle(workout.name), trainerName, actions) {
        Quiet(stringResource(R.string.plan_summary, workout.duration.inWholeMinutes, ftpWatts))
        if (intensityPercent != 100) Quiet(stringResource(R.string.targets_at, intensityPercent))
        folder?.let { FolderRow(it) }
        WorkoutProfile(workout, Modifier.fillMaxWidth().height(140.dp))
        val targetFtpWatts = (ftpWatts * intensityPercent / 100.0).roundToInt()
        Column { workout.repeatedBlocks().forEach { BlockRow(it, targetFtpWatts) } }
    }

@Composable
private fun FolderRow(choice: FolderChoice) {
    var isChoosing by rememberSaveable { mutableStateOf(false) }
    ValueRow(stringResource(R.string.folder), choice.current ?: stringResource(R.string.no_folder)) { isChoosing = true }
    if (isChoosing) {
        ChooseFolderDialog(
            choice.current,
            choice.folders,
            move = {
                isChoosing = false
                choice.move(it)
            },
            dismiss = { isChoosing = false },
        )
    }
}

@Composable
fun RoutePlanScreen(
    route: Route,
    trainerDifficultyPercent: Int,
    trainerName: String?,
    actions: PlanActions,
    map: MapBackdrop? = null,
) =
    PlanPage(route.name, trainerName, actions) {
        val distance = (route.distanceMeters / 1000).toDecimals(1)
        FigureGrid(
            listOf(
                Figure(distance, stringResource(R.string.distance_km)),
                Figure(route.ascentMeters.toDecimals(0), stringResource(R.string.ascent_m)),
                Figure(stringResource(R.string.percent, trainerDifficultyPercent), stringResource(R.string.difficulty)),
            ),
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            RouteMap(route, map, distanceMeters = 0.0, Modifier.fillMaxWidth().height(240.dp))
            if (map != null) MapAttribution(map.isTopo)
        }
        LabelledChart(
            title = stringResource(R.string.elevation),
            scale = stringResource(R.string.highest_m, route.points.maxOf { it.elevationMeters }.toDecimals(0)),
            end = stringResource(R.string.kilometers, distance),
            height = 160.dp,
        ) { ElevationProfile(route, it) }
    }

@Composable
private fun PlanPage(title: String, trainerName: String?, actions: PlanActions, content: @Composable () -> Unit) = Page(
    title,
    actions.back,
    topAction = { actions.delete?.let { DeleteButton(stringResource(R.string.delete_question, title), it) } },
    bottomAction = {
        actions.edit?.let {
            val label = stringResource(if (actions.delete == null) R.string.copy_and_edit else R.string.edit)
            OutlineButton(label, Modifier.fillMaxWidth(), it)
        }
        Quiet(stringResource(R.string.rides_on, trainerName ?: stringResource(R.string.simulated_trainer)))
        PrimaryButton(stringResource(R.string.start), Modifier.fillMaxWidth(), onClick = actions.start)
    },
) { content() }

internal data class RepeatedBlock(val steps: List<WorkoutStep>, val repetitions: Int)

/** Folds direct repetitions of one or two steps, such as intervals, into a single block. */
internal fun Workout.repeatedBlocks(): List<RepeatedBlock> {
    val blocks = mutableListOf<RepeatedBlock>()
    var rest = steps
    while (rest.isNotEmpty()) {
        val block = listOf(2, 1)
            .map { size -> RepeatedBlock(rest.take(size), rest.chunked(size).takeWhile { it == rest.take(size) }.size) }
            .firstOrNull { it.repetitions > 1 }
            ?: RepeatedBlock(rest.take(1), 1)
        blocks += block
        rest = rest.drop(block.steps.size * block.repetitions)
    }
    return blocks
}

@Composable
private fun BlockRow(block: RepeatedBlock, ftpWatts: Int) {
    Column {
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) { block.steps.forEach { StepLine(it, ftpWatts) } }
            val repetitions = if (block.repetitions > 1) stringResource(R.string.times, block.repetitions) else ""
            Text(repetitions, Modifier.width(48.dp), style = NumberStyle, fontSize = 28.sp, textAlign = TextAlign.End)
        }
        HorizontalDivider()
    }
}

@Composable
private fun StepLine(step: WorkoutStep, ftpWatts: Int) {
    val zone = TrainingZone.of(step.target)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.size(width = 6.dp, height = 28.dp).background(zone.color)) {}
        Text(step.duration.toClock(), Modifier.weight(0.8f), style = NumberStyle, fontSize = 22.sp)
        Text(step.target.describe(ftpWatts), Modifier.weight(1.4f), style = NumberStyle, fontSize = 22.sp)
        Row(Modifier.weight(1.2f)) { Quiet(stringResource(zone.label)) }
    }
}
