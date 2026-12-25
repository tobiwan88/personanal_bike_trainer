package io.github.tobiwan88.biketrainer.ui.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.tobiwan88.biketrainer.domain.Route
import io.github.tobiwan88.biketrainer.ui.R
import io.github.tobiwan88.biketrainer.ui.component.MapSources
import io.github.tobiwan88.biketrainer.ui.component.linked

/** Draws the map behind a route. Without one the route stands alone and nothing is loaded. */
typealias MapBackdrop = @Composable (MapCamera, Modifier) -> Unit

/** The track seen from above, north up. The part up to [distanceMeters] fades behind the rider's position. */
@Composable
internal fun RouteMap(route: Route, backdrop: MapBackdrop?, distanceMeters: Double, modifier: Modifier = Modifier) {
    val line = MaterialTheme.colorScheme.onBackground
    val ridden = MaterialTheme.colorScheme.outline
    val casing = MaterialTheme.colorScheme.background
    val description = stringResource(R.string.route_map, route.name)
    BoxWithConstraints(modifier.clipToBounds()) {
        val fit = remember(route, maxWidth, maxHeight) { RouteFit(route, maxWidth.value, maxHeight.value, MAP_PADDING_DP) }
        backdrop?.invoke(fit.camera, Modifier.matchParentSize())
        val track = remember(fit) { route.points.map(fit::offsetOf) }
        // The empty pointer input keeps touches from the map below, so that pages still scroll.
        Canvas(Modifier.matchParentSize().semantics { contentDescription = description }.pointerInput(Unit) {}) {
            fun path(offsets: List<Offset>) = Path().apply {
                offsets.forEachIndexed { index, offset ->
                    val pixel = offset * density
                    if (index == 0) moveTo(pixel.x, pixel.y) else lineTo(pixel.x, pixel.y)
                }
            }

            fun stroke(path: Path, color: Color, width: Float) =
                drawPath(path, color, style = Stroke(width.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))

            val distance = distanceMeters.coerceIn(route.points.first().distanceMeters, route.distanceMeters)
            val position = fit.offsetOf(route.pointAt(distance))
            val whole = path(track)
            stroke(whole, casing, 7f)
            stroke(whole, line, 3f)
            val behind = route.points.indexOfLast { it.distanceMeters <= distance }
            stroke(path(track.take(behind + 1) + position), ridden, 3f)
            drawCircle(casing, 9.dp.toPx(), position * density)
            drawCircle(line, 6.dp.toPx(), position * density)
        }
    }
}

/** The licences of the map data require it wherever the map is shown. */
@Composable
internal fun MapAttribution() = Text(
    linked(stringResource(R.string.map_attribution), *MapSources),
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    style = MaterialTheme.typography.labelSmall,
)

private const val MAP_PADDING_DP = 12f
