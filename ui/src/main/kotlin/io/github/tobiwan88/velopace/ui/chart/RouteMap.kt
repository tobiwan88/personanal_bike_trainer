package io.github.tobiwan88.velopace.ui.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.tobiwan88.velopace.domain.Route
import io.github.tobiwan88.velopace.ui.R
import io.github.tobiwan88.velopace.ui.component.MapSources
import io.github.tobiwan88.velopace.ui.component.linked

/**
 * The map behind a route. Without one the route stands alone and nothing is loaded.
 * [isTopo] means that it shades hills, which needs its own attribution and allows the tilted view.
 */
class MapBackdrop(val isTopo: Boolean = false, val content: @Composable (MapCamera, Modifier) -> Unit)

/**
 * The track seen from above, north up, or tilted and following the rider if [isTilted].
 * With [toggleTilt] a button on the map changes between the two. The part up to [distanceMeters] fades behind the rider's position.
 */
@Composable
internal fun RouteMap(
    route: Route,
    backdrop: MapBackdrop?,
    distanceMeters: Double,
    modifier: Modifier = Modifier,
    isTilted: Boolean = false,
    toggleTilt: (() -> Unit)? = null,
    viewSwitch: Modifier = Modifier,
) {
    val line = MaterialTheme.colorScheme.onBackground
    val ridden = MaterialTheme.colorScheme.outline
    val casing = MaterialTheme.colorScheme.background
    val description = stringResource(R.string.route_map, route.name)
    BoxWithConstraints(modifier.clipToBounds()) {
        val distance = distanceMeters.coerceIn(route.points.first().distanceMeters, route.distanceMeters)
        val overview = remember(route, maxWidth, maxHeight) { fitRoute(route, maxWidth.value, maxHeight.value, MAP_PADDING_DP) }
        val projection = if (isTilted) {
            remember(route, distance, maxWidth, maxHeight) { followRider(route, distance, maxWidth.value, maxHeight.value) }
        } else {
            overview
        }
        backdrop?.content?.invoke(projection.camera, Modifier.matchParentSize())
        val density = LocalDensity.current.density
        val paths = remember(projection, density) { TrackPaths(route, projection, density) }
        // The empty pointer input keeps touches from the map below, so that pages still scroll.
        Canvas(Modifier.matchParentSize().semantics { contentDescription = description }.pointerInput(Unit) {}) {
            fun stroke(path: Path, color: Color, width: Float) =
                drawPath(path, color, style = Stroke(width.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))

            val position = projection.offsetOf(route.pointAt(distance))
            stroke(paths.whole, casing, 7f)
            stroke(paths.whole, line, 3f)
            val (passed, toRider) = paths.behind(distance)
            stroke(passed, ridden, 3f)
            stroke(toRider, ridden, 3f)
            drawCircle(casing, 9.dp.toPx(), position * density)
            drawCircle(line, 6.dp.toPx(), position * density)
        }
        if (toggleTilt != null) ViewButton(isTilted, viewSwitch.align(Alignment.TopEnd), toggleTilt)
    }
}

/** Names the view a tap changes to. */
@Composable
private fun ViewButton(isTilted: Boolean, modifier: Modifier, toggle: () -> Unit) = Box(
    modifier.clickable(role = Role.Button, onClick = toggle).defaultMinSize(64.dp, 48.dp).padding(6.dp),
    Alignment.TopEnd,
) {
    Text(
        stringResource(if (isTilted) R.string.view_flat else R.string.view_tilted),
        Modifier
            .background(MaterialTheme.colorScheme.background)
            .border(1.dp, MaterialTheme.colorScheme.outline)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        color = MaterialTheme.colorScheme.onBackground,
        style = MaterialTheme.typography.labelLarge,
    )
}

/** The licences of the map data require it wherever the map is shown. */
@Composable
internal fun MapAttribution(isTopo: Boolean, modifier: Modifier = Modifier) = Text(
    linked(
        stringResource(R.string.map_attribution) +
            if (isTopo) " · " + stringResource(R.string.map_attribution_terrain) else "",
        *MapSources,
    ),
    modifier,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    style = MaterialTheme.typography.labelSmall,
)

private const val MAP_PADDING_DP = 12f
