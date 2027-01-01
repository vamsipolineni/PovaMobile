package com.pova.ui.data

/** Every anime website has its own numbers. This public list translates between them. Answers stay for a week. */
/** One entry at AniList, and the season it is part of. Zero is for extras and films. */
internal data class AnimeRow(val id: Int, val season: Int)

class AnimeNumbers(private val base: String = HOME) {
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

    /** Every season AniList has for a title, by whichever number the add-on uses for it. Null when nobody could be asked. */
    internal suspend fun seasons(item: CatalogItem): List<AnimeRow>? {
        val imdb = listOfNotNull(item.imdbKey, item.id).firstOrNull { it.matches(Regex("tt[0-9]+")) }
        val number = item.id.substringAfter(':').takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
        val path = when {
            imdb != null -> "imdb?id=$imdb"
            item.id.startsWith("tmdb:") && number != null -> "themoviedb?id=$number"
            item.id.startsWith("tvdb:") && number != null -> "thetvdb?id=$number"
            else -> return null
        }
        val raw = Online.text("$base/$path&include=$ANILIST,thetvdb-season", keep = WEEK) ?: return null
        return runCatching { org.json.JSONArray(raw) }.getOrNull().objects()
            .mapNotNull { row -> row.optInt(ANILIST).takeIf { it > 0 }?.let { AnimeRow(it, row.optInt("thetvdb-season", -1)) } }.distinctBy { it.id }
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
        internal const val HOME = "https://arm.haglund.dev/api/v2"
        const val MAL = "myanimelist"
        const val ANILIST = "anilist"
        /** As anime add-ons write a title or an episode: kitsu:11134 or kitsu:11134:5. */
        internal val own = Regex("(kitsu|mal|anilist|anidb):(\\d{1,9})(?::(\\d{1,5}))?")
    }
}

/** Whether it is worth asking an anime website about this title at all. */
internal val CatalogItem.mayBeAnime: Boolean
    get() = type.lowercase() == "anime" || AnimeNumbers.own.matches(id) || genres.any { it.lowercase() in setOf("animation", "anime") }
