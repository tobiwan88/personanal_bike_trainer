package io.github.tobiwan88.velopace.home

import android.content.Context
import androidx.core.content.edit
import io.github.tobiwan88.velopace.domain.*
import io.github.tobiwan88.velopace.fit.FitException
import io.github.tobiwan88.velopace.ui.R
import io.github.tobiwan88.velopace.ui.home.SourceSetting
import java.io.IOException
import java.text.DateFormat
import java.time.LocalDate
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf

class SourceImport(
    private val context: Context,
    private val importer: FileImporter,
    private val scope: CoroutineScope,
    private val name: String,
    private val title: Int,
    private val terms: Int,
    private val privacy: Int,
    private val initial: () -> String,
    /** Reads the key only if the source needs one. */
    private val connect: (readKey: () -> String) -> RideSource,
) {
    private val key = SourceKey(context, name)
    private val prefs = context.getSharedPreferences(name, Context.MODE_PRIVATE)
    private var client: RideSource? = null
    private val mutableHints = MutableStateFlow<Pair<LocalDate, HealthData>?>(null)
    val hints = mutableHints.asStateFlow()
    private val mutableState = MutableStateFlow(setting())
    val state = mutableState.asStateFlow()

    private fun setting(message: String = "", busy: Boolean = false) = SourceSetting(
        active = key.active, busy = busy, message = message,
        expiry = prefs.getString("expiry", null)?.let(LocalDate::parse),
        title = title, terms = terms, privacy = privacy, initial = initial, enable = ::enable, disable = ::disable,
    )

    private fun enable(value: String, expiry: LocalDate?) = change {
        key.save(value)
        prefs.edit { putString("expiry", expiry?.toString()) }
    }

    private fun disable() = change {
        mutableHints.value = null
        client = null
        key.delete()
        prefs.edit { remove("expiry") }
    }

    private fun change(action: () -> Unit) {
        if (state.value.busy) return
        mutableState.value = setting(busy = true)
        scope.launch {
            mutableState.value = try {
                withContext(Dispatchers.IO) { action() }
                setting()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                setting(context.getString(R.string.source_storage))
            }
        }
    }

    fun fetch(settings: RiderSettings) {
        if (!key.active || state.value.busy) return
        mutableState.value = setting(busy = true)
        scope.launch(Dispatchers.IO) {
            var added = 0
            var known = 0
            var unreadable = 0
            var report = FetchReport()
            var hintError: String? = null
            val error = try {
                val retry = prefs.getLong("retry", 0)
                if (retry > System.currentTimeMillis()) throw RateLimited(retry)
                val source = client ?: connect(key::read).also { client = it }
                report = source.fetch(
                    wants = { ride ->
                        ensureActive()
                        val here = ride.startedAtMs?.let { importer.hasRide(it) } == true
                        if (here) known++
                        !here
                    },
                    accept = { ride, fit ->
                        ensureActive()
                        try {
                            if (importer.importRide(fit, "$name ${ride.id}", settings).isNew) added++ else known++
                        } catch (e: FitException) {
                            unreadable++
                        } catch (e: IllegalArgumentException) {
                            unreadable++
                        }
                    },
                )
                hintError = readHints(source)
                null
            } catch (e: CancellationException) {
                throw e
            } catch (e: InvalidKey) {
                context.getString(R.string.source_bad)
            } catch (e: RateLimited) {
                pause(e)
            } catch (e: IOException) {
                context.getString(R.string.source_network)
            } catch (e: Exception) {
                context.getString(R.string.source_error)
            }
            val capped = context.getString(R.string.source_capped).takeIf { report.capped }
            val counts = context.getString(
                R.string.source_counts, added, known, unreadable + report.unreadable, report.failed,
            )
            mutableState.value = setting(listOfNotNull(error, hintError, capped, counts).joinToString("\n"))
        }
    }

    /** Reads each value on its own, keeping today's earlier one if that fails. Returns what to tell the rider. */
    private fun readHints(source: RideSource): String? {
        val today = LocalDate.now()
        val before = hints.value?.takeIf { it.first == today }?.second
        var error: String? = null
        fun <T> read(previous: T?, value: () -> T?): T? = try {
            value()
        } catch (e: RateLimited) {
            error = pause(e)
            previous
        } catch (e: Exception) {
            error = context.getString(R.string.source_hints)
            previous
        }
        mutableHints.value = today to HealthData(
            lastNightSleep = read(before?.lastNightSleep) { source.lastNightSleep(today) },
            restingHeartRate = read(before?.restingHeartRate) { source.restingHeartRate(today) },
        )
        return error
    }

    private fun pause(limit: RateLimited): String {
        prefs.edit { putLong("retry", limit.untilMs) }
        return context.getString(R.string.source_retry, DateFormat.getDateTimeInstance().format(limit.untilMs))
    }
}

/** What every source last said. Without sources that is nothing, which `combine` would never tell. */
internal fun latestHints(sources: List<SourceImport>): Flow<List<Pair<LocalDate, HealthData>?>> =
    if (sources.isEmpty()) flowOf(emptyList()) else combine(sources.map { it.hints }) { it.toList() }
