package com.pova.ui.data

import androidx.media3.common.PlaybackException
import com.pova.ui.player.*
import com.pova.ui.screens.pagePictures
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class Release106Test {
    @get:Rule val temp = TemporaryFolder()
    private val sample = """{"Response":"True","imdbID":"tt7","Rated":"PG-13","Awards":"Won 1 Oscar.","imdbRating":"7.6","Metascore":"81","Ratings":[{"Source":"Rotten Tomatoes","Value":"96%"}]}"""
    private val film = CatalogItem("tt7", "movie", "Quiet", null, "https://addon/image", description = "", year = "", rating = "", genres = emptyList(), addonName = "A", addonBaseUrl = "a")

    @Test fun fallbackOnlyFillsGaps() {
        val facts = Omdb.parse(JSONObject(sample), "tt7")!!
        assertEquals("PG-13", facts.fill(film, "").certification)
        assertEquals("Won 1 Oscar.", facts.fill(film, "").awards)
        assertEquals("", facts.fill(film, "TV-14").certification)
        val known = film.copy(awards = "Other", certification = "R")
        assertEquals(known, facts.fill(known, ""))
        val scores = facts.scores(MdbListRatings(imdb = "8.8"), false)
        assertEquals("8.8", scores.imdb)
        assertEquals("96%", scores.tomatoes)
        assertEquals("81", scores.metacritic)
        assertNull(facts.scores(null, true).imdb)
    }

    @Test fun missingInvalidAndUnrelatedMetadataAreIgnored() {
        assertNull(Omdb.parse(JSONObject(sample), "tt8"))
        assertNull(Omdb.parse(JSONObject(sample).put("Response", false), "tt7"))
        assertNull(Omdb.parse(JSONObject(sample).put("Awards", "N/A"), "tt7")!!.awards)
    }

    @Test fun sevenDayCacheAndOfflineBehavior() = runBlocking {
        var calls = 0
        suspend fun lookup(online: Boolean) = Omdb.lookup(temp.root, "private", "tt7", online) { calls++; sample }
        assertNull(lookup(false))
        val first = lookup(true)
        assertNotNull(first)
        assertEquals(first, lookup(false))
        assertEquals(first, lookup(true))
        assertEquals(1, calls)
        val file = temp.root.resolve("omdb/tt7.json")
        assertFalse(file.readText().contains("private"))
        assertTrue(file.setLastModified(System.currentTimeMillis() - Omdb.WEEK - 1))
        assertNull(lookup(false))
        assertEquals(first, lookup(true))
        assertEquals(2, calls)
    }

    @Test fun disabledAndInvalidIdsNeverFetch() = runBlocking {
        assertNull(Omdb.lookup(temp.root, "", "tt7", true) { error("disabled") })
        assertNull(Omdb.lookup(temp.root, "private", "bad", true) { error("bad ID") })
    }

    @Test fun orientationFirstAndFallbackOrder() {
        val art = TitleArt("wide", emptyList(), "tall")
        val meta = "https://images.metahub.space/background/large/tt7/img"
        assertEquals(listOf("wide", "tall", film.backgroundUrl, meta), film.pagePictures(art))
        assertEquals(listOf("tall", "wide", film.backgroundUrl, meta), film.pagePictures(art, true))
        assertEquals(listOf(meta), film.copy(backgroundUrl = meta.replace("large", "medium")).pagePictures(null))
    }

    @Test fun failedSourceCanRecover() {
        val failures = FailedSources()
        failures.record("one", PlaybackException("Timeout", null, PlaybackException.ERROR_CODE_TIMEOUT))
        assertEquals("Timed out", failures["one"])
        assertNull(failures["two"])
        failures.playing("one")
        assertNull(failures["one"])
    }

    @Test fun dominantAxisAndSeekBounds() {
        assertNull(swipeAxis(5f, 5f))
        assertEquals(SwipeAxis.HORIZONTAL, swipeAxis(-8f, 1f))
        assertEquals(SwipeAxis.VERTICAL, swipeAxis(1f, -8f))
        assertEquals(60_000L, swipeTarget(0L, 100f, 200, 240_000L))
        assertEquals(0L, swipeTarget(500L, -100f, 200, 90_000L))
        assertEquals(90_000L, swipeTarget(85_000L, 100f, 200, 90_000L))
    }

    @Test fun advisorySkipsLiveEmptyAndRepeatedTags() {
        assertTrue(advisoryLines("TV-MA", listOf("Drama"), true).isEmpty())
        assertTrue(advisoryLines("N/A", listOf(""), false).isEmpty())
        assertEquals(listOf("RATED PG-13", "Violence · Language · Smoking"),
            advisoryLines("pg-13", listOf("Violence", "violence", "Language", "Smoking", "Gore"), false))
    }
}
