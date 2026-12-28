package com.pova.ui.data

import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/** A list somebody made at MDBList, shown as a row on Home. */
data class ListRow(val id: Long, val name: String, val by: String, val size: Int = 0) {
    val key get() = "mdblist:$id"
}

/** The scores of several websites for one title. */
data class MdbListRatings(
    val imdb: String? = null,
    val tomatoes: String? = null,
    val popcorn: String? = null,
    val metacritic: String? = null,
    val letterboxd: String? = null,
    val tmdb: String? = null,
    val trakt: String? = null,
    val avgScore: String? = null,
    val releasedDigital: String? = null,
)

/** Asks MDBList with the user's own key. A free key allows 1,000 questions a day, so answers are kept long. */
class MdbList(private val key: String, private val base: String = address) {
    private fun url(path: String, vararg query: Pair<String, String>) =
        "$base/$path?" + (query.toList() + ("apikey" to key.trim())).joinToString("&") { (name, value) -> "$name=${URLEncoder.encode(value, "UTF-8")}" }

    /** An address from the website, or words to look for. Null when there was no answer. */
    suspend fun find(text: String): List<ListRow>? {
        val words = text.trim()
        val address = ADDRESS.find(words)
        val raw = when {
            address != null -> Online.text(url("lists/${segment(address.groupValues[1])}/${segment(address.groupValues[2])}"), keep = Online.HOUR)
            words.isBlank() -> Online.text(url("lists/top"), keep = Online.DAY)
            else -> Online.text(url("lists/search", "query" to words), keep = Online.HOUR)
        } ?: return null
        val found = runCatching { if (raw.trimStart().startsWith("[")) JSONArray(raw).objects() else listOf(JSONObject(raw)) }.getOrDefault(emptyList())
        return found.filter { it.optLong("id") != 0L && !it.optBoolean("private") }
            .map { ListRow(it.optLong("id"), it.optString("name").trim(), it.optString("user_name", address?.groupValues?.get(1).orEmpty()), it.optInt("items")) }
            .filter { it.name.isNotEmpty() }.take(30)
    }

    /** Null when there was no answer, so that the saved titles stay. */
    suspend fun titles(list: ListRow): List<CatalogItem>? {
        val raw = Online.text(url("lists/${list.id}/items", "limit" to "$MOST"), keep = Online.HOUR) ?: return null
        val found = runCatching {
            if (raw.trimStart().startsWith("[")) JSONArray(raw).objects()
            else JSONObject(raw).let { it.optJSONArray("movies").objects() + it.optJSONArray("shows").objects() }
        }.getOrNull() ?: return null
        return found.sortedBy { it.optInt("rank", Int.MAX_VALUE) }.mapNotNull { item ->
            val imdb = item.optString("imdb_id").takeIf { it.matches(Regex("tt[0-9]+")) } ?: return@mapNotNull null
            CatalogItem(
                id = imdb, type = if (item.optString("mediatype") == "show") "series" else "movie", title = item.optString("title").ifBlank { return@mapNotNull null },
                posterUrl = "https://images.metahub.space/poster/medium/$imdb/img", backgroundUrl = "https://images.metahub.space/background/medium/$imdb/img",
                description = "", year = item.optInt("release_year").takeIf { it > 0 }?.toString().orEmpty(), rating = "", genres = emptyList(),
                addonName = "MDBList", addonBaseUrl = "", imdbKey = imdb,
            )
        }.distinctBy { it.type to it.id }.take(MOST)
    }

    suspend fun ratings(imdb: String, series: Boolean): MdbListRatings? {
        if (key.isBlank() || !imdb.matches(Regex("tt[0-9]+"))) return null
        val page = Online.json(url("imdb/${if (series) "show" else "movie"}/$imdb"), keep = 3 * Online.DAY) ?: return null
        val scores = page.optJSONArray("ratings").objects().associate { it.optString("source").lowercase() to it.optDouble("value", 0.0) }.filterValues { it > 0 }
        fun tenth(source: String) = scores[source]?.let { String.format(java.util.Locale.US, "%.1f", it) }
        fun whole(source: String, mark: String = "%") = scores[source]?.let { "${it.toInt()}$mark" }
        return MdbListRatings(
            tenth("imdb"), whole("tomatoes"), whole("popcorn") ?: whole("tomatoesaudience"), whole("metacritic", ""), tenth("letterboxd"), whole("tmdb"), whole("trakt"),
            page.optInt("score_average", page.optInt("score", 0)).takeIf { it > 0 }?.toString(),
            page.optString("released_digital").trim().takeIf { it.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")) }?.take(7),
        )
    }

    private fun segment(text: String) = URLEncoder.encode(text, "UTF-8")

    companion object {
        /** So that a mistake cannot use up the daily limit. */
        const val MOST_LISTS = 10
        /** Tests put their own server here. */
        internal var address = "https://api.mdblist.com"
        private const val MOST = 60
        private val ADDRESS = Regex("""(?i)mdblist\.com/lists/([^/\s?#]+)/([^/\s?#]+)""")

        fun read(saved: String): List<ListRow> = runCatching {
            JSONArray(saved).objects().map { ListRow(it.getLong("id"), it.getString("name"), it.optString("by"), it.optInt("size")) }
        }.getOrDefault(emptyList())

        fun write(rows: List<ListRow>): String =
            JSONArray(rows.map { JSONObject().put("id", it.id).put("name", it.name).put("by", it.by).put("size", it.size) }).toString()
    }
}
