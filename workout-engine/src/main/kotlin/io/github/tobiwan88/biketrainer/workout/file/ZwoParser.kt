package io.github.tobiwan88.biketrainer.workout.file

import io.github.tobiwan88.biketrainer.domain.InputException
import io.github.tobiwan88.biketrainer.domain.Problem
import io.github.tobiwan88.biketrainer.domain.StepTarget
import io.github.tobiwan88.biketrainer.domain.Workout
import io.github.tobiwan88.biketrainer.domain.WorkoutStep
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import org.xml.sax.helpers.DefaultHandler
import java.io.InputStream
import java.io.StringReader
import javax.xml.parsers.SAXParserFactory
import kotlin.time.Duration.Companion.seconds

object ZwoParser {
    fun parse(input: InputStream, fallbackName: String): Workout {
        val handler = ZwoHandler()
        try {
            SAXParserFactory.newInstance().apply { isNamespaceAware = true }.newSAXParser().parse(input, handler)
        } catch (e: SAXException) {
            throw InputException(Problem.ZWO_INVALID, "Not a valid .zwo file", cause = e)
        }
        return Workout(handler.name.trim().ifEmpty { fallbackName }, handler.steps)
    }
}

private class ZwoHandler : DefaultHandler() {
    val steps = mutableListOf<WorkoutStep>()
    var name = ""
        private set

    private var isInsideWorkout = false
    private var isInsideName = false

    override fun startElement(uri: String, localName: String, qName: String, attributes: Attributes) {
        when {
            localName == "workout" -> isInsideWorkout = true
            localName == "name" -> isInsideName = true
            isInsideWorkout -> steps += parseSteps(localName, attributes)
        }
    }

    override fun characters(text: CharArray, start: Int, length: Int) {
        if (isInsideName) name += String(text, start, length)
    }

    override fun endElement(uri: String, localName: String, qName: String) {
        when (localName) {
            "workout" -> isInsideWorkout = false
            "name" -> isInsideName = false
        }
    }

    override fun resolveEntity(publicId: String?, systemId: String?) = InputSource(StringReader(""))

    private fun parseSteps(element: String, attributes: Attributes): List<WorkoutStep> = when (element) {
        "Warmup", "Cooldown", "Ramp" -> listOf(
            step(attributes, "Duration", StepTarget.FtpPercent(attributes.percent("PowerLow"), attributes.percent("PowerHigh"))),
        )
        "SteadyState" -> listOf(step(attributes, "Duration", StepTarget.FtpPercent(attributes.percent("Power"))))
        "IntervalsT" -> {
            val on = step(attributes, "OnDuration", StepTarget.FtpPercent(attributes.percent("OnPower")))
            val off = step(attributes, "OffDuration", StepTarget.FtpPercent(attributes.percent("OffPower")))
            List(attributes.number("Repeat").toInt()) { listOf(on, off) }.flatten()
        }
        "FreeRide", "MaxEffort" -> listOf(step(attributes, "Duration", StepTarget.FreeRide))
        else -> {
            if (attributes.getValue("Duration") != null && !element.equals("textevent", ignoreCase = true)) {
                throw InputException(Problem.ZWO_STEP_UNSUPPORTED, "Unsupported workout step <$element>", element)
            }
            emptyList()
        }
    }

    private fun step(attributes: Attributes, duration: String, target: StepTarget) =
        WorkoutStep(attributes.number(duration).seconds, target)

    private fun Attributes.percent(name: String) = number(name) * 100

    private fun Attributes.number(name: String): Double =
        getValue(name)?.toDoubleOrNull()
            ?: throw InputException(Problem.ZWO_STEP_INCOMPLETE, "Workout step without a valid $name", name)
}
