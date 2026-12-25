package com.pova.ui.data

import com.pova.ui.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.time.Instant
import java.util.Locale
import java.util.concurrent.TimeUnit

/** What to type at trakt.tv/activate to link this device. */
data class TraktCode(val deviceCode: String, val userCode: String, val url: String, val intervalMs: Long, val lastsMs: Long)

sealed interface TraktAnswer {
    data object Linked : TraktAnswer
    data object Waiting : TraktAnswer
    data object TooFast : TraktAnswer
    data class Refused(val why: String) : TraktAnswer
}

class TraktError(val code: Int) : IOException("Trakt answered with $code")

/** One linked Trakt account: its keys, its login, and changes that still have to be sent. */
class TraktAccount(private val storage: PovaStorage, private val base: String = "https://api.trakt.tv") {
    /** Built into the app when the developer added one, otherwise the one entered in Settings. */
    val clientId: String get() = BuildConfig.TRAKT_ID.ifBlank { storage.getString(ID, "") }
    private val clientSecret: String get() = BuildConfig.TRAKT_SECRET.ifBlank { storage.getString(SECRET, "") }
    val hasKey: Boolean get() = clientId.isNotBlank() && clientSecret.isNotBlank()
    val isKeyBuiltIn: Boolean get() = BuildConfig.TRAKT_ID.isNotBlank() && BuildConfig.TRAKT_SECRET.isNotBlank()
    val isLinked: Boolean get() = storage.getString(ACCESS, "").isNotBlank()
    private val sending = Mutex()
    private val renewing = Mutex()

    fun saveKey(id: String, secret: String) {
        storage.saveString(ID, id.trim())
        storage.saveString(SECRET, secret.trim())
    }

    fun forget() = listOf(ACCESS, REFRESH, UNTIL, QUEUE).forEach { storage.saveString(it, "") }

    suspend fun requestCode(): TraktCode {
        val answer = JSONObject(send("POST", "oauth/device/code", JSONObject().put("client_id", clientId).toString(), null).body)
        return TraktCode(
            answer.getString("device_code"), answer.getString("user_code"), answer.optString("verification_url", "https://trakt.tv/activate"),
            answer.optLong("interval", 5L) * 1_000L, answer.optLong("expires_in", 600L) * 1_000L,
        )
    }

    /** Asks whether the code was typed in yet. */
    suspend fun check(code: TraktCode): TraktAnswer = try {
        val body = JSONObject().put("code", code.deviceCode).put("client_id", clientId).put("client_secret", clientSecret)
        keep(JSONObject(send("POST", "oauth/device/token", body.toString(), null).body))
        TraktAnswer.Linked
    } catch (e: TraktError) {
        when (e.code) {
            400 -> TraktAnswer.Waiting
            429 -> TraktAnswer.TooFast
            410 -> TraktAnswer.Refused("The code is no longer valid. Get a new one.")
            418 -> TraktAnswer.Refused("Trakt says the request was declined.")
            else -> TraktAnswer.Refused("Trakt did not accept the key. Check the ID and secret.")
        }
    }

    private fun keep(tokens: JSONObject) {
        storage.saveString(ACCESS, tokens.getString("access_token"))
        storage.saveString(REFRESH, tokens.optString("refresh_token"))
        storage.saveString(UNTIL, (System.currentTimeMillis() + tokens.optLong("expires_in", 86_400L) * 1_000L).toString())
    }

    private suspend fun token(renew: Boolean): String = renewing.withLock {
        val until = storage.getString(UNTIL, "0").toLongOrNull() ?: 0L
        if (!renew && System.currentTimeMillis() < until - 600_000L) return@withLock storage.getString(ACCESS, "")
        val body = JSONObject().put("refresh_token", storage.getString(REFRESH, "")).put("client_id", clientId)
            .put("client_secret", clientSecret).put("redirect_uri", "urn:ietf:wg:oauth:2.0:oob").put("grant_type", "refresh_token")
        keep(JSONObject(send("POST", "oauth/token", body.toString(), null).body))
        storage.getString(ACCESS, "")
    }

    private class Answer(val body: String, val pages: Int)

    private suspend fun send(method: String, path: String, body: String?, token: String?): Answer = runInterruptible(Dispatchers.IO) {
        val request = Request.Builder().url("$base/$path")
            .header("trakt-api-version", "2").header("trakt-api-key", clientId).header("User-Agent", "pova-android")
            .apply { token?.let { header("Authorization", "Bearer $it") } }
            .method(method, body?.toRequestBody("application/json".toMediaType())).build()
        http.newCall(request).execute().use {
            if (!it.isSuccessful) throw TraktError(it.code)
            Answer(it.body?.string().orEmpty(), it.header("X-Pagination-Page-Count")?.toIntOrNull() ?: 1)
        }
    }

    private suspend fun asMember(method: String, path: String, body: String?): Answer = try {
        send(method, path, body, token(renew = false))
    } catch (e: TraktError) {
        if (e.code != 401) throw e
        send(method, path, body, token(renew = true))
    }

    private suspend fun all(path: String): List<JSONObject> {
        val rows = mutableListOf<JSONObject>()
        var page = 1
        do {
            val answer = asMember("GET", "$path${if ('?' in path) "&" else "?"}page=$page&limit=500", null)
            val list = JSONArray(answer.body)
            for (i in 0 until list.length()) list.optJSONObject(i)?.let(rows::add)
        } while (page++ < answer.pages && page <= 20)
        return rows
    }

    suspend fun watchlist(): List<CatalogItem> = all("sync/watchlist?extended=full").mapNotNull(::traktItem)

    /** Keys such as "movie:tt1". */
    suspend fun watchedMovies(): List<String> =
        all("sync/watched/movies").mapNotNull { it.optJSONObject("movie")?.optJSONObject("ids")?.optString("imdb")?.takeIf { id -> id.startsWith("tt") } }.map { "movie:$it" }

    /** Remembers a change and sends it, now or when there is a connection again. True when nothing is left to send. */
    suspend fun push(path: String, body: JSONObject): Boolean {
        sending.withLock { saveQueue(queue() + JSONObject().put("path", path).put("body", body.toString())) }
        return flush()
    }

    suspend fun flush(): Boolean = sending.withLock {
        while (true) {
            val next = queue().firstOrNull() ?: return@withLock true
            try {
                asMember("POST", next.getString("path"), next.getString("body"))
            } catch (e: TraktError) {
                // Busy, or the login no longer works: keep it. Anything else will never be accepted.
                if (e.code in setOf(401, 403, 420, 429) || e.code >= 500) return@withLock false
            } catch (e: IOException) {
                return@withLock false
            }
            saveQueue(queue().drop(1))
        }
        @Suppress("UNREACHABLE_CODE") true
    }

    private fun queue(): List<JSONObject> = runCatching { JSONArray(storage.getString(QUEUE, "[]")).let { a -> List(a.length()) { a.getJSONObject(it) } } }.getOrDefault(emptyList())
    private fun saveQueue(list: List<JSONObject>) = storage.saveString(QUEUE, JSONArray(list.takeLast(500)).toString())

    /** Tells Trakt what is playing. A film that was finished offline is sent later. */
    suspend fun scrobble(item: CatalogItem, spot: EpisodeSpot?, percent: Float, playing: Boolean) {
        val about = playingBody(item, spot) ?: return
        val body = JSONObject(about.toString()).put("progress", String.format(Locale.US, "%.1f", percent.coerceIn(0f, 100f)).toDouble())
        try {
            asMember("POST", if (playing) "scrobble/start" else "scrobble/stop", body.toString())
        } catch (e: IOException) {
            val isSent = e is TraktError && e.code == 409
            if (!playing && percent >= 80f && !isSent) historyBody(item, spot)?.let { push("sync/history", it) }
        }
    }

    companion object {
        private const val ID = "trakt_id"
        private const val SECRET = "trakt_secret"
        private const val ACCESS = "trakt_access"
        private const val REFRESH = "trakt_refresh"
        private const val UNTIL = "trakt_until"
        private const val QUEUE = "trakt_queue"
        /** Never part of a backup file. */
        val secrets = setOf(ID, SECRET, ACCESS, REFRESH, UNTIL, QUEUE)
        private val http by lazy { OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS).build() }
    }
}

data class EpisodeSpot(val season: Int, val episode: Int)

private val episodeId = Regex("""tt\d+:(\d+):(\d+)""")

/** Season and episode as most add-ons write them: tt123:1:2. */
fun episodeSpot(videoId: String): EpisodeSpot? = episodeId.matchEntire(videoId)?.destructured?.let { (s, e) -> EpisodeSpot(s.toInt(), e.toInt()) }

val CatalogItem.imdbId: String? get() = (imdbKey ?: id).takeIf { it.matches(Regex("tt[0-9]+")) }

private fun ids(item: CatalogItem) = item.imdbId?.let { JSONObject().put("ids", JSONObject().put("imdb", it)) }
private val CatalogItem.isFilm get() = type.lowercase() in setOf("movie", "film")

internal fun playingBody(item: CatalogItem, spot: EpisodeSpot?): JSONObject? {
    val about = ids(item) ?: return null
    return when {
        item.isFilm -> JSONObject().put("movie", about)
        spot != null -> JSONObject().put("show", about).put("episode", JSONObject().put("season", spot.season).put("number", spot.episode))
        else -> null
    }
}

/** For the watchlist, and for marking a whole title as watched. */
internal fun listBody(items: List<CatalogItem>): JSONObject? {
    val films = items.filter { it.isFilm }.mapNotNull(::ids)
    val shows = items.filter { it.isShow }.mapNotNull(::ids)
    if (films.isEmpty() && shows.isEmpty()) return null
    return JSONObject().put("movies", JSONArray(films)).put("shows", JSONArray(shows))
}

internal fun historyBody(item: CatalogItem, spot: EpisodeSpot?, at: Instant = Instant.now()): JSONObject? {
    val about = ids(item) ?: return null
    if (item.isFilm) return JSONObject().put("movies", JSONArray().put(about.put("watched_at", at.toString())))
    if (spot == null) return null
    val episode = JSONObject().put("number", spot.episode).put("watched_at", at.toString())
    val season = JSONObject().put("number", spot.season).put("episodes", JSONArray().put(episode))
    return JSONObject().put("shows", JSONArray().put(about.put("seasons", JSONArray().put(season))))
}

internal fun traktItem(row: JSONObject): CatalogItem? {
    val isFilm = row.optString("type") == "movie"
    val about = row.optJSONObject(if (isFilm) "movie" else "show")?.takeIf { row.optString("type") in setOf("movie", "show") } ?: return null
    val id = about.optJSONObject("ids")?.optString("imdb")?.takeIf { it.matches(Regex("tt[0-9]+")) } ?: return null
    val genres = about.optJSONArray("genres")
    return CatalogItem(
        id = id, type = if (isFilm) "movie" else "series", title = about.optString("title").ifBlank { return null },
        posterUrl = "https://images.metahub.space/poster/medium/$id/img", backgroundUrl = "https://images.metahub.space/background/medium/$id/img",
        logoUrl = "https://images.metahub.space/logo/medium/$id/img", description = about.optString("overview"),
        year = about.optInt("year").takeIf { it > 0 }?.toString().orEmpty(),
        rating = about.optDouble("rating", 0.0).takeIf { it > 0 }?.let { String.format(Locale.US, "%.1f", it) }.orEmpty(),
        genres = List(genres?.length() ?: 0) { genres!!.optString(it).replace('-', ' ').replaceFirstChar(Char::uppercase) },
        addonName = "Trakt", addonBaseUrl = "", runtime = about.optInt("runtime").takeIf { it > 0 }?.let { "$it min" }.orEmpty(),
        certification = about.optString("certification"), imdbKey = id,
    )
}

/** What has to change so that Saved here and the watchlist there agree. */
data class ListMerge(val addHere: List<CatalogItem>, val removeHere: List<CatalogItem>, val addThere: List<CatalogItem>, val removeThere: List<CatalogItem>)

/** [known] is what both sides had after the last time: that tells a title removed on one side from one added on the other. */
fun mergeLists(here: List<CatalogItem>, there: List<CatalogItem>, known: Set<String>): ListMerge {
    val mine = here.filter { it.imdbId != null }
    val hereIds = mine.mapNotNull { it.imdbId }.toSet()
    val thereIds = there.mapNotNull { it.imdbId }.toSet()
    return ListMerge(
        addHere = there.filter { it.imdbId !in hereIds && it.imdbId !in known },
        removeHere = mine.filter { it.imdbId !in thereIds && it.imdbId in known },
        addThere = mine.filter { it.imdbId !in thereIds && it.imdbId !in known && (it.isFilm || it.isShow) },
        removeThere = there.filter { it.imdbId !in hereIds && it.imdbId in known },
    )
}
