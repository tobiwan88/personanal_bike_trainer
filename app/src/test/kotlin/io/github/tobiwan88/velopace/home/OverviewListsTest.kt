package io.github.tobiwan88.velopace.home

import io.github.tobiwan88.velopace.VeloPaceApplication
import io.github.tobiwan88.velopace.domain.Route
import io.github.tobiwan88.velopace.domain.RoutePoint
import io.github.tobiwan88.velopace.storage.route.add
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OverviewListsTest {
    private val database = (RuntimeEnvironment.getApplication() as VeloPaceApplication).database
    private val lists = OverviewLists(database)

    @AfterTest
    fun close() = database.close()

    private fun route(name: String) =
        Route(name, List(500) { RoutePoint(48.0, 11.0 + it * 0.0001, it * 10.0, 500.0 + it) })

    @Test
    fun `a route is outlined once and forgotten with its route`() = runBlocking {
        val first = database.routes().add(route("A"), importedAtMs = 0)
        val outline = lists.routes.first().single().outline
        assertEquals(route("A").points.last(), outline.points.last())

        val second = database.routes().add(route("B"), importedAtMs = 0)
        val both = lists.routes.first()
        assertSame(outline, both.first().outline)
        assertEquals(setOf(first, second), lists.outlinedRoutes)

        database.routes().delete(first)

        assertEquals(listOf(second), lists.routes.first().map { it.id })
        assertEquals(setOf(second), lists.outlinedRoutes)
    }
}
