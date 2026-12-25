package io.github.tobiwan88.biketrainer.fit

import io.github.tobiwan88.biketrainer.domain.RideSample
import io.github.tobiwan88.biketrainer.domain.RideSummary
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds

class FitRideTest {
    private val start = 1_000_000_000L
    private val startMs = (start + 631_065_600) * 1000

    private fun rideWith(build: FitBytes.() -> Unit) = FitRide.parse(FitBytes().apply(build).build())

    private fun FitBytes.records(vararg seconds: Long, power: Long = 200) = apply {
        define(0, 20, TIMESTAMP, POWER)
        seconds.forEach { data(0, start + it, power) }
    }

    private fun secondsOf(ride: FitRide) = ride.samples.map { (it.recordedAtMs - startMs) / 1000 }

    @Test
    fun `an exported ride reads back as it was recorded`() {
        val recorded = (0..60).filter { it !in 20..40 }.map {
            RideSample(
                recordedAtMs = startMs + it * 1000,
                powerWatts = 180 + it,
                cadenceRpm = 90.0,
                heartRateBpm = if (it < 10) null else 140,
                speedKph = 36.0,
                distanceMeters = it * 10.0,
                gradePercent = -1.5,
            )
        }

        val read = FitRide.parse(FitActivity.encode(recorded, ftpWatts = 250, isVirtualRoute = true))

        assertEquals(recorded, read.samples)
    }

    @Test
    fun `big endian messages with developer fields are read`() {
        val name = Field(2, STRING, 8)
        val ride = rideWith {
            define(1, 20, TIMESTAMP, HEART_RATE, name, POWER, DISTANCE, isBigEndian = true, developerSizes = listOf(2, 4))
            data(1, start, 150, 0, 260, 500)
            data(1, start + 1, 151, 0, 270, 1500)
        }

        assertEquals(listOf(260, 270), ride.samples.map { it.powerWatts })
        assertEquals(listOf(150, 151), ride.samples.map { it.heartRateBpm })
        assertEquals(15.0, ride.samples.last().distanceMeters)
    }

    @Test
    fun `compressed headers carry the time across the five bit limit`() {
        val ride = rideWith {
            define(0, 20, TIMESTAMP, POWER)
            define(1, 20, POWER)
            data(0, start + 30, 100)
            (31L..36L).forEach { compressed(1, start + it, 100) }
        }

        assertEquals((30L..36L).toList(), secondsOf(ride))
    }

    @Test
    fun `values hold between records until the timer stops or the gap is long`() {
        val ride = rideWith {
            records(0, 4, 10)
            define(1, 21, TIMESTAMP, Field(0, ENUM, 1), Field(1, ENUM, 1))
            data(1, start + 10, 0, 4)
            define(0, 20, TIMESTAMP, POWER)
            data(0, start + 20, 300)
            data(0, start + 300, 300)
        }

        assertEquals((0L..10L).toList() + 20L + 300L, secondsOf(ride))
        assertEquals(10.seconds, RideSummary.of(ride.samples).ridingTime)
    }

    @Test
    fun `several records of one second are one sample`() {
        val ride = rideWith {
            define(0, 20, TIMESTAMP, POWER)
            define(1, 20, TIMESTAMP, HEART_RATE, CADENCE)
            data(0, start, 200)
            data(1, start, 140, 85)
            data(0, start + 1, 210)
        }

        assertEquals(RideSample(startMs, powerWatts = 200, heartRateBpm = 140, cadenceRpm = 85.0), ride.samples.first())
        assertEquals(2, ride.samples.size)
    }

    @Test
    fun `unset values and times since power on are ignored`() {
        val ride = rideWith {
            define(0, 20, TIMESTAMP, POWER, HEART_RATE)
            data(0, 500, 200, 100)
            data(0, start, 0xFFFF, 0xFF)
            data(0, start + 1, 0, 120)
        }

        assertEquals(2, ride.samples.size)
        assertNull(ride.samples.first().powerWatts)
        assertNull(ride.samples.first().heartRateBpm)
        assertEquals(0, ride.samples.last().powerWatts)
    }

    @Test
    fun `short headers and appended files are read`() {
        val first = FitBytes().records(0, 1).build(headerSize = 12)
        val second = FitBytes().records(2, 3).build()

        assertEquals((0L..3L).toList(), secondsOf(FitRide.parse(first + second)))
    }

    @Test
    fun `only the bike parts of a multisport file count`() {
        val ride = rideWith {
            records(0, 1, 100, 101)
            define(1, 18, TIMESTAMP, Field(2, UINT32, 4), Field(5, ENUM, 1))
            data(1, start + 1, start, 1)
            data(1, start + 101, start + 100, 2)
        }

        assertEquals(listOf(100L, 101L), secondsOf(ride))
    }

    @Test
    fun `a session lasts its elapsed time, not until it was saved`() {
        val ride = rideWith {
            records(0, 1, 100, 101)
            define(1, 18, TIMESTAMP, Field(2, UINT32, 4), Field(7, UINT32, 4), Field(5, ENUM, 1))
            data(1, start + 101, start, 1_000, 1)
            data(1, start + 101, start + 100, 1_000, 2)
        }

        assertEquals(listOf(100L, 101L), secondsOf(ride))
    }

    @Test
    fun `a file with endless sessions is rejected`() {
        val error = assertFailsWith<FitException> {
            rideWith {
                records(0, 1)
                define(1, 18, Field(5, ENUM, 1))
                repeat(1_001) { data(1, 2) }
            }
        }

        assertEquals("The .fit file holds too many sessions", error.message)
    }

    @Test
    fun `a file with endless pauses is rejected`() {
        val error = assertFailsWith<FitException> {
            rideWith {
                records(0, 1)
                define(1, 21, TIMESTAMP, Field(0, ENUM, 1), Field(1, ENUM, 1))
                repeat(10_001) { data(1, start + it, 0, 4) }
            }
        }

        assertEquals("The .fit file holds too many pauses", error.message)
    }

    @Test
    fun `a run is not a ride`() {
        val error = assertFailsWith<FitException> {
            rideWith {
                records(0, 1)
                define(1, 18, Field(5, ENUM, 1))
                data(1, 1)
            }
        }

        assertEquals("The .fit file is not a bike ride", error.message)
    }

    @Test
    fun `a workout file is not a ride`() {
        assertFailsWith<FitException> {
            rideWith {
                define(1, 0, Field(0, ENUM, 1))
                data(1, 5)
                records(0, 1)
            }
        }
    }

    @Test
    fun `an empty activity has no ride`() {
        assertFailsWith<FitException> { rideWith { records(0) } }
    }

    @Test
    fun `other and cut off files fail with a message`() {
        val file = FitBytes().records(0, 1, 2).build()

        assertEquals("Not a .fit file", assertFailsWith<FitException> { FitRide.parse(ByteArray(100)) }.message)
        (0 until file.size).forEach { length ->
            assertFailsWith<FitException>("cut at $length") { FitRide.parse(file.copyOf(length)) }
        }
        val damaged = file.copyOf().also { it[30] = (it[30] + 1).toByte() }
        assertEquals("The .fit file is damaged", assertFailsWith<FitException> { FitRide.parse(damaged) }.message)
    }

    @Test
    fun `garbage behind a valid checksum never crashes`() {
        val file = FitActivity.encode(List(20) { RideSample(startMs + it * 1000, powerWatts = 200) }, 250, false)
        val random = Random(1)
        repeat(20_000) {
            val content = file.copyOf(file.size - 2)
            repeat(random.nextInt(1, 6)) { content[random.nextInt(14, content.size)] = random.nextInt().toByte() }
            try {
                FitRide.parse(withCrc(content))
            } catch (_: FitException) {
            }
        }
    }
}
