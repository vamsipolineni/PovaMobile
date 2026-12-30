package com.pova.ui.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.UUID

internal data class HealthSample(val ms: Long, val success: Boolean, val kind: String)

internal fun healthSummary(window: List<HealthSample>): String {
    val last = window.lastOrNull() ?: return "No recent requests"
    val good = window.filter { it.success }
    val average = good.map { it.ms }.average().takeIf { good.isNotEmpty() }?.toLong()
    val status = when {
        !last.success -> "Failing"
        average == null -> "No data"
        average >= 3000 -> "Slow"
        average >= 1000 -> "Good"
        else -> "Fast"
    }
    val latency = average?.let { " · $it ms" }.orEmpty()
    return "$status$latency · ${good.size * 100 / window.size}% OK · ${last.kind}"
}

// Process-local only. Never retain configured URLs, tokens, titles or response bodies.
internal class HealthHistory {
    private val samples = linkedMapOf<UUID, List<HealthSample>>()
    val updates = MutableStateFlow(0L)
    private fun key(base: String) = UUID.nameUUIDFromBytes(base.toByteArray())

    @Synchronized fun record(base: String, sample: HealthSample) {
        val id = key(base)
        samples[id] = (samples.remove(id).orEmpty() + sample).takeLast(10)
        if (samples.size > 100) samples.remove(samples.keys.first())
        updates.value++
    }

    @Synchronized fun recent(base: String) = samples[key(base)].orEmpty()

    suspend fun <T> measure(base: String, kind: String, request: suspend () -> T): T {
        val start = System.nanoTime()
        fun finish(ok: Boolean) = record(base, HealthSample((System.nanoTime() - start) / 1_000_000, ok, kind))
        return try {
            request().also { finish(true) }
        } catch (e: CancellationException) {
            if (e is TimeoutCancellationException) finish(false)
            throw e
        } catch (e: Exception) {
            finish(false)
            throw e
        }
    }
}

internal val addonHealth = HealthHistory()
