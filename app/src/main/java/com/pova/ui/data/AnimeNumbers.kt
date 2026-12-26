package com.pova.ui.data

/** Every anime website has its own numbers. This public list translates between them. Answers stay for a week. */
class AnimeNumbers(private val base: String = "https://arm.haglund.dev/api/v2") {
    /** The number at [want]. Zero when there is none, null when the list could not be asked. */
    suspend fun bySite(site: String, id: String, want: String): Int? {
        if (longName(site) == want) return id.toIntOrNull() ?: 0
        val raw = Online.text("$base/ids?source=${longName(site)}&id=$id&include=$want", keep = WEEK) ?: return null
        return runCatching { org.json.JSONObject(raw).optInt(want) }.getOrDefault(0)
    }

    /**
     * For one season, or for the whole title when [season] is null. One season can be spread over several numbers there:
     * then nobody can say which one is meant, and it is zero.
     */
    suspend fun byImdb(imdb: String, season: Int?, want: String): Int? {
        val raw = Online.text("$base/imdb?id=$imdb&include=$want,thetvdb-season", keep = WEEK) ?: return null
        return runCatching { org.json.JSONArray(raw) }.getOrNull().objects()
            .filter { it.optInt(want) > 0 && (season == null || it.optInt("thetvdb-season", -1) == season) }
            .singleOrNull()?.optInt(want) ?: 0
    }

    /** Where a title begins: its film, or the first season. For a list of what to watch that is the one to add. */
    suspend fun firstByImdb(imdb: String, isFilm: Boolean, want: String): Int? {
        val raw = Online.text("$base/imdb?id=$imdb&include=$want,thetvdb-season,media", keep = WEEK) ?: return null
        val rows = runCatching { org.json.JSONArray(raw) }.getOrNull().objects().filter { it.optInt(want) > 0 }
        val kinds = if (isFilm) listOf("MOVIE") else listOf("TV", "ONA")
        return rows.minWithOrNull(
            compareBy(
                // Extras are season 0. Some titles are counted without seasons.
                { row -> if (isFilm) 0 else row.optInt("thetvdb-season", -1).let { if (it > 0) it else if (it < 0) 1_000 else 2_000 } },
                { row -> kinds.indexOf(row.optString("media").uppercase()).let { if (it < 0) kinds.size else it } },
                { row -> row.optInt(want) },
            ),
        )?.optInt(want) ?: 0
    }

    private fun longName(site: String) = if (site == "mal") "myanimelist" else site

    companion object {
        private const val WEEK = 7 * Online.DAY
        const val MAL = "myanimelist"
        const val ANILIST = "anilist"
        /** As anime add-ons write a title or an episode: kitsu:11134 or kitsu:11134:5. */
        internal val own = Regex("(kitsu|mal|anilist|anidb):(\\d{1,9})(?::(\\d{1,5}))?")
    }
}

/** Whether it is worth asking an anime website about this title at all. */
internal val CatalogItem.mayBeAnime: Boolean
    get() = type.lowercase() == "anime" || AnimeNumbers.own.matches(id) || genres.any { it.lowercase() in setOf("animation", "anime") }
