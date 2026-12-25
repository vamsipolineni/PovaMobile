package com.pova.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayerExtrasTest {
    @Test fun subtitlesMoveBothWaysWithinLimits() {
        val timing = SubtitleTiming()
        timing.move(1_500)
        assertEquals("later subtitles believe it is earlier", 8_500_000L, timing.shifted(10_000_000L))
        timing.move(-2_000)
        assertEquals("-0.5 s", SubtitleTiming.label(timing.shiftMs))
        timing.move(900_000)
        assertEquals(SubtitleTiming.LIMIT_MS, timing.shiftMs)
        timing.reset()
        assertEquals("0.0 s", SubtitleTiming.label(timing.shiftMs))
    }

    @Test fun readsPreviewPictures() {
        val vtt = "\uFEFFWEBVTT\r\n\r\n1\r\n00:00.000 --> 00:10.000\r\nsheet.jpg#xywh=0,0,160,90\r\n\r\n01:00:10.000 --> 01:00:20.000\r\n/other/b.jpg\r\n\r\nbroken --> line\r\nx.jpg\r\n"
        val pictures = parseSeekPictures(vtt, "https://cdn.test/show/previews.vtt")
        assertEquals(listOf("https://cdn.test/show/sheet.jpg", "https://cdn.test/other/b.jpg"), pictures.map { it.url })
        assertEquals(SeekPicture.Part(0, 0, 160, 90), pictures[0].part)
        assertEquals(pictures[0], pictures.at(9_000))
        assertEquals(pictures[0], pictures.at(60_000))
        assertEquals(pictures[1], pictures.at(3_610_000))
        assertNull(emptyList<SeekPicture>().at(5))
        assertNull(pictures.drop(1).at(5))
    }
}
