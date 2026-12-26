package io.github.tobiwan88.velopace.garmin

import io.github.tobiwan88.velopace.domain.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.zip.ZipInputStream
import kotlin.time.Duration.Companion.seconds

class Garmin internal constructor(
    private val key: String,
    private val base: String,
    private val now: () -> Long,
) : RideSource {
    constructor(key: String) : this(key, "https://personal.connectapi.garmin.com", System::currentTimeMillis)

    private var token = ""
    private var expires = 0L
    private var retry = 0L

    override suspend fun fetch(accept: suspend (SourceRide) -> Unit): Int {
        var skipped = 0
        val list = JSONArray(get("/activitylist-service/activities/search/activities?start=0&limit=10&activityType=cycling").decodeToString())
        val seen = mutableSetOf<Long>()
        for (index in 0 until minOf(list.length(), 10)) {
            val item = list.getJSONObject(index)
            val id = item.getLong("activityId")
            if (id <= 0 || !seen.add(id)) continue
            val start = LocalDateTime.parse(item.getString("startTimeGMT").replace(' ', 'T'))
            val fit = try {
                unpack(get("/download-service/files/activity/$id", MAX_FILE))
            } catch (e: InvalidResponse) {
                skipped++
                continue
            }
            accept(SourceRide(id.toString(), start.toInstant(ZoneOffset.UTC).toEpochMilli(), fit))
        }
        return skipped
    }

    override fun hints(today: LocalDate): HealthData {
        val sleep = JSONObject(get("/sleep-service/sleep/dailySleep?date=$today").decodeToString())
        val days = JSONObject(get("/usersummary-service/v2/dailysummaries?startDate=${today.minusDays(29)}&endDate=$today")
            .decodeToString()).getJSONArray("data")
        val rates = mutableMapOf<LocalDate, Int>()
        for (index in 0 until days.length()) {
            val day = days.getJSONObject(index)
            val bpm = day.optJSONObject("heartRate")?.optInt("restingValue") ?: continue
            if (bpm in 20..220) rates[LocalDate.parse(day.getString("calendarDate"))] = bpm
        }
        return HealthData(
            lastNightSleep = sleep.optInt("sleepTimeSeconds").takeIf { it in 7200..86400 }?.seconds,
            restingHeartRate = restingRate(today, rates),
        )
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
            when (http.responseCode) {
                200 -> return http.inputStream.use { it.bounded(limit) }
                204, 404 -> if (path.startsWith("/sleep-service")) return "{}".encodeToByteArray() else throw InvalidResponse()
                400 -> if (post) throw InvalidKey() else throw InvalidResponse()
                401, 403 -> throw InvalidKey()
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

private const val MAX_FILE = 20 * 1024 * 1024

private fun unpack(bytes: ByteArray): ByteArray = try {
    readArchive(bytes)
} catch (e: IOException) {
    throw InvalidResponse()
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
