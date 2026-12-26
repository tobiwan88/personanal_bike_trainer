package io.github.tobiwan88.velopace.garmin

import com.sun.net.httpserver.HttpServer
import io.github.tobiwan88.velopace.domain.*
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.time.Instant
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.*
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GarminTest {
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    private var now = 1000L
    private val source = Garmin("synthetic", "http://127.0.0.1:${server.address.port}") { now }
    private var tokens = 0
    private var status = 200
    private var archive = zip(1)
    private val today = LocalDate.of(2026, 1, 15)

    /** Activity ids, newest first. */
    private var activities = listOf(42L, 42L)
    private var startTime = "2026-01-01 10:00:00"
    private var ignoresStart = false

    /** The status for one path, or 0 to hang up without an answer. */
    private val failing = mutableMapOf<String, Int>()
    private val requested = mutableListOf<String>()
    private val agents = mutableSetOf<String>()

    @BeforeTest fun start() {
        server.createContext("/") { exchange ->
            val path = exchange.requestURI.path
            val auth = exchange.requestHeaders.getFirst("Authorization")
            requested += path
            agents += exchange.requestHeaders.getFirst("User-Agent")
            val failure = failing.entries.firstOrNull { path.endsWith(it.key) }?.value
            if (failure == 0) return@createContext exchange.close()
            val data = when {
                path.startsWith("/personal") && auth == "ApiKey synthetic" && exchange.requestMethod == "POST" ->
                    "token${++tokens}".encodeToByteArray()
                auth != "Bearer token$tokens" -> error("Unexpected authorization")
                path.startsWith("/activitylist") -> page(exchange.requestURI.query)
                path.startsWith("/sleep") -> """{"sleepTimeSeconds":18000}""".encodeToByteArray()
                path.startsWith("/usersummary") -> (0..7).joinToString(prefix = """{"data":[""", postfix = "]}") {
                    """{"calendarDate":"${today.minusDays(it.toLong())}","heartRate":{"restingValue":${if (it == 0) 80 else 60}}}"""
                }.encodeToByteArray()
                else -> archive
            }
            exchange.responseHeaders.add("Retry-After", "90")
            val code = failure ?: if (path.startsWith("/personal")) 200 else status
            exchange.sendResponseHeaders(code, data.size.toLong())
            exchange.responseBody.use { it.write(data) }
        }
        server.start()
    }

    @AfterTest fun stop() = server.stop(0)

    private fun page(query: String): ByteArray {
        val parameters = query.split('&').associate { it.substringBefore('=') to it.substringAfter('=') }
        val start = if (ignoresStart) 0 else parameters.getValue("start").toInt()
        return activities.drop(start).take(parameters.getValue("limit").toInt())
            .joinToString(prefix = "[", postfix = "]") { """{"activityId":$it,"startTimeGMT":"$startTime"}""" }
            .encodeToByteArray()
    }

    private val rides = mutableListOf<SourceRide>()

    private fun fetch(wants: (SourceRide) -> Boolean = { true }) =
        runBlocking { source.fetch({ wants(it) }) { ride, _ -> rides += ride } }

    @Test fun duplicatesAndExpiry() {
        assertEquals(FetchReport(), fetch())
        assertEquals(SourceRide("42", Instant.parse("2026-01-01T10:00:00Z").toEpochMilli()), rides.single())
        assertEquals(5.hours, source.lastNightSleep(today))
        assertEquals(RestingHeartRate(80, 60), source.restingHeartRate(today))
        assertEquals(1, tokens)
        now += 86_400_000
        fetch()
        assertEquals(2, tokens)
        assertEquals(setOf("VeloPace"), agents)
    }

    @Test fun readsAllPages() {
        activities = (1L..23L).toList()
        assertEquals(FetchReport(), fetch())
        assertEquals(activities.map { it.toString() }, rides.map { it.id })
    }

    @Test fun stopsAtTheLimitAndSaysSo() {
        activities = (1L..60L).toList()
        assertTrue(fetch().capped)
        assertEquals(50, rides.size)

        rides.clear()
        activities = (1L..50L).toList()
        assertFalse(fetch().capped)
        assertEquals(50, rides.size)
    }

    @Test fun stopsIfAPageBringsNothingNew() {
        activities = (1L..30L).toList()
        ignoresStart = true
        assertEquals(FetchReport(), fetch())
        assertEquals(10, rides.size)
    }

    @Test fun downloadsOnlyWhatIsWanted() {
        activities = listOf(1, 2, 3)
        fetch { it.id == "2" }
        assertEquals("2", rides.single().id)
        assertEquals(listOf("/download-service/files/activity/2"), requested.filter { it.startsWith("/download") })
    }

    @Test fun oneFailingRideLeavesTheOthers() {
        activities = listOf(1, 2, 3, 4, 5)
        failing["/activity/1"] = 403
        failing["/activity/2"] = 500
        failing["/activity/3"] = 0
        failing["/activity/4"] = 404
        assertEquals(FetchReport(failed = 4), fetch())
        assertEquals("5", rides.single().id)
    }

    @Test fun anUnknownStartTimeStillImports() {
        startTime = "yesterday"
        assertEquals(FetchReport(), fetch())
        assertNull(rides.single().startedAtMs)
    }

    @Test fun recoveryValuesFailAlone() {
        failing["/dailySleep"] = 500
        assertFailsWith<InvalidResponse> { source.lastNightSleep(today) }
        assertEquals(RestingHeartRate(80, 60), source.restingHeartRate(today))
    }

    @Test fun unauthorizedRetriesOnlyOnce() {
        status = 401
        assertFailsWith<InvalidKey> { fetch() }
        assertEquals(2, tokens)
    }

    @Test fun aForbiddenListMeansABadKey() {
        status = 403
        assertFailsWith<InvalidKey> { fetch() }
    }

    @Test fun backoff() {
        status = 429
        assertEquals(91000L, assertFailsWith<RateLimited> { fetch() }.untilMs)
        status = 200
        assertFailsWith<RateLimited> { fetch() }
        now += 90000
        assertEquals(FetchReport(), fetch())
    }

    @Test fun rejectsBadArchives() {
        for (bad in listOf(byteArrayOf(1), zip(9), zip(1, 20 * 1024 * 1024 + 1))) {
            archive = bad
            assertEquals(FetchReport(unreadable = 1), fetch())
        }
        assertTrue(rides.isEmpty())
    }

    private fun zip(count: Int, size: Int = 1): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            repeat(count) {
                zip.putNextEntry(ZipEntry(if (it == 0) "ride.fit" else "$it.txt"))
                zip.write(ByteArray(size))
            }
        }
        return output.toByteArray()
    }
}
