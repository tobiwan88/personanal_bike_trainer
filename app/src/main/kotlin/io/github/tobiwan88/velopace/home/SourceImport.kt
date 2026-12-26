package io.github.tobiwan88.velopace.home

import android.content.Context
import io.github.tobiwan88.velopace.domain.*
import io.github.tobiwan88.velopace.fit.FitException
import io.github.tobiwan88.velopace.ui.R
import io.github.tobiwan88.velopace.ui.home.SourceSetting
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.IOException
import java.time.LocalDate
import java.text.DateFormat

class SourceImport(
    private val context: Context,
    private val importer: FileImporter,
    private val scope: CoroutineScope,
    private val name: String,
    private val title: Int,
    private val terms: Int,
    private val privacy: Int,
    private val initial: () -> String,
    private val create: (String) -> RideSource,
) {
    private val key = SourceKey(context, name)
    private val prefs = context.getSharedPreferences(name, Context.MODE_PRIVATE)
    private var client: RideSource? = null
    val hints = MutableStateFlow<Pair<LocalDate, HealthData>?>(null)
    val state = MutableStateFlow(setting())

    private fun setting(message: String = "", busy: Boolean = false) = SourceSetting(
        active = key.active, busy = busy, message = message,
        expiry = prefs.getString("expiry", null)?.let(LocalDate::parse),
        title = title, terms = terms, privacy = privacy, initial = initial, enable = ::enable, disable = ::disable,
    )

    private fun enable(value: String, expiry: LocalDate?) = change {
        key.save(value)
        prefs.edit().putString("expiry", expiry?.toString()).apply()
    }

    private fun disable() = change {
        hints.value = null
        client = null
        key.delete()
        prefs.edit().remove("expiry").apply()
    }

    private fun change(action: () -> Unit) {
        if (state.value.busy) return
        state.value = setting(busy = true)
        scope.launch {
            state.value = try {
                withContext(Dispatchers.IO) { action() }
                setting()
            } catch (e: Exception) {
                setting(context.getString(R.string.source_storage))
            }
        }
    }

    fun fetch(settings: RiderSettings) {
        if (!key.active || state.value.busy) return
        state.value = setting(busy = true)
        scope.launch(Dispatchers.IO) {
            var added = 0
            var known = 0
            var skipped = 0
            val error = try {
                val retry = prefs.getLong("retry", 0)
                if (retry > System.currentTimeMillis()) throw RateLimited(retry)
                val source = client ?: create(key.read()).also { client = it }
                val unreadable = source.fetch { ride ->
                    ensureActive()
                    try {
                        if (importer.importRide(ride, name, settings).isNew) added++ else known++
                    } catch (e: FitException) {
                        skipped++
                    } catch (e: IllegalArgumentException) {
                        skipped++
                    }
                }
                skipped += unreadable
                val today = LocalDate.now()
                hints.value = source.hints(today)?.let { today to it }
                null
            } catch (e: CancellationException) {
                throw e
            } catch (e: InvalidKey) {
                context.getString(R.string.source_bad)
            } catch (e: RateLimited) {
                prefs.edit().putLong("retry", e.untilMs).apply()
                context.getString(R.string.source_retry, DateFormat.getDateTimeInstance().format(e.untilMs))
            } catch (e: IOException) {
                context.getString(R.string.source_network)
            } catch (e: Exception) {
                context.getString(R.string.source_error)
            }
            val counts = context.getString(R.string.source_counts, added, known, skipped)
            state.value = setting(listOfNotNull(error, counts).joinToString("\n"))
        }
    }
}
