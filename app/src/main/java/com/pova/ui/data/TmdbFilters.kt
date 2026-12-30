package com.pova.ui.data

import org.json.JSONObject

/** Shared by TMDB Hero and streaming recommendations, never the Daily Top 10. */
internal data class TmdbFilters(
    val languages: Set<String> = emptySet(),
    val include: Set<Int> = emptySet(),
    val exclude: Set<Int> = emptySet(),
    val from: Int = 0,
    val until: Int = 0,
    val rating: Double = 0.0,
    val votes: Int = 0,
    val hideWatched: Boolean = false,
) {
    val active get() = this != none

    fun encode() = JSONObject().apply {
        put("languages", languages.sorted().joinToString(","))
        put("include", include.sorted().joinToString(","))
        put("exclude", exclude.sorted().joinToString(","))
        put("from", from); put("until", until); put("rating", rating)
        put("votes", votes); put("hideWatched", hideWatched)
    }.toString()

    /** TMDB groups action and adventure, and science fiction and fantasy, on TV. */
    private fun genres(ids: Set<Int>, series: Boolean) = if (!series) ids else ids.mapTo(linkedSetOf()) {
        when (it) {
            28, 12 -> 10759
            878, 14 -> 10765
            10752 -> 10768
            else -> it
        }
    }

    fun matches(obj: JSONObject, series: Boolean): Boolean {
        if (languages.isNotEmpty() && obj.optString("original_language") !in languages) return false
        if (from > 0 || until > 0) {
            val year = obj.optString(if (series) "first_air_date" else "release_date").take(4).toIntOrNull() ?: return false
            if (year < from || (until > 0 && year > until)) return false
        }
        if (rating > 0 && obj.optDouble("vote_average", -1.0) < rating) return false
        if (votes > 0 && obj.optInt("vote_count", -1) < votes) return false
        if (include.isEmpty() && exclude.isEmpty()) return true
        val ids = obj.optJSONArray("genre_ids") ?: return include.isEmpty()
        val wanted = genres(include, series)
        val blocked = genres(exclude, series)
        var match = wanted.isEmpty()
        for (i in 0 until ids.length()) {
            val id = ids.optInt(i)
            if (id in blocked) return false
            if (id in wanted) match = true
        }
        return match
    }

    /** Keep the feed's existing constraints. Other endpoints are filtered on their original page. */
    fun query(path: String, series: Boolean): String {
        if (!active || !path.startsWith("discover/")) return path
        val fields = path.substringAfter('?').split('&').associateTo(linkedMapOf()) {
            it.substringBefore('=') to it.substringAfter('=')
        }
        if (languages.size == 1) fields["with_original_language"] = languages.first()
        if (include.isNotEmpty()) fields["with_genres"] = genres(include, series).sorted().joinToString("|")
        if (exclude.isNotEmpty()) fields["without_genres"] = genres(exclude, series).sorted().joinToString(",")
        val date = if (series) "first_air_date" else "primary_release_date"
        if (from > 0) fields["$date.gte"] = "$from-01-01"
        if (until > 0) fields["$date.lte"] = "$until-12-31"
        if (rating > (fields["vote_average.gte"]?.toDoubleOrNull() ?: 0.0)) fields["vote_average.gte"] = rating.toString()
        if (votes > (fields["vote_count.gte"]?.toIntOrNull() ?: 0)) fields["vote_count.gte"] = votes.toString()
        return path.substringBefore('?') + "?" + fields.entries.joinToString("&") { it.key + "=" + it.value }
    }

    companion object {
        val none = TmdbFilters()
        const val key = "tmdb_content_filters"
        fun decode(raw: String): TmdbFilters {
            if (raw.isBlank()) return none
            return runCatching {
                val json = JSONObject(raw)
                fun ids(name: String) = json.optString(name).split(',').mapNotNull { it.toIntOrNull() }.toSet()
                val excluded = ids("exclude")
                val from = json.optInt("from").coerceIn(0, 9999)
                val until = json.optInt("until").coerceIn(0, 9999)
                require(until == 0 || from <= until)
                TmdbFilters(
                    json.optString("languages").split(',').filter { it.matches(Regex("[a-z]{2}")) }.toSet(),
                    ids("include") - excluded, excluded, from, until,
                    json.optDouble("rating", 0.0).coerceIn(0.0, 10.0),
                    json.optInt("votes").coerceAtLeast(0), json.optBoolean("hideWatched"),
                )
            }.getOrDefault(none)
        }
    }
}

internal class TmdbSelection(val filters: TmdbFilters, watched: List<String>) {
    private val seen = if (filters.hideWatched) watched.toHashSet() else emptySet()
    fun hidden(series: Boolean, tmdb: Int, imdb: String?): Boolean {
        if (seen.isEmpty()) return false
        val type = if (series) "series" else "movie"
        return "$type:tmdb:$tmdb" in seen || (imdb != null && "$type:$imdb" in seen)
    }
    val needsIds get() = seen.isNotEmpty()
    companion object { val all = TmdbSelection(TmdbFilters.none, emptyList()) }
}
