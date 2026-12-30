package com.pova.ui.data

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class TmdbFiltersTest {
    private val rules = TmdbFilters(setOf("te", "en"), setOf(28, 53), setOf(27), 2015, 2026, 7.0, 1000, true)
    private fun movie() = JSONObject("""{"original_language":"te","genre_ids":[53],"release_date":"2015-01-01","vote_average":7.0,"vote_count":1000}""")

    @Test fun defaultKeepsUnratedTitlesAndOriginalRequests() {
        val path = "discover/movie?sort_by=popularity.desc"
        assertTrue(TmdbFilters.none.matches(JSONObject(), false))
        assertEquals(path, TmdbFilters.none.query(path, false))
        assertFalse(TmdbFilters.decode("").active)
        assertFalse(TmdbFilters.decode("not json").active)
    }

    @Test fun roundTripAndReset() {
        assertEquals(rules, TmdbFilters.decode(rules.encode()))
        assertEquals(TmdbFilters.none, TmdbFilters.decode(TmdbFilters.none.encode()))
    }

    @Test fun includesEitherLanguageAndEitherGenreButExclusionWins() {
        assertTrue(rules.matches(movie(), false))
        assertTrue(rules.matches(movie().put("original_language", "en").put("genre_ids", org.json.JSONArray("[28]")), false))
        assertFalse(rules.matches(movie().put("original_language", "fr"), false))
        assertFalse(rules.matches(movie().put("genre_ids", org.json.JSONArray("[18]")), false))
        assertFalse(rules.matches(movie().put("genre_ids", org.json.JSONArray("[28,27]")), false))
    }

    @Test fun datesAndRatingThresholdsAreInclusive() {
        assertTrue(rules.matches(movie().put("release_date", "2026-12-31"), false))
        assertFalse(rules.matches(movie().put("release_date", "2027-01-01"), false))
        assertFalse(rules.matches(movie().put("release_date", ""), false))
        assertFalse(rules.matches(movie().put("vote_count", 999), false))
        assertFalse(rules.matches(movie().put("vote_average", 6.99), false))
    }

    @Test fun tvUsesFirstAirDateAndCombinedGenre() {
        val show = movie().put("genre_ids", org.json.JSONArray("[10759]"))
        assertFalse(rules.matches(show, true))
        assertTrue(rules.matches(show.put("first_air_date", "2020-02-01"), true))
        val url = rules.query("discover/tv?sort_by=first_air_date.desc", true)
        assertTrue(url.contains("first_air_date.gte=2015-01-01"))
        assertTrue(url.contains("first_air_date.lte=2026-12-31"))
        assertTrue(url.contains("10759"))
        assertFalse(url.contains("with_original_language"))
    }

    @Test fun keepsExistingStricterFeedThresholdsWithoutDuplicates() {
        val path = "discover/movie?vote_count.gte=120&vote_average.gte=7.6&vote_count.lte=1200"
        val query = rules.copy(languages = setOf("te")).query(path, false)
        assertTrue(query.contains("vote_average.gte=7.6"))
        assertTrue(query.contains("vote_count.gte=1000"))
        assertTrue(query.contains("vote_count.lte=1200"))
        assertEquals(1, query.split("vote_count.gte=").size - 1)
        assertTrue(query.contains("with_original_language=te"))
        assertTrue(query.contains("primary_release_date.gte=2015-01-01"))
        assertEquals("tv/airing_today?page=1", rules.query("tv/airing_today?page=1", true))
    }

    @Test fun watchedMatchesEitherIdOnlyForTheRightTypeAndProfile() {
        val watched = listOf("movie:tt1", "series:tmdb:2")
        val selection = TmdbSelection(rules, watched)
        assertTrue(selection.hidden(false, 1, "tt1"))
        assertFalse(selection.hidden(true, 1, "tt1"))
        assertTrue(selection.hidden(true, 2, null))
        assertFalse(TmdbSelection(rules, emptyList()).hidden(false, 1, "tt1"))
        assertFalse(TmdbSelection(TmdbFilters.none, watched).hidden(false, 1, "tt1"))
    }
}
