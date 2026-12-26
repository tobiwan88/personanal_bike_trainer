package io.github.tobiwan88.velopace.ui.chart

import androidx.compose.ui.geometry.Rect
import io.github.tobiwan88.velopace.domain.Route
import io.github.tobiwan88.velopace.domain.RoutePoint
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TrackPathsTest {
    private val route = Route("east", List(11) { RoutePoint(47.0, 8.0 + it * 0.001, it * 100.0, 500.0) })
    private val projection = fitRoute(route, width = 400f, height = 200f, padding = 20f)
    private val paths = TrackPaths(route, projection, density = 2f)

    private fun x(distance: Double) = projection.offsetOf(route.pointAt(distance)).x * 2

    private fun Rect.spansFrom(from: Float, to: Float) {
        assertEquals(from, left, 0.01f)
        assertEquals(to, right, 0.01f)
    }

    @Test
    fun `the ridden part grows with the rider and ends where they are`() {
        for (distance in listOf(250.0, 260.0, 720.0)) {
            val (passed, toRider) = paths.behind(distance)

            val lastPoint = route.points[route.lastIndexUpTo(distance)].distanceMeters
            passed.getBounds().spansFrom(x(0.0), x(lastPoint))
            toRider.getBounds().spansFrom(x(lastPoint), x(distance))
        }
        paths.whole.getBounds().spansFrom(x(0.0), x(1_000.0))
    }

    @Test
    fun `a rider further back starts the ridden part anew`() {
        paths.behind(900.0)

        val (passed, _) = paths.behind(300.0)

        passed.getBounds().spansFrom(x(0.0), x(300.0))
    }
}
