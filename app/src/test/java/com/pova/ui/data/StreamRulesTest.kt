package com.pova.ui.data

import org.junit.Assert.*
import org.junit.Test

class StreamRulesTest {
    private val rules = StreamRules()
    private val phone = StreamDevice(true, false, false)
    private fun facts(q: SourceQuality, cached: Boolean = false, tag: String? = null) =
        SourceFacts(q, cached, 0, 0.0, listOfNotNull(tag?.let { SourceDetail(FactKind.PICTURE, it) }))
    private val full = facts(SourceQuality.FULL_HD)
    private val uhd = facts(SourceQuality.UHD)
    @Test fun cellularPrefers1080() { assertTrue(rules.rank(full, phone) < rules.rank(uhd, phone)) }
    @Test fun wifiPrefers4k() {
        val wifi = phone.copy(mobile = false)
        assertTrue(rules.rank(full, wifi) > rules.rank(uhd, wifi))
    }
    @Test fun cachedFirst() { assertTrue(rules.rank(full.copy(cached = true), phone) < rules.rank(full, phone)) }
    @Test fun disabledKeepsOrder() { assertEquals(0, rules.copy(enabled = false).rank(uhd, phone)) }
    @Test fun hdrRequiresSupport() {
        val hdr = facts(SourceQuality.FULL_HD, tag = "HDR10")
        assertTrue(rules.rank(hdr, phone) > rules.rank(full, phone))
        assertTrue(rules.rank(hdr, phone.copy(hdr = true)) < rules.rank(full, phone))
    }
    @Test fun dolbyRequiresSupport() {
        val dv = facts(SourceQuality.FULL_HD, tag = "Dolby Vision")
        assertTrue(rules.rank(dv, phone) > rules.rank(full, phone))
        assertTrue(rules.rank(dv, phone.copy(dolby = true)) < rules.rank(full, phone))
    }
    @Test fun cameraLabels() { listOf("HD-CAM","CAM","HDTS","TS","TeleSync").forEach { assertTrue(cameraCopy(it, "")) } }
    @Test fun keepTransportStreams() {
        assertFalse(cameraCopy("WEB-DL", "episode.ts"))
        assertFalse(cameraCopy("Camera", "Cats"))
    }
    @Test fun metadataAfterTransportStream() {
        for (title in listOf("episode.ts\n1.4 GB", "video.ts [1080p]", "movie.TS(English)", "film.ts?key=1")) {
            assertFalse(title, cameraCopy("WEB-DL", title))
        }
    }
    @Test fun releaseTagIsStillFiltered() {
        assertTrue(cameraCopy("HDTS", "movie.ts [1080p]"))
        assertTrue(cameraCopy("Movie.TS.1080p", ""))
        assertTrue(cameraCopy("movie.ts\nCAM", ""))
    }
}
