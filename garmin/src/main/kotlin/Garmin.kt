package io.github.tobiwan88.velopace.garmin

import io.github.tobiwan88.velopace.domain.*
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeParseException
import java.util.zip.ZipInputStream
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import org.json.JSONArray
import org.json.JSONObject

class Garmin internal constructor(
    private val key: String,
    private val base: String,
    private val now: () -> Long,
) : RideSource {
    constructor(key: String) : this(key, "https://personal.connectapi.garmin.com", System::currentTimeMillis)

    private var token = ""
    private var expires = 0L
    private var retry = 0L

    override suspend fun fetch(
        wants: suspend (SourceRide) -> Boolean,
        accept: suspend (SourceRide, ByteArray) -> Unit,
    ): FetchReport {
        var unreadable = 0
        var failed = 0
        var start = 0
        val seen = mutableSetOf<Long>()
        // A page without a new ride is the end, also if the server ignores where to start.
        do {
            val page = JSONArray(get("$ACTIVITIES&start=$start&limit=$PAGE").decodeToString())
            start += page.length()
            val before = seen.size
            for (index in 0 until page.length()) {
                val item = page.optJSONObject(index)
                val id = item?.optLong("activityId") ?: 0
                if (item == null || id <= 0) {
                    unreadable++
                    continue
                }
                if (id in seen) continue
                if (seen.size == MAX_RIDES) return FetchReport(unreadable, failed, capped = true)
                seen += id
                val ride = SourceRide(id.toString(), startOf(item))
                if (!wants(ride)) continue
                val download = try {
                    get("/download-service/files/activity/$id", MAX_FILE)
                } catch (e: InvalidResponse) {
                    failed++
                    continue
                } catch (e: IOException) {
                    failed++
                    continue
                }
                val fit = unpack(download)
                if (fit == null) unreadable++ else accept(ride, fit)
            }
        } while (seen.size > before)
        return FetchReport(unreadable, failed)
    }

    override fun lastNightSleep(today: LocalDate): Duration? =
        JSONObject(get("/sleep-service/sleep/dailySleep?date=$today").decodeToString())
            .optInt("sleepTimeSeconds").takeIf { it in 7200..86400 }?.seconds

    override fun restingHeartRate(today: LocalDate): RestingHeartRate? {
        val days = JSONObject(
            get("/usersummary-service/v2/dailysummaries?startDate=${today.minusDays(29)}&endDate=$today")
                .decodeToString(),
        ).getJSONArray("data")
        val rates = mutableMapOf<LocalDate, Int>()
        for (index in 0 until days.length()) {
            val day = days.getJSONObject(index)
            val bpm = day.optJSONObject("heartRate")?.optInt("restingValue") ?: continue
            if (bpm in 20..220) rates[LocalDate.parse(day.getString("calendarDate"))] = bpm
        }
        return restingRate(today, rates)
    }

    private fun get(path: String, limit: Int = 2_000_000): ByteArray {
        repeat(2) { attempt ->
            if (now() >= expires) {
                token = request("/personalapitoken-service/personal-api/personal-api-key/token", "ApiKey $key", 16384, true)
                    .decodeToString().trim()
                if (token.isEmpty()) throw InvalidKey()
                expires = now() + 23 * 3600000L
            }
            try {
                return request(path, "Bearer $token", limit, false)
            } catch (e: InvalidKey) {
                expires = 0
                if (attempt == 1) throw e
            }
        }
        throw InvalidKey()
    }

    private fun request(path: String, auth: String, limit: Int, post: Boolean): ByteArray {
        if (now() < retry) throw RateLimited(retry)
        val http = URL(base + path).openConnection() as HttpURLConnection
        try {
            http.instanceFollowRedirects = false
            http.useCaches = false
            http.connectTimeout = 15000
            http.readTimeout = 30000
            http.requestMethod = if (post) "POST" else "GET"
            http.setRequestProperty("Authorization", auth)
            // Or the system sends one that names the phone.
            http.setRequestProperty("User-Agent", "VeloPace")
            when (http.responseCode) {
                200 -> return http.inputStream.use { it.bounded(limit) }
                204, 404 -> if (path.startsWith("/sleep-service")) return "{}".encodeToByteArray() else throw InvalidResponse()
                400 -> if (post) throw InvalidKey() else throw InvalidResponse()
                401 -> throw InvalidKey()
                // A key that may list rides but not have one file is still a good key.
                403 -> if (path.startsWith("/download-service")) throw InvalidResponse() else throw InvalidKey()
                429 -> {
                    val delay = http.getHeaderField("Retry-After")?.toLongOrNull()
                    retry = delay?.coerceIn(1, Int.MAX_VALUE.toLong())?.let { now() + it * 1000 }
                        ?: http.getHeaderFieldDate("Retry-After", now() + 60000)
                    throw RateLimited(retry)
                }
                else -> throw InvalidResponse()
            }
        } finally {
            http.disconnect()
        }
    }
}

private const val ACTIVITIES = "/activitylist-service/activities/search/activities?activityType=cycling"
private const val PAGE = 10
private const val MAX_RIDES = 50
private const val MAX_FILE = 20 * 1024 * 1024

private fun startOf(item: JSONObject): Long? = try {
    LocalDateTime.parse(item.optString("startTimeGMT").replace(' ', 'T')).toInstant(ZoneOffset.UTC).toEpochMilli()
} catch (e: DateTimeParseException) {
    null
}

/** The FIT file in a downloaded original, or null if there is no readable one. */
private fun unpack(bytes: ByteArray): ByteArray? = try {
    readArchive(bytes)
} catch (e: IOException) {
    null
} catch (e: IllegalArgumentException) {
    null
} catch (e: InvalidResponse) {
    null
}

private fun readArchive(bytes: ByteArray): ByteArray {
    var fit: ByteArray? = null
    var remaining = MAX_FILE
    ZipInputStream(bytes.inputStream()).use { zip ->
        var count = 0
        while (true) {
            val entry = zip.nextEntry ?: break
            if (++count > 8) throw InvalidResponse()
            val data = zip.bounded(remaining)
            remaining -= data.size
            if (entry.name.endsWith(".fit", true) && data.isNotEmpty()) {
                if (fit != null) throw InvalidResponse()
                fit = data
            }
        }
    }
    return fit ?: throw InvalidResponse()
}

private fun InputStream.bounded(limit: Int): ByteArray {
    val result = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (true) {
        val n = read(buffer)
        if (n < 0) return result.toByteArray()
        if (result.size() + n > limit) throw InvalidResponse()
        result.write(buffer, 0, n)
    }
}
