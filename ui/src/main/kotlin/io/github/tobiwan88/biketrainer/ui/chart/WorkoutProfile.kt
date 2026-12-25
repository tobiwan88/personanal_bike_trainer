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
import io.github.tobiwan88.biketrainer.ui.theme.TrainingZone
import kotlin.time.Duration

/** Steps as blocks: width is time, height is intensity. Ridden steps fade once [position] is known. */
@Composable
internal fun WorkoutProfile(workout: Workout, modifier: Modifier = Modifier, position: Duration? = null) {
    val markerColor = MaterialTheme.colorScheme.onBackground
    Canvas(modifier.semantics { contentDescription = workout.name }) {
        val highest = maxOf(FULL_HEIGHT_FTP_PERCENT, workout.steps.maxOf { it.target.highestPercent() })
        val gap = 1.dp.toPx()
        workout.steps.forEachIndexed { index, step ->
            val end = workout.stepEnds[index]
            val left = ((end - step.duration) / workout.duration * size.width).toFloat()
            val right = ((end / workout.duration) * size.width).toFloat()
            val (startPercent, endPercent) = step.target.percentRange()
            val block = Path().apply {
                moveTo(left + gap, size.height)
                lineTo(left + gap, size.height * (1 - startPercent / highest).toFloat())
                lineTo(maxOf(right - gap, left + gap), size.height * (1 - endPercent / highest).toFloat())
                lineTo(maxOf(right - gap, left + gap), size.height)
                close()
            }
            val isRidden = position != null && end <= position
            drawPath(block, TrainingZone.of(step.target).color, alpha = if (isRidden) RIDDEN_ALPHA else 1f)
        }
        if (position != null) {
            val x = (position / workout.duration * size.width).toFloat()
            drawLine(markerColor, Offset(x, 0f), Offset(x, size.height), 3.dp.toPx())
        }
    }
}

private fun StepTarget.percentRange(): Pair<Double, Double> = when (this) {
    StepTarget.FreeRide -> FREE_RIDE_HEIGHT_PERCENT to FREE_RIDE_HEIGHT_PERCENT
    is StepTarget.FtpPercent -> start to end
}

private fun StepTarget.highestPercent() = percentRange().let { (start, end) -> maxOf(start, end) }

private const val FULL_HEIGHT_FTP_PERCENT = 110.0
private const val FREE_RIDE_HEIGHT_PERCENT = 25.0
private const val RIDDEN_ALPHA = 0.35f
