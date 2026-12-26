package io.github.tobiwan88.biketrainer.ui.chart

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.tobiwan88.biketrainer.domain.StepTarget
import io.github.tobiwan88.biketrainer.domain.Workout
import io.github.tobiwan88.biketrainer.ui.component.workoutTitle
import io.github.tobiwan88.biketrainer.ui.theme.TrainingZone
import kotlin.time.Duration

/** Steps as blocks: width is time, height is intensity. Ridden steps fade once [position] is known. */
@Composable
internal fun WorkoutProfile(workout: Workout, modifier: Modifier = Modifier, position: Duration? = null) {
    val markerColor = MaterialTheme.colorScheme.onBackground
    val description = workoutTitle(workout.name)
    Canvas(modifier.semantics { contentDescription = description }) {
        val highest = maxOf(FULL_HEIGHT_FTP_PERCENT, workout.steps.maxOf { it.target.highestPercent() })
        workout.steps.forEachIndexed { index, step ->
            val end = workout.stepEnds[index]
            val left = ((end - step.duration) / workout.duration * size.width).toFloat()
            val right = ((end / workout.duration) * size.width).toFloat()
            val (startPercent, endPercent) = step.target.percentRange()
            val isRidden = position != null && end <= position
            // Short steps would disappear behind a full gap.
            val gap = minOf(1.dp.toPx(), (right - left) * 0.1f)
            val blockLeft = left + gap
            val blockWidth = maxOf(right - left - 2 * gap, 1f)
            splitAtZones(startPercent, endPercent).zipWithNext { from, to ->
                val fromX = blockLeft + blockWidth * from.fraction
                val toX = blockLeft + blockWidth * to.fraction
                val block = Path().apply {
                    moveTo(fromX, size.height)
                    lineTo(fromX, size.height * (1 - from.percent / highest).toFloat())
                    lineTo(toX, size.height * (1 - to.percent / highest).toFloat())
                    lineTo(toX, size.height)
                    close()
                }
                val zone = if (step.target == StepTarget.FreeRide) {
                    TrainingZone.RECOVERY
                } else {
                    TrainingZone.ofFtpPercent((from.percent + to.percent) / 2)
                }
                drawPath(block, zone.color, alpha = if (isRidden) RIDDEN_ALPHA else 1f)
            }
        }
        if (position != null) {
            val x = (position / workout.duration * size.width).toFloat()
            drawLine(markerColor, Offset(x, 0f), Offset(x, size.height), 3.dp.toPx())
        }
    }
}

private class RampPoint(val fraction: Float, val percent: Double)

private fun splitAtZones(startPercent: Double, endPercent: Double): List<RampPoint> {
    val crossings = TrainingZone.boundaries
        .filter { it > minOf(startPercent, endPercent) && it < maxOf(startPercent, endPercent) }
        .map { RampPoint(((it - startPercent) / (endPercent - startPercent)).toFloat(), it) }
        .sortedBy { it.fraction }
    return listOf(RampPoint(0f, startPercent)) + crossings + RampPoint(1f, endPercent)
}

private fun StepTarget.percentRange(): Pair<Double, Double> = when (this) {
    StepTarget.FreeRide -> FREE_RIDE_HEIGHT_PERCENT to FREE_RIDE_HEIGHT_PERCENT
    is StepTarget.FtpPercent -> start to end
}

private fun StepTarget.highestPercent() = percentRange().let { (start, end) -> maxOf(start, end) }

private const val FULL_HEIGHT_FTP_PERCENT = 110.0
private const val FREE_RIDE_HEIGHT_PERCENT = 25.0
internal const val RIDDEN_ALPHA = 0.35f
