package com.pova.ui.data

import kotlinx.coroutines.CancellationException
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

internal data class Broadcast(val episode: Int, val at: Long)
internal fun broadcast(data: JSONObject, id: Int, now: Long): Broadcast? {
    val media = data.optJSONObject("data")?.optJSONObject("Media") ?: return null
    if (media.optInt("id") != id || media.optString("status") !in setOf("RELEASING","NOT_YET_RELEASED")) return null
    val next = media.optJSONObject("nextAiringEpisode") ?: return null
    return Broadcast(next.optInt("episode"), next.optLong("airingAt") * 1000L)
        .takeIf { it.episode > 0 && it.at > now }
}

internal object OptionalMedia {
    const val KEY = "fanart_project_key"
    private val cache = android.util.LruCache<String, Pair<Long, JSONObject>>(80)
    private suspend fun get(id: String, ttl: Long, request: Request): JSONObject? {
        val now = android.os.SystemClock.elapsedRealtime()
        cache.get(id)?.let { if (now < it.first) return it.second }
        return try {
            val data = JSONObject(Online.omdb(request) ?: return null)
            cache.put(id, (now + ttl) to data)
            data
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { null }
    }

    suspend fun airing(item: CatalogItem, season: Int): Broadcast? {
        val own = AnimeNumbers.own.matchEntire(item.id)?.destructured
        val numbers = AnimeNumbers()
        val id = when {
            own != null -> numbers.bySite(own.component1(), own.component2(), AnimeNumbers.ANILIST)
            item.type == "anime" || item.genres.any { it.equals("anime", true) } -> {
                val imdb = (item.imdbKey ?: item.id).takeIf { it.matches(Regex("tt[0-9]+")) } ?: return null
                numbers.byImdb(imdb, season.takeIf { it > 0 } ?: return null, AnimeNumbers.ANILIST)
            }
            else -> null
        }?.takeIf { it > 0 } ?: return null
        val query = "{ Media(id: $id, type: ANIME) { id status nextAiringEpisode { airingAt episode } } }"
        val request = Request.Builder().url("https://graphql.anilist.co")
            .post(JSONObject().put("query", query).toString().toRequestBody("application/json".toMediaType())).build()
        return broadcast(get("anime:$id", 15 * 60000L, request) ?: return null, id, System.currentTimeMillis())
    }

    fun request(path: String, key: String) = Request.Builder()
        .url("https://webservice.fanart.tv/v3/$path").header("api-key", key).build()

    suspend fun art(item: CatalogItem, token: String, key: String, language: String): TitleArt {
        if (item.isLive) return TitleArt()
        val tmdb = Tmdb(token)
        val base = tmdb.art(item, language)
        if (key.isBlank()) return base
        val path = if (item.isSeries) {
            val number = item.id.removePrefix("tvdb:").takeIf { item.id.startsWith("tvdb:") }?.toLongOrNull()
                ?: tmdb.tvdb(item) ?: return base
            "tv/$number"
        } else {
            val id = (item.imdbKey ?: item.id).takeIf { it.matches(Regex("tt[0-9]+")) }
                ?: item.id.takeIf { it.startsWith("tmdb:") }?.substringAfter(":")?.toLongOrNull() ?: return base
            "movies/$id"
        }
        return try {
            val response = get(path, 86400000L, request(path, key)) ?: return base
            withFanart(base, response, language)
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { base }
    }
}

internal fun withFanart(base: TitleArt, data: JSONObject, language: String): TitleArt {
    fun pictures(vararg fields: String) = fields.flatMap { data.optJSONArray(it).objects() }
        .sortedBy { if (it.optString("lang") == (if (language == "Text-free") "00" else "en")) 0 else 1 }
        .map { it.optString("url").replace("http://", "https://") }
        .filter { it.startsWith("https://assets.fanart.tv/") }
    val logos = pictures("hdmovielogo", "hdtvlogo", "movielogo", "clearlogo")
    return TitleArt(base.wide ?: pictures("moviebackground", "showbackground").firstOrNull(),
        (logos.take(4) + base.logos).distinct(), base.tall)
}
