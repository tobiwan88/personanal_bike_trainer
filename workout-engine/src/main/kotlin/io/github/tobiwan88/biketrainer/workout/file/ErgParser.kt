package io.github.tobiwan88.biketrainer.workout.file

import io.github.tobiwan88.biketrainer.domain.InputException
import io.github.tobiwan88.biketrainer.domain.Problem
import io.github.tobiwan88.biketrainer.domain.StepTarget
import io.github.tobiwan88.biketrainer.domain.Workout
import io.github.tobiwan88.biketrainer.domain.WorkoutStep
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

/** Reads .erg (watts) and .mrc (percent of FTP) files. */
object ErgParser {
    private val DATA_ROW = Regex("""^(-?[\d.]+)\s+(-?[\d.]+)(\s.*)?$""")

    fun parse(text: String, fallbackName: String, riderFtpWatts: Int): Workout {
        val lines = text.lines().map(String::trim)
        val header = lines.section("COURSE HEADER")
        val ftpWatts = header.setting("FTP")?.toDoubleOrNull()?.takeIf { it > 0 } ?: riderFtpWatts.toDouble()
        val isWatts = header.any { it.uppercase().split(Regex("\\s+")) == listOf("MINUTES", "WATTS") }

        val points = lines.section("COURSE DATA").filter(String::isNotEmpty).map { line ->
            val row = DATA_ROW.matchEntire(line)
                ?: throw InputException(Problem.ERG_DATA_INVALID, "Invalid course data: $line", line)
            val (minutes, power) = row.destructured
            val value = power.toDouble()
            minutes.toDouble() to if (isWatts) value / ftpWatts * 100 else value
        }
        val steps = points.zipWithNext().filter { (from, to) -> to.first != from.first }.map { (from, to) ->
            val duration = (to.first - from.first).minutes.inWholeMilliseconds.milliseconds
            WorkoutStep(duration, StepTarget.FtpPercent(from.second, to.second))
        }
        return Workout(header.setting("DESCRIPTION")?.ifEmpty { null } ?: fallbackName, steps)
    }

    private fun List<String>.section(name: String): List<String> {
        val start = indexOfFirst { it.equals("[$name]", ignoreCase = true) }
        if (start < 0) throw InputException(Problem.ERG_SECTION_MISSING, "Missing [$name]", name)
        return drop(start + 1).takeWhile { !it.startsWith("[") }
    }

    private fun List<String>.setting(name: String): String? =
        firstOrNull { it.substringBefore('=').trim().equals(name, ignoreCase = true) && '=' in it }
            ?.substringAfter('=')?.trim()
}
