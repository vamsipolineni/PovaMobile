package com.pova.ui.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class AddonHealthTest {
    private val history = HealthHistory()
    private fun sample(ms: Long, ok: Boolean = true) = HealthSample(ms, ok, "Streams")
    @Test fun noRequests() { assertEquals("No recent requests", healthSummary(history.recent("a"))) }
    @Test fun separateProvidersAndLimit() {
        repeat(12) { history.record("a", sample(it.toLong())) }
        assertEquals(10, history.recent("a").size)
        assertEquals(2L, history.recent("a").first().ms)
        assertTrue(history.recent("b").isEmpty())
    }
    @Test fun failedThenRecovers() {
        history.record("a", sample(10, false))
        assertTrue(healthSummary(history.recent("a")).startsWith("Failing"))
        history.record("a", sample(320))
        assertEquals("Fast · 320 ms · 50% OK · Streams", healthSummary(history.recent("a")))
    }
    @Test fun latencyThresholds() {
        assertTrue(healthSummary(listOf(sample(1000))).startsWith("Good"))
        assertTrue(healthSummary(listOf(sample(3000))).startsWith("Slow"))
    }
    @Test fun cancellationIsNotFailure() {
        runCatching { runBlocking { history.measure("a","Catalog") { throw kotlinx.coroutines.CancellationException() } } }
        assertTrue(history.recent("a").isEmpty())
    }
    @Test fun errorPropagates() {
        assertTrue(runCatching { runBlocking { history.measure("a","Catalog") { error("Offline") } } }.isFailure)
        assertFalse(history.recent("a").single().success)
    }
}
