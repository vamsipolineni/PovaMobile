package com.pova.ui.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SourceFactsTest {
    private fun facts(title: String) = sourceFacts(StreamSource("Source", title, "https://x", "Vault"))

    @Test fun readsAFullReleaseName() {
        val f = facts("Film.2024.2160p.AMZN.WEB-DL.DV.HDR10+.TrueHD.7.1.Atmos.HEVC Hindi 18.4 GB 👤 142 [RD+]")
        assertEquals(SourceQuality.UHD, f.quality)
        assertEquals(
            listOf("Prime Video", "WEB-DL", "Dolby Vision", "HDR10+", "TrueHD Atmos", "HEVC", "Hindi"), f.details,
        )
        assertEquals("18.4 GB", f.size)
        assertEquals(142, f.seeds)
        assertTrue(f.cached)
    }

    @Test fun smallFilesStayInMegabytes() = assertEquals("900 MB", facts("720p 900 MB").size)

    @Test fun plainLinksClaimNothing() {
        val f = facts("Direct link")
        assertEquals(SourceQuality.UNKNOWN, f.quality)
        assertTrue(f.details.isEmpty())
        assertNull(f.size)
        assertFalse(f.cached)
    }

    @Test fun notCachedIsOnlySaidWhenWritten() = assertFalse(facts("1080p uncached").cached)

    @Test fun aFilmNameIsNotAStreamingService() {
        fun services(name: String) = facts(name).badges.filter { it.kind == FactKind.SERVICE }.map { it.name }
        assertEquals(emptyList<String>(), services("Mad.Max.1979.1080p.BluRay.x264"))
        assertEquals(listOf("Max"), services("Film.2024.1080p.MAX.WEB-DL.DDP5.1"))
        assertEquals(listOf("Netflix"), services("Film.2024.1080p.NF.WEB-DL.DDP5.1"))
    }
}
