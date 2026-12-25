package com.pova.ui.data

import com.pova.ui.data.db.WatchTimeEntity
import com.pova.ui.player.introSkip
import com.pova.ui.player.showsNextUp
import com.pova.ui.work.episodesToAnnounce
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EpisodesTest {
    private fun ep(season: Int, number: Int, released: String = "2024-01-01") =
        EpisodeItem("s:$season:$number", "Ep $number", season, number, thumbnail = null, overview = "", released = released)

    private val today = "2026-12-23"

    @Test fun theNextEpisodeCrossesSeasonsAndIgnoresListOrder() {
        val list = listOf(ep(0, 1), ep(2, 1), ep(1, 2), ep(1, 1))
        assertEquals("s:1:2", nextEpisode(list, "s:1:1", today)?.id)
        assertEquals("s:2:1", nextEpisode(list, "s:1:2", today)?.id)
        assertNull(nextEpisode(list, "s:2:1", today))
        assertNull("a special is not followed by season 1", nextEpisode(list, "s:0:1", today))
        assertNull(nextEpisode(list, "unknown", today))
    }

    @Test fun anUnreleasedEpisodeIsNotNext() {
        assertNull(nextEpisode(listOf(ep(1, 1), ep(1, 2, "2026-12-24T01:00:00Z"), ep(1, 3)), "s:1:1", today))
        assertEquals("s:1:2", nextEpisode(listOf(ep(1, 1), ep(1, 2, "")), "s:1:1", today)?.id)
        assertEquals("s:1:2", nextEpisode(listOf(ep(1, 1), ep(1, 2, today)), "s:1:1", today)?.id)
    }

    @Test fun alertsStartQuietAndNameOnlyWhatIsNew() {
        val list = listOf(ep(0, 9, "2026-12-22"), ep(3, 1, "2026-12-15"), ep(3, 2, "2026-12-22"), ep(3, 3, "2026-12-29"))
        assertTrue(episodesToAnnounce(list, null, today).isEmpty())
        assertEquals(listOf("s:3:2"), episodesToAnnounce(list, "2026-12-20", today).map { it.id })
        assertTrue(episodesToAnnounce(list, "2026-12-22", today).isEmpty())
    }

    @Test fun theNextSourceResemblesTheLast() {
        fun source(addon: String, title: String, url: String? = "https://x/$addon$title") = StreamSource(addon, title, url, addon)
        val list = listOf(source("A", "2160p"), source("B", "1080p", null), source("B", "720p"), source("B", "1080p WEB"), source("A", "1080p"))
        assertEquals("1080p WEB", closestSource(list, source("B", "1080p").taste())?.title)
        assertEquals("1080p WEB", closestSource(list, source("C", "1080p").taste())?.title)
        assertEquals("2160p", closestSource(list, null)?.title)
        assertNull(closestSource(emptyList(), null))
    }

    @Test fun skipIntro() {
        val hour = 3_600_000L
        assertEquals(90_000L, introSkip(20_000, hour, 10_000, 90_000, true, false)?.toMs)
        assertNull(introSkip(95_000, hour, 10_000, 90_000, true, false))
        assertEquals(105_000L, introSkip(20_000, hour, 0, 0, true, false)?.toMs)
        assertNull("once", introSkip(20_000, hour, 0, 0, true, true))
        assertNull("movies", introSkip(20_000, hour, 0, 0, false, false))
        assertNull("late", introSkip(400_000, hour, 0, 0, true, false))
        assertNull("short clips", introSkip(1_000, 300_000, 0, 0, true, false))
    }

    @Test fun nextUpOnlyNearTheEnd() {
        assertFalse(showsNextUp(0, 0))
        assertFalse(showsNextUp(1_000_000, 1_200_000))
        assertTrue(showsNextUp(1_175_000, 1_200_000))
        assertFalse(showsNextUp(20_000, 40_000))
    }

    @Test fun theYearAddsUpMonthsPerProfile() {
        fun row(month: String, who: String, key: String, genres: String, minutes: Long) =
            WatchTimeEntity(month, who, key, key, null, genres, minutes * 60_000)
        val year = summariseYear(
            listOf(
                row("2026-01", "p1", "a", "Drama", 30), row("2026-03", "p1", "a", "Drama", 60), row("2026-03", "p1", "b", "Comedy,Drama", 30),
                row("2026-03", "p2", "c", "Horror", 900), row("2025-03", "p1", "d", "Horror", 900),
            ),
            "p1", 2026,
        )
        assertEquals("2 h", watchedLabel(year.watchedMs))
        assertEquals(2, year.titles)
        assertEquals(listOf("a", "b"), year.favourites.map { it.title })
        assertEquals("Drama" to 1f, year.genres.first())
        assertEquals(3, year.busiestMonth)
        assertNull(summariseYear(emptyList(), "p1", 2026).busiestMonth)
    }
}
