package com.pova.ui.data

import com.pova.ui.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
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

/** One linked Trakt account: its keys, its login, and changes that still have to be sent. */
class TraktAccount(
    private val storage: PovaStorage, private val base: String = "https://api.trakt.tv", profile: String = "",
    /** Everything about logging in has its own address. */
    private val door: String = if (base == "https://api.trakt.tv") "https://auth.trakt.tv" else base,
) : CodeAccount {
    private val access = SyncKeys.of(ACCESS, profile)
    private val refresh = SyncKeys.of(REFRESH, profile)
    private val until = SyncKeys.of(UNTIL, profile)
    private val outbox = Outbox(storage, SyncKeys.of(QUEUE, profile))
    private val full = SyncKeys.of("trakt_full", profile)
    /** Free accounts have room for only so many titles. */
    val isFull: Boolean get() = storage.getBool(full, false)

    /** Built into the app when the developer added one, otherwise the one entered in Settings. */
    val clientId: String get() = BuildConfig.TRAKT_ID.ifBlank { storage.getString(ID, "") }
    /** Only apps made before October 2026 have one. */
    private val clientSecret: String get() = if (isKeyBuiltIn) BuildConfig.TRAKT_SECRET else storage.getString(SECRET, "")
    override val hasKey: Boolean get() = clientId.isNotBlank()
    override val isKeyBuiltIn: Boolean get() = BuildConfig.TRAKT_ID.isNotBlank()
    override val isLinked: Boolean get() = storage.getString(access, "").isNotBlank()
    private val sending = Mutex()
    private val renewing = Mutex()

    override fun saveKey(id: String, secret: String) {
        storage.saveString(ID, id.trim())
        storage.saveString(SECRET, secret.trim())
    }

    override fun forget() {
        endLogin()
        outbox.save(emptyList())
    }

    private fun endLogin() = listOf(access, refresh, until).forEach { storage.saveString(it, "") }

    private fun aboutApp() = JSONObject().put("client_id", clientId).apply { if (clientSecret.isNotBlank()) put("client_secret", clientSecret) }

    override suspend fun requestCode(): LinkCode {
        val answer = JSONObject(send("POST", "oauth/device/code", JSONObject().put("client_id", clientId).toString(), null).body)
        return LinkCode(
            answer.getString("device_code"), answer.getString("user_code"), answer.optString("verification_url", "https://auth.trakt.tv/activate"),
            answer.optLong("interval", 5L) * 1_000L, answer.optLong("expires_in", 600L) * 1_000L,
        )
    }

    /** Asks whether the code was typed in yet. */
    override suspend fun check(code: LinkCode): LinkAnswer = try {
        val body = aboutApp().put("code", code.deviceCode)
        keep(JSONObject(send("POST", "oauth/device/token", body.toString(), null).body))
        LinkAnswer.Linked
    } catch (e: SiteError) {
        when (e.code) {
            400 -> LinkAnswer.Waiting
            429 -> LinkAnswer.TooFast
            404, 409, 410 -> LinkAnswer.Refused("The code is no longer valid. Get a new one.")
            418 -> LinkAnswer.Refused("Trakt says the request was declined.")
            in 500..599 -> LinkAnswer.Waiting
            else -> LinkAnswer.Refused("Trakt did not accept the key. Check the ID and secret.")
        }
    }

    private fun keep(tokens: JSONObject) {
        storage.saveString(access, tokens.getString("access_token"))
        storage.saveString(refresh, tokens.optString("refresh_token"))
        storage.saveString(until, (System.currentTimeMillis() + tokens.optLong("expires_in", 86_400L) * 1_000L).toString())
    }

    /** The login to use now. [refused] is one they did not take. */
    private suspend fun token(refused: String? = null): String = renewing.withLock {
        val end = storage.getString(until, "0").toLongOrNull() ?: 0L
        val token = storage.getString(access, "")
        if (token.isBlank()) throw LoginEnded(Site.TRAKT)
        // Somebody else may have renewed it while this one waited: the renewing code works only once.
        if (if (refused == null) System.currentTimeMillis() < end - 600_000L else token != refused) return@withLock token
        val body = aboutApp().put("refresh_token", storage.getString(refresh, "")).put("grant_type", "refresh_token")
        try {
            val answer = try {
                send("POST", "oauth/token", JSONObject(body.toString()).put("redirect_uri", "urn:ietf:wg:oauth:2.0:oob").toString(), null)
            } catch (e: SiteError) {
                // The person's app may have another address. Nobody is sent to it here, so try without.
                if (e.code != 400 || e.why == "invalid_grant") throw e
                send("POST", "oauth/token", body.toString(), null)
            }
            keep(JSONObject(answer.body))
        } catch (e: SiteError) {
            if (e.code != 400 && e.code != 401) throw e
            // Only the person can log in again. What still has to be sent waits for that.
            if (storage.getString(access, "") == token) endLogin()
            throw LoginEnded(Site.TRAKT)
        }
        storage.getString(access, "")
    }

    private class Answer(val body: String, val pages: Int)

    private suspend fun send(method: String, path: String, body: String?, token: String?): Answer = runInterruptible(Dispatchers.IO) {
        val request = Request.Builder().url("${if (path.startsWith("oauth/")) door else base}/$path")
            .header("trakt-api-version", "2").header("trakt-api-key", clientId).header("User-Agent", "pova-android")
            .apply { token?.let { header("Authorization", "Bearer $it") } }
            .method(method, body?.toRequestBody("application/json".toMediaType())).build()
        http.newCall(request).execute().use {
            val answer = it.body?.string().orEmpty()
            if (!it.isSuccessful) throw SiteError(Site.TRAKT, it.code, runCatching { JSONObject(answer).optString("error") }.getOrDefault(""))
            Answer(answer, it.header("X-Pagination-Page-Count")?.toIntOrNull() ?: 1)
        }
    }

    private suspend fun asMember(method: String, path: String, body: String?): Answer {
        val token = token()
        return try {
            send(method, path, body, token)
        } catch (e: SiteError) {
            if (e.code != 401) throw e
            send(method, path, body, token(refused = token))
        }
    }

    private suspend fun all(path: String): List<JSONObject> {
        val rows = mutableListOf<JSONObject>()
        var page = 1
        do {
            val answer = asMember("GET", "$path${if ('?' in path) "&" else "?"}page=$page&limit=500", null)
            rows += withContext(Work.heavy) { JSONArray(answer.body).objects() }
        } while (page++ < answer.pages && page <= 20)
        return rows
    }

    suspend fun watchlist(): List<CatalogItem> = all("sync/watchlist?extended=full").mapNotNull(::traktItem)

    /** Keys such as "movie:tt1". */
    suspend fun watchedMovies(): List<String> =
        all("sync/watched/movies").mapNotNull { it.optJSONObject("movie")?.optJSONObject("ids")?.optString("imdb")?.takeIf { id -> id.startsWith("tt") } }.map { "movie:$it" }

    /** Remembers a change and sends it, now or when there is a connection again. True when nothing is left to send. */
    suspend fun push(path: String, body: JSONObject): Boolean {
        sending.withLock { outbox.add(JSONObject().put("path", path).put("body", body.toString())) }
        return flush()
    }

    override suspend fun flush(): Boolean = sending.withLock {
        while (true) {
            val next = outbox.all().firstOrNull() ?: return@withLock true
            try {
                asMember("POST", next.getString("path"), next.getString("body"))
                if (next.getString("path").startsWith("sync/watchlist")) storage.saveBool(full, false)
            } catch (e: SiteError) {
                // The list there is full. Waiting with it would hold up everything behind it; the next sync tries again.
                if (e.code == 420) storage.saveBool(full, true)
                // Busy, or the login no longer works: keep it. Anything else will never be accepted.
                if (e.code in setOf(401, 403, 429) || e.code >= 500) return@withLock false
            } catch (e: IOException) {
                return@withLock false
            }
            outbox.save(outbox.all().drop(1))
        }
        @Suppress("UNREACHABLE_CODE") true
    }


    override suspend fun lists(stamp: String) = SiteLists(watchlist(), watchedMovies())

    override suspend fun changeList(add: List<CatalogItem>, remove: List<CatalogItem>) {
        listBody(add)?.let { push("sync/watchlist", it) }
        listBody(remove)?.let { push("sync/watchlist/remove", it) }
    }

    override suspend fun onSaved(item: CatalogItem, saved: Boolean) = if (saved) changeList(listOf(item), emptyList()) else changeList(emptyList(), listOf(item))

    override suspend fun onWatched(item: CatalogItem, watched: Boolean) {
        listBody(listOf(item))?.let { push(if (watched) "sync/history" else "sync/history/remove", it) }
    }

    override suspend fun onEpisodes(item: CatalogItem, episodes: List<Pair<String, EpisodeSpot>>, watched: Boolean) {
        episodesBody(item, episodes.map { it.second }, if (watched) Instant.now().toString() else null)?.let { push(if (watched) "sync/history" else "sync/history/remove", it) }
    }

    override suspend fun onPlaying(item: CatalogItem, videoId: String, spot: EpisodeSpot?, percent: Float, playing: Boolean) = scrobble(item, spot, percent, playing)

    /** Tells Trakt what is playing. A film that was finished offline is sent later. */
    suspend fun scrobble(item: CatalogItem, spot: EpisodeSpot?, percent: Float, playing: Boolean) {
        val about = playingBody(item, spot) ?: return
        val body = JSONObject(about.toString()).put("progress", String.format(Locale.US, "%.1f", percent.coerceIn(0f, 100f)).toDouble())
        try {
            asMember("POST", if (playing) "scrobble/start" else "scrobble/stop", body.toString())
        } catch (e: IOException) {
            val isSent = e is SiteError && e.code == 409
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
        internal val logins = setOf(ACCESS, REFRESH, UNTIL, QUEUE)
        val secrets = logins + ID + SECRET
        private val http by lazy { OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS).build() }
    }
}

data class EpisodeSpot(val season: Int, val episode: Int)

private val episodeId = Regex("""tt\d+:(\d+):(\d+)""")

/** Season and episode as most add-ons write them: tt123:1:2. */
fun episodeSpot(videoId: String): EpisodeSpot? = episodeId.matchEntire(videoId)?.destructured?.let { (s, e) -> EpisodeSpot(s.toInt(), e.toInt()) }

val CatalogItem.imdbId: String? get() = (imdbKey ?: id).takeIf { it.matches(Regex("tt[0-9]+")) }

private fun ids(item: CatalogItem) = item.imdbId?.let { JSONObject().put("ids", JSONObject().put("imdb", it)) }
/** Film or show. Some add-ons call everything "other", and the websites keep the two apart. */
internal val CatalogItem.saysKind: Boolean get() = isFilm || isShow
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

/** Several episodes of one show. Without [at] they are only named, for taking them off again. */
internal fun episodesBody(item: CatalogItem, spots: List<EpisodeSpot>, at: String?): JSONObject? {
    val about = ids(item) ?: return null
    if (spots.isEmpty()) return null
    val seasons = spots.distinct().groupBy { it.season }.map { (season, own) ->
        JSONObject().put("number", season).put("episodes", JSONArray(own.map { spot -> JSONObject().put("number", spot.episode).apply { at?.let { put("watched_at", it) } } }))
    }
    return JSONObject().put("shows", JSONArray().put(about.put("seasons", JSONArray(seasons))))
}

internal fun traktItem(row: JSONObject): CatalogItem? {
    val isFilm = row.optString("type") == "movie"
    val about = row.optJSONObject(if (isFilm) "movie" else "show")?.takeIf { row.optString("type") in setOf("movie", "show") } ?: return null
    val id = about.optJSONObject("ids")?.optString("imdb")?.takeIf { it.matches(Regex("tt[0-9]+")) } ?: return null
    val genres = about.optJSONArray("genres")
    return CatalogItem(
        id = id, type = if (isFilm) "movie" else "series", title = about.optString("title").ifBlank { return null },
        posterUrl = "https://images.metahub.space/poster/large/$id/img", backgroundUrl = "https://images.metahub.space/background/large/$id/img",
        logoUrl = "https://images.metahub.space/logo/large/$id/img", description = about.optString("overview"),
        year = about.optInt("year").takeIf { it > 0 }?.toString().orEmpty(),
        rating = about.optDouble("rating", 0.0).takeIf { it > 0 }?.let { String.format(Locale.US, "%.1f", it) }.orEmpty(),
        genres = List(genres?.length() ?: 0) { genres!!.optString(it).replace('-', ' ').replaceFirstChar(Char::uppercase) },
        addonName = "Trakt", addonBaseUrl = "", runtime = about.optInt("runtime").takeIf { it > 0 }?.let { "$it min" }.orEmpty(),
        certification = about.optString("certification"), imdbKey = id,
    )
}

/** What has to change so that Saved here and the watchlist there agree. */
data class ListMerge(val addHere: List<CatalogItem>, val removeHere: List<CatalogItem>, val addThere: List<CatalogItem>, val removeThere: List<CatalogItem>)

/**
 * [known] is what both sides had after the last time: that tells a title removed on one side from one added on the other.
 * [hadHere] is what was saved here then, also when the website has not shown it since. [elsewhere] is left alone.
 */
fun mergeLists(here: List<CatalogItem>, there: List<CatalogItem>, known: Set<String>, hadHere: Set<String> = known, elsewhere: Set<String> = emptySet()): ListMerge {
    val mine = here.filter { it.imdbId != null }
    val hereIds = mine.mapNotNull { it.imdbId }.toSet()
    val thereIds = there.mapNotNull { it.imdbId }.toSet() + elsewhere
    return ListMerge(
        addHere = there.filter { it.imdbId !in hereIds && it.imdbId !in known && it.imdbId !in hadHere },
        removeHere = mine.filter { it.imdbId !in thereIds && it.imdbId in known },
        addThere = mine.filter { it.imdbId !in thereIds && it.imdbId !in known && (it.isFilm || it.isShow) },
        removeThere = there.filter { it.imdbId !in hereIds && (it.imdbId in known || it.imdbId in hadHere) },
    )
}
