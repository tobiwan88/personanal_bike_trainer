package io.github.tobiwan88.biketrainer.route

import io.github.tobiwan88.biketrainer.domain.InputException
import io.github.tobiwan88.biketrainer.domain.Problem
import io.github.tobiwan88.biketrainer.domain.Route
import io.github.tobiwan88.biketrainer.domain.RoutePoint
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import org.xml.sax.helpers.DefaultHandler
import java.io.InputStream
import java.io.StringReader
import javax.xml.parsers.SAXParserFactory
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

object GpxParser {
    fun parse(input: InputStream, fallbackName: String): Route {
        val handler = GpxHandler()
        try {
            SAXParserFactory.newInstance().apply { isNamespaceAware = true }.newSAXParser().parse(input, handler)
        } catch (e: SAXException) {
            throw InputException(Problem.GPX_INVALID, "Not a valid .gpx file", cause = e)
        }
        return Route(handler.name ?: fallbackName, withDistances(handler.positions))
    }

    private fun withDistances(positions: List<GpxPosition>): List<RoutePoint> {
        val firstElevation = positions.firstNotNullOfOrNull { it.elevation }
            ?: throw InputException(Problem.GPX_WITHOUT_ELEVATION, "The .gpx file has no elevation")
        val points = mutableListOf<RoutePoint>()
        for (position in positions) {
            val previous = points.lastOrNull()
            val step = previous?.let { distanceMeters(it.latitude, it.longitude, position.latitude, position.longitude) }
            if (step != null && step < MIN_POINT_SPACING_METERS) continue
            points += RoutePoint(
                latitude = position.latitude,
                longitude = position.longitude,
                distanceMeters = if (previous == null || step == null) 0.0 else previous.distanceMeters + step,
                elevationMeters = position.elevation ?: previous?.elevationMeters ?: firstElevation,
            )
        }
        return points
    }

    private fun distanceMeters(fromLatitude: Double, fromLongitude: Double, toLatitude: Double, toLongitude: Double): Double {
        val from = Math.toRadians(fromLatitude)
        val to = Math.toRadians(toLatitude)
        val halfLatitude = (to - from) / 2
        val halfLongitude = Math.toRadians(toLongitude - fromLongitude) / 2
        val haversine = sin(halfLatitude).pow(2) + cos(from) * cos(to) * sin(halfLongitude).pow(2)
        return 2 * EARTH_RADIUS_METERS * asin(sqrt(haversine))
    }

    private const val EARTH_RADIUS_METERS = 6_371_000.0
    private const val MIN_POINT_SPACING_METERS = 1.0
}

private class GpxPosition(val latitude: Double, val longitude: Double, var elevation: Double? = null)

private class GpxHandler : DefaultHandler() {
    val positions = mutableListOf<GpxPosition>()
    var name: String? = null
        private set

    private var isInsidePoint = false
    private val text = StringBuilder()

    override fun startElement(uri: String, localName: String, qName: String, attributes: Attributes) {
        text.clear()
        if (localName in POINT_ELEMENTS) {
            isInsidePoint = true
            positions += GpxPosition(attributes.coordinate("lat"), attributes.coordinate("lon"))
        }
    }

    override fun characters(characters: CharArray, start: Int, length: Int) {
        text.append(characters, start, length)
    }

    override fun endElement(uri: String, localName: String, qName: String) {
        when {
            localName in POINT_ELEMENTS -> isInsidePoint = false
            localName == "ele" && isInsidePoint -> positions.last().elevation = text.toString().trim().toDoubleOrNull()
            localName == "name" && !isInsidePoint && name == null -> name = text.toString().trim().ifEmpty { null }
        }
    }

    override fun resolveEntity(publicId: String?, systemId: String?) = InputSource(StringReader(""))

    private fun Attributes.coordinate(name: String): Double =
        getValue(name)?.toDoubleOrNull()
            ?: throw InputException(Problem.GPX_POINT_INCOMPLETE, "Track point without a valid $name", name)

    private companion object {
        val POINT_ELEMENTS = setOf("trkpt", "rtept")
    }
}
