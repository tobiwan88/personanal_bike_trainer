package io.github.tobiwan88.biketrainer.ui.chart

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.tobiwan88.biketrainer.domain.Route
import io.github.tobiwan88.biketrainer.ui.theme.TrainingZone
import kotlin.math.ceil

/** Height is elevation, color is steepness. The ridden part fades once [distanceMeters] is known. */
@Composable
internal fun ElevationProfile(route: Route, modifier: Modifier = Modifier, distanceMeters: Double? = null) {
    val markerColor = MaterialTheme.colorScheme.onBackground
    val background = MaterialTheme.colorScheme.background
    Canvas(modifier.semantics { contentDescription = route.name }) {
        val lowest = route.points.minOf { it.elevationMeters }
        val range = (route.points.maxOf { it.elevationMeters } - lowest).coerceAtLeast(SMALLEST_RANGE_METERS)
        val slices = ceil(size.width / SliceWidth.toPx()).toInt()
        fun topOf(elevation: Double) = size.height * (1 - VALLEY_SHARE - (1 - VALLEY_SHARE) * ((elevation - lowest) / range)).toFloat()

        repeat(slices) { slice ->
            val from = route.distanceMeters * slice / slices
            val to = route.distanceMeters * (slice + 1) / slices
            val fromElevation = route.elevationAt(from.coerceAtLeast(route.points.first().distanceMeters))
            val toElevation = route.elevationAt(to)
            val left = size.width * slice / slices
            val right = size.width * (slice + 1) / slices
            val column = Path().apply {
                moveTo(left, size.height)
                lineTo(left, topOf(fromElevation))
                lineTo(right + SEAM_OVERLAP, topOf(toElevation))
                lineTo(right + SEAM_OVERLAP, size.height)
                close()
            }
            val zone = TrainingZone.ofGradePercent((toElevation - fromElevation) / (to - from) * 100)
            val isRidden = distanceMeters != null && to <= distanceMeters
            drawPath(column, if (isRidden) lerp(background, zone.color, RIDDEN_ALPHA) else zone.color)
        }
        if (distanceMeters != null) {
            val x = (distanceMeters / route.distanceMeters * size.width).toFloat()
            drawLine(markerColor, Offset(x, 0f), Offset(x, size.height), 3.dp.toPx())
        }
    }
}

private val SliceWidth = 4.dp
private const val SEAM_OVERLAP = 0.5f
private const val VALLEY_SHARE = 0.18f
private const val SMALLEST_RANGE_METERS = 50.0
