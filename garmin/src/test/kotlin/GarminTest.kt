package io.github.tobiwan88.velopace.garmin

import com.sun.net.httpserver.HttpServer
import io.github.tobiwan88.velopace.domain.*
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.*
import kotlin.time.Duration.Companion.hours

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

    @BeforeTest fun start() {
        server.createContext("/") { exchange ->
            val path = exchange.requestURI.path
            val auth = exchange.requestHeaders.getFirst("Authorization")
            val item = """{"activityId":42,"startTimeGMT":"2026-01-01 10:00:00"}"""
            val data = when {
                path.startsWith("/personal") && auth == "ApiKey synthetic" && exchange.requestMethod == "POST" ->
                    "token${++tokens}".encodeToByteArray()
                auth != "Bearer token$tokens" -> error("Unexpected authorization")
                path.startsWith("/activitylist") -> "[$item,$item]".encodeToByteArray()
                path.startsWith("/sleep") -> """{"sleepTimeSeconds":18000}""".encodeToByteArray()
                path.startsWith("/usersummary") -> (0..7).joinToString(prefix = """{"data":[""", postfix = "]}") {
                    """{"calendarDate":"${today.minusDays(it.toLong())}","heartRate":{"restingValue":${if (it == 0) 80 else 60}}}"""
                }.encodeToByteArray()
                else -> archive
            }
            exchange.responseHeaders.add("Retry-After", "90")
            exchange.sendResponseHeaders(if (path.startsWith("/personal")) 200 else status, data.size.toLong())
            exchange.responseBody.use { it.write(data) }
        }
        server.start()
    }

    @AfterTest fun stop() = server.stop(0)

    @Test fun duplicatesAndExpiry() = runBlocking {
        val rides = mutableListOf<SourceRide>()
        source.fetch { rides += it }
        assertEquals("42", rides.single().id)
        assertContentEquals(byteArrayOf(0), rides.single().fit)
        val health = source.hints(today)
        assertEquals(5.hours, health.lastNightSleep)
        assertEquals(RestingHeartRate(80, 60), health.restingHeartRate)
        assertEquals(1, tokens)
        now += 86_400_000
        source.fetch {}
        assertEquals(2, tokens)
    }

    @Test fun unauthorizedRetriesOnlyOnce() = runBlocking {
        status = 401
        assertFailsWith<InvalidKey> { source.fetch {} }
        assertEquals(2, tokens)
    }

    @Test fun backoff() = runBlocking {
        status = 429
        assertEquals(91000L, assertFailsWith<RateLimited> { source.fetch {} }.untilMs)
        status = 200
        assertFailsWith<RateLimited> { source.fetch {} }
        now += 90000
        assertEquals(0, source.fetch {})
    }

    @Test fun rejectsBadArchives() = runBlocking {
        for (bad in listOf(byteArrayOf(1), zip(9), zip(1, 20 * 1024 * 1024 + 1))) {
            archive = bad
            assertEquals(1, source.fetch { fail("Unexpected ride") })
        }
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
