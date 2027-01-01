package com.pova.ui.data

import kotlinx.coroutines.CancellationException
import okhttp3.MediaType.Companion.toMediaType
import kotlinx.coroutines.sync.withLock
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

/** [season] is null where the title itself is one season, as with the numbers of anime add-ons. */
internal data class Broadcast(val episode: Int, val at: Long, val season: Int? = null)
internal fun broadcast(data: JSONObject, id: Int, now: Long): Broadcast? {
    val media = data.optJSONObject("data")?.optJSONObject("Media") ?: return null
    if (media.optInt("id") != id || media.optString("status") !in setOf("RELEASING","NOT_YET_RELEASED")) return null
    val next = media.optJSONObject("nextAiringEpisode") ?: return null
    return Broadcast(next.optInt("episode"), next.optLong("airingAt") * 1000L)
        .takeIf { it.episode > 0 && it.at > now }
}

/**
 * The next broadcast of a show whose [rows] are its seasons and parts at AniList. Those parts count from one, so what the
 * parts of the same season before it had is added. Nothing when that is not known for sure.
 */
internal fun broadcast(data: JSONObject, rows: List<AnimeRow>, now: Long): Broadcast? {
    val found = data.optJSONObject("data")?.optJSONObject("Page")?.optJSONArray("media").objects().associateBy { it.optInt("id") }
    fun started(media: JSONObject): Int? = media.optJSONObject("startDate")?.let { day ->
        day.optInt("year").takeIf { it > 0 }?.let { it * 10_000 + day.optInt("month") * 100 + day.optInt("day") }
    }
    return rows.mapNotNull { row ->
        val media = found[row.id] ?: return@mapNotNull null
        val next = broadcast(JSONObject().put("data", JSONObject().put("Media", media)), row.id, now) ?: return@mapNotNull null
        val others = rows.filter { it.season == row.season && it.id != row.id }.map { found[it.id] ?: return@mapNotNull null }
            .filter { it.optString("format") in setOf("TV", "ONA", "TV_SHORT") }
        val from = started(media)
        if (others.isNotEmpty() && from == null) return@mapNotNull null
        val before = others.filter { (started(it) ?: return@mapNotNull null) < from!! }.sumOf { it.optInt("episodes").takeIf { n -> n > 0 } ?: return@mapNotNull null }
        next.copy(episode = next.episode + before, season = row.season)
    }.minByOrNull { it.at }
}

internal object OptionalMedia {
    const val KEY = "fanart_project_key"
    private val cache = android.util.LruCache<String, Pair<Long, JSONObject>>(80)
    /** Two places that ask the same thing at the same moment send one question. */
    private val turns = List(16) { kotlinx.coroutines.sync.Mutex() }
    private suspend fun get(id: String, ttl: Long, request: Request): JSONObject? = turns[Math.floorMod(id.hashCode(), turns.size)].withLock {
        ask(id, ttl, request)
    }
    private suspend fun ask(id: String, ttl: Long, request: Request): JSONObject? {
        val now = android.os.SystemClock.elapsedRealtime()
        cache.get(id)?.let { if (now < it.first) return it.second }
        return try {
            val data = JSONObject(Online.omdb(request) ?: return null)
            cache.put(id, (now + ttl) to data)
            data
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { null }
    }

    /** Whether the lists can know this title. "Animation" alone says little: only a number in the anime list makes it one. */
    fun canAir(item: CatalogItem) = item.isShow && item.mayBeAnime

    /** The next confirmed broadcast. Both the page of a title and the calendar ask here, and share the answer for a while. */
    suspend fun airing(item: CatalogItem): Broadcast? {
        if (!canAir(item)) return null
        val own = AnimeNumbers.own.matchEntire(item.id)?.destructured
        val now = System.currentTimeMillis()
        if (own != null) {
            val id = AnimeNumbers(numbersAt).bySite(own.component1(), own.component2(), AnimeNumbers.ANILIST)?.takeIf { it > 0 } ?: return null
            return broadcast(ask("anime:$id", "Media(id: $id, type: ANIME) { $FIELDS }") ?: return null, id, now)
        }
        val rows = AnimeNumbers(numbersAt).seasons(item)?.filter { it.season > 0 }.orEmpty()
        // Only the last seasons can still be running. A long show has dozens of rows.
        val last = rows.groupBy { it.season }.toSortedMap().entries.toList().takeLast(2).flatMap { it.value }.take(50)
        if (last.isEmpty()) return null
        val ids = last.map { it.id }.sorted().joinToString(",")
        return broadcast(ask("anime:$ids", "Page(perPage: 50) { media(id_in: [$ids], type: ANIME) { $FIELDS } }") ?: return null, last, now)
    }

    private suspend fun ask(name: String, query: String) = get(
        name, 15 * 60000L,
        Request.Builder().url(aniList).post(JSONObject().put("query", "{ $query }").toString().toRequestBody("application/json".toMediaType())).build(),
    )

    private const val FIELDS = "id status format episodes startDate { year month day } nextAiringEpisode { airingAt episode }"
    @androidx.annotation.VisibleForTesting internal var aniList = "https://graphql.anilist.co"
    @androidx.annotation.VisibleForTesting internal var numbersAt = AnimeNumbers.HOME

    fun request(path: String, key: String) = Request.Builder()
        .url("https://webservice.fanart.tv/v3/$path").header("api-key", key).build()

    /**
     * TMDB first. Fanart.tv is asked only for what TMDB does not have, and has little time for it:
     * what is there already never waits long, and is never lost, because of a slow second website.
     */
    suspend fun art(item: CatalogItem, token: String, key: String, language: String): TitleArt {
        if (item.isLive) return TitleArt()
        val tmdb = Tmdb(token)
        val base = kotlinx.coroutines.withTimeoutOrNull(TMDB_MS) { tmdb.art(item, language) } ?: TitleArt()
        if (key.isBlank() || base.wide != null && base.logos.isNotEmpty()) return base
        return try {
            kotlinx.coroutines.withTimeoutOrNull(FANART_MS) { fanart(item, tmdb, key)?.let { withFanart(base, it, language) } } ?: base
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { base }
    }

    private suspend fun fanart(item: CatalogItem, tmdb: Tmdb, key: String): JSONObject? {
        val path = if (item.isSeries) {
            val number = item.id.removePrefix("tvdb:").takeIf { item.id.startsWith("tvdb:") }?.toLongOrNull() ?: tmdb.tvdb(item) ?: return null
            "tv/$number"
        } else {
            val id = (item.imdbKey ?: item.id).takeIf { it.matches(Regex("tt[0-9]+")) }
                ?: item.id.takeIf { it.startsWith("tmdb:") }?.substringAfter(":")?.toLongOrNull() ?: return null
            "movies/$id"
        }
        return get(path, 86400000L, request(path, key))
    }

    private const val TMDB_MS = 5_000L
    private const val FANART_MS = 2_500L
}

internal fun withFanart(base: TitleArt, data: JSONObject, language: String): TitleArt {
    fun pictures(vararg fields: String) = fields.flatMap { data.optJSONArray(it).objects() }
        .sortedBy { if (it.optString("lang") == (if (language == "Text-free") "00" else "en")) 0 else 1 }
        .map { it.optString("url").replace("http://", "https://") }
        .filter { it.startsWith("https://assets.fanart.tv/") }
    val logos = pictures("hdmovielogo", "hdtvlogo", "movielogo", "clearlogo")
    return TitleArt(base.wide ?: pictures("moviebackground", "showbackground").firstOrNull(),
        (base.logos + logos.take(4)).distinct(), base.tall)
}
