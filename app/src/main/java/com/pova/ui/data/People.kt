package com.pova.ui.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

/** Someone from the cast and what else they are in. */
data class PersonPage(val name: String, val photoUrl: String?, val about: String, val titles: List<CatalogItem>)

/** Looks people up at TMDB, with the token the user entered in Sources & Catalogs. */
class People(private val token: String, private val base: String = "https://api.themoviedb.org/3") {
    private suspend fun get(path: String, vararg query: Pair<String, String>): JSONObject {
        val url = "$base/$path".toHttpUrl().newBuilder().apply { query.forEach { (k, v) -> addQueryParameter(k, v) } }.build()
        return runInterruptible(Dispatchers.IO) {
            http.newCall(Request.Builder().url(url).header("Authorization", "Bearer $token").build()).execute().use {
                check(it.isSuccessful) { "HTTP ${it.code}" }
                JSONObject(it.body?.string().orEmpty())
            }
        }
    }

    /** Null when TMDB does not know the name. */
    suspend fun find(name: String): PersonPage? = coroutineScope {
        val people = get("search/person", "query" to name, "include_adult" to "false").optJSONArray("results") ?: return@coroutineScope null
        val found = (0 until people.length()).mapNotNull(people::optJSONObject)
            .let { all -> all.firstOrNull { it.optString("name").equals(name, true) } ?: all.firstOrNull() } ?: return@coroutineScope null
        val person = get("person/${found.getLong("id")}", "append_to_response" to "combined_credits")
        val roles = person.optJSONObject("combined_credits")?.optJSONArray("cast")
        val known = (0 until (roles?.length() ?: 0)).mapNotNull { roles?.optJSONObject(it) }
            // Talk shows and award nights are not what anyone is looking for here.
            .filter { role -> role.optJSONArray("genre_ids")?.let { g -> (0 until g.length()).none { g.optInt(it) in setOf(10767, 10763) } } ?: true }
            .filter { it.optString("poster_path").startsWith("/") }
            .distinctBy { it.optString("media_type") to it.optLong("id") }
            .sortedByDescending { it.optDouble("popularity", 0.0) * (1 + it.optInt("vote_count").coerceAtMost(5_000) / 500.0) }
            .take(MOST)
        val permits = Semaphore(6)
        val titles = known.map { role -> async { permits.withPermit { toItem(role) } } }.awaitAll().filterNotNull()
        PersonPage(
            person.optString("name", name), image(person.optString("profile_path"), "w342"),
            person.optString("biography").trim(), titles.distinctBy { it.type to it.id },
        )
    }

    private suspend fun toItem(role: JSONObject): CatalogItem? {
        val series = role.optString("media_type") == "tv"
        val title = role.optString(if (series) "name" else "title").ifBlank { return null }
        val id = role.getLong("id")
        // Add-ons know titles by their IMDb number.
        val imdb = try {
            get("${if (series) "tv" else "movie"}/$id/external_ids").optString("imdb_id").takeIf { it.matches(Regex("tt[0-9]+")) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        } ?: return null
        val vote = role.optDouble("vote_average", 0.0)
        return CatalogItem(
            id = imdb, type = if (series) "series" else "movie", title = title,
            posterUrl = image(role.optString("poster_path"), "w500"), backgroundUrl = image(role.optString("backdrop_path"), "w1280"),
            description = role.optString("overview"), year = role.optString(if (series) "first_air_date" else "release_date").take(4),
            rating = if (vote > 0) String.format(Locale.US, "%.1f", vote) else "",
            genres = role.optJSONArray("genre_ids")?.let { g -> (0 until g.length()).mapNotNull { genreNames[g.optInt(it)] } }.orEmpty(),
            addonName = "TMDB", addonBaseUrl = "https://api.themoviedb.org/3", imdbKey = imdb,
        )
    }

    private fun image(path: String, size: String) = path.takeIf { it.startsWith("/") }?.let { "https://image.tmdb.org/t/p/$size$it" }

    private companion object {
        const val MOST = 30
        val http by lazy { OkHttpClient.Builder().dns(TmdbDns.shared).callTimeout(12, TimeUnit.SECONDS).build() }
        val genreNames = mapOf(
            28 to "Action", 12 to "Adventure", 16 to "Animation", 35 to "Comedy", 80 to "Crime", 99 to "Documentary", 18 to "Drama",
            10751 to "Family", 14 to "Fantasy", 36 to "History", 27 to "Horror", 10402 to "Music", 9648 to "Mystery", 10749 to "Romance",
            878 to "Sci-Fi", 53 to "Thriller", 10752 to "War", 37 to "Western", 10759 to "Action", 10762 to "Kids", 10764 to "Reality", 10765 to "Sci-Fi",
        )
    }
}
