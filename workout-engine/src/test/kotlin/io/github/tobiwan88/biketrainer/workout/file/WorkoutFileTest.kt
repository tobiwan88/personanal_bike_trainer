package io.github.tobiwan88.biketrainer.workout.file

import io.github.tobiwan88.biketrainer.domain.StepTarget.FreeRide
import io.github.tobiwan88.biketrainer.domain.StepTarget.FtpPercent
import io.github.tobiwan88.biketrainer.domain.Workout
import io.github.tobiwan88.biketrainer.domain.WorkoutStep
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class WorkoutFileTest {
    @Test
    fun `zwo steps are read and intervals are expanded`() {
        val workout = zwo(
            """
            <Warmup Duration="600" PowerLow="0.25" PowerHigh="0.75"><textevent timeoffset="5" message="Hi"/></Warmup>
            <IntervalsT Repeat="2" OnDuration="60" OffDuration="30" OnPower="1.25" OffPower="0.5"/>
            <FreeRide Duration="300" FlatRoad="1"/>
            """,
        )

        assertEquals("Test ride", workout.name)
        assertEquals(
            listOf(
                WorkoutStep(10.minutes, FtpPercent(25.0, 75.0)),
                WorkoutStep(60.seconds, FtpPercent(125.0)),
                WorkoutStep(30.seconds, FtpPercent(50.0)),
                WorkoutStep(60.seconds, FtpPercent(125.0)),
                WorkoutStep(30.seconds, FtpPercent(50.0)),
                WorkoutStep(5.minutes, FreeRide),
            ),
            workout.steps,
        )
    }

    @Test
    fun `broken or unsupported zwo files are rejected`() {
        assertFailsWith<IllegalArgumentException> { ZwoParser.parse("no xml".byteInputStream(), "x") }
        assertFailsWith<IllegalArgumentException> { zwo("<SteadyState Duration=\"60\"/>") }
        assertFailsWith<IllegalArgumentException> { zwo("<Swim Duration=\"60\"/>") }
        assertFailsWith<IllegalArgumentException> { zwo("") }
    }

    @Test
    fun `erg watts convert to percent of the ftp in the file`() {
        val workout = ErgParser.parse(course("MINUTES WATTS", "FTP = 200"), "fallback", riderFtpWatts = 300)

        assertEquals(
            Workout(
                "fallback",
                listOf(WorkoutStep(5.minutes, FtpPercent(50.0, 100.0)), WorkoutStep(90.seconds, FtpPercent(75.0))),
            ),
            workout,
        )
    }

    @Test
    fun `erg without ftp uses the rider ftp and mrc stays in percent`() {
        val erg = ErgParser.parse(course("MINUTES WATTS"), "x", riderFtpWatts = 400)
        val mrc = ErgParser.parse(course("MINUTES PERCENT"), "x", riderFtpWatts = 400)

        assertEquals(FtpPercent(25.0, 50.0), erg.steps.first().target)
        assertEquals(FtpPercent(100.0, 200.0), mrc.steps.first().target)
    }

    private fun zwo(steps: String) = ZwoParser.parse(
        "<workout_file><name>Test ride</name><workout>$steps</workout></workout_file>".byteInputStream(),
        "fallback",
    )

    private fun course(units: String, setting: String = "VERSION = 2") = """
        [COURSE HEADER]
        $setting
        $units
        [END COURSE HEADER]
        [COURSE DATA]
        0.00	100
        5.00	200
        5.00	150
        6.50	150
        [END COURSE DATA]
    """.trimIndent()
}
