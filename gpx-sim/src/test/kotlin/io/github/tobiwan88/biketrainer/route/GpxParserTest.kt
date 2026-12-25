package io.github.tobiwan88.biketrainer.route

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class GpxParserTest {
    @Test
    fun `track becomes a route with distance and elevation`() {
        val route = gpx(
            """<trkpt lat="47.000" lon="8.0"><ele>400</ele></trkpt>
               <trkpt lat="47.000" lon="8.0"><ele>400</ele></trkpt>
               <trkpt lat="47.001" lon="8.0"/>
               <trkpt lat="47.002" lon="8.0"><ele>410.5</ele></trkpt>""",
        )

        assertEquals("Climb", route.name)
        assertEquals(listOf(400.0, 400.0, 410.5), route.points.map { it.elevationMeters })
        assertEquals(222.4, route.distanceMeters, 0.1)
    }

    @Test
    fun `files without usable elevation or structure are rejected`() {
        assertFailsWith<IllegalArgumentException> { gpx("""<trkpt lat="47" lon="8"/><trkpt lat="48" lon="8"/>""") }
        assertFailsWith<IllegalArgumentException> { gpx("") }
        assertFailsWith<IllegalArgumentException> { GpxParser.parse("no xml".byteInputStream(), "x") }
    }

    private fun gpx(points: String) = GpxParser.parse(
        """<gpx xmlns="http://www.topografix.com/GPX/1/1"><trk><name>Climb</name><trkseg>$points</trkseg></trk></gpx>"""
            .byteInputStream(),
        "fallback",
    )
}
