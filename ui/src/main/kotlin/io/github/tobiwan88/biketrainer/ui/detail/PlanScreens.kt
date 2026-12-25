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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.tobiwan88.biketrainer.domain.Route
import io.github.tobiwan88.biketrainer.domain.StepTarget
import io.github.tobiwan88.biketrainer.domain.Workout
import io.github.tobiwan88.biketrainer.domain.WorkoutStep
import io.github.tobiwan88.biketrainer.ui.R
import io.github.tobiwan88.biketrainer.ui.chart.ElevationProfile
import io.github.tobiwan88.biketrainer.ui.chart.LabelledChart
import io.github.tobiwan88.biketrainer.ui.chart.WorkoutProfile
import io.github.tobiwan88.biketrainer.ui.component.DeleteButton
import io.github.tobiwan88.biketrainer.ui.component.Figure
import io.github.tobiwan88.biketrainer.ui.component.FigureGrid
import io.github.tobiwan88.biketrainer.ui.component.Page
import io.github.tobiwan88.biketrainer.ui.component.PrimaryButton
import io.github.tobiwan88.biketrainer.ui.component.toClock
import io.github.tobiwan88.biketrainer.ui.component.toDecimals
import io.github.tobiwan88.biketrainer.ui.home.Quiet
import io.github.tobiwan88.biketrainer.ui.theme.NumberStyle
import io.github.tobiwan88.biketrainer.ui.theme.TrainingZone
import kotlin.math.roundToInt

/** [delete] is null for the built-in workout. */
class PlanActions(val start: () -> Unit, val delete: (() -> Unit)?, val back: () -> Unit)

@Composable
fun WorkoutPlanScreen(workout: Workout, ftpWatts: Int, trainerName: String?, actions: PlanActions) =
    PlanPage(workout.name, trainerName, actions) {
        WorkoutProfile(workout, Modifier.fillMaxWidth().height(140.dp))
        Column { workout.repeatedBlocks().forEach { BlockRow(it, ftpWatts) } }
    }

@Composable
fun RoutePlanScreen(route: Route, trainerDifficultyPercent: Int, trainerName: String?, actions: PlanActions) =
    PlanPage(route.name, trainerName, actions) {
        val distance = (route.distanceMeters / 1000).toDecimals(1)
        FigureGrid(
            listOf(
                Figure(distance, stringResource(R.string.distance_km)),
                Figure(route.ascentMeters.toDecimals(0), stringResource(R.string.ascent_m)),
                Figure(stringResource(R.string.percent, trainerDifficultyPercent), stringResource(R.string.difficulty)),
            ),
        )
        LabelledChart(
            title = stringResource(R.string.elevation),
            highest = stringResource(R.string.highest_m, route.points.maxOf { it.elevationMeters }.toDecimals(0)),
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
        Row(Modifier.size(width = 6.dp, height = 28.dp).background(zone.color, RoundedCornerShape(3.dp))) {}
        Text(step.duration.toClock(), Modifier.weight(0.8f), style = NumberStyle, fontSize = 22.sp)
        Text(step.target.describe(ftpWatts), Modifier.weight(1.4f), style = NumberStyle, fontSize = 22.sp)
        Row(Modifier.weight(1.2f)) { Quiet(stringResource(zone.label)) }
    }
}

@Composable
private fun StepTarget.describe(ftpWatts: Int): String = when (this) {
    StepTarget.FreeRide -> stringResource(R.string.free)
    is StepTarget.FtpPercent -> {
        val from = (ftpWatts * start / 100).roundToInt()
        val to = (ftpWatts * end / 100).roundToInt()
        if (from == to) stringResource(R.string.watts, from) else stringResource(R.string.watts_range, from, to)
    }
}
