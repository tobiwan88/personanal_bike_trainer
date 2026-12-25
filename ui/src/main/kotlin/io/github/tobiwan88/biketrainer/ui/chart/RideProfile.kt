package io.github.tobiwan88.biketrainer.ui.chart

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.github.tobiwan88.biketrainer.ui.R
import io.github.tobiwan88.biketrainer.ui.theme.TrainingZone

/** A finished ride's power from start to end: [percents] of FTP, height and zone color. */
@Composable
internal fun RideProfile(percents: List<Int>, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.power)
    Canvas(modifier.semantics { contentDescription = description }) {
        val highest = maxOf(FULL_HEIGHT_PERCENT, percents.max()).toFloat()
        val width = size.width / percents.size
        percents.forEachIndexed { index, percent ->
            val height = size.height * percent / highest
            val color = TrainingZone.ofFtpPercent(percent.toDouble()).color
            drawRect(color, Offset(index * width, size.height - height), Size(width + SEAM_OVERLAP, height))
        }
    }
}

private const val FULL_HEIGHT_PERCENT = 110
private const val SEAM_OVERLAP = 0.5f
