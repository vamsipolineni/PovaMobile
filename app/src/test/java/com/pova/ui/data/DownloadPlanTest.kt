package com.pova.ui.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DownloadPlanTest {
    @Test fun splitCoversEveryByteOnce() {
        for (total in listOf(1L, 5L, 6L, 7L, 1000L, 10_000_000_019L)) {
            val parts = DownloadPlan.split(total, 6)
            assertEquals(0L, parts.first().start)
            assertEquals(total - 1, parts.last().end)
            assertEquals(total, parts.sumOf { it.end - it.start + 1 })
        }
    }

    @Test fun progressSurvivesARoundTrip() {
        val parts = DownloadPlan.split(100, 4).mapIndexed { i, p -> p.copy(next = p.start + i) }
        val back = DownloadPlan.decode(DownloadPlan.encode(parts), 100)
        assertEquals(parts, back)
        assertEquals(6L, DownloadPlan.received(back!!))
    }

    @Test fun aChangedOrDamagedPlanIsRejected() {
        val raw = DownloadPlan.encode(DownloadPlan.split(100, 4))
        assertNull(DownloadPlan.decode(raw, 101))
        assertNull(DownloadPlan.decode("0,9", 10))
        assertNull(DownloadPlan.decode("0,9,99", 10))
        assertNull(DownloadPlan.decode("", 10))
    }
}
