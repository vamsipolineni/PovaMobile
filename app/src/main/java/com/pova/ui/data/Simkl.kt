package com.pova.ui.data

import com.pova.ui.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.time.Instant
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * The SIMKL account of one profile. Since September 2026 they have a second way to log in, with logins that last a week and are
 * renewed. A Client ID belongs to one of the two ways and is refused by the other. The old one ends about April 2027.
 */
class SimklAccount(private val storage: PovaStorage, private val base: String = "https://api.simkl.com", profile: String = "") : CodeAccount {
    private val access = SyncKeys.of(ACCESS, profile)
    private val refresh = SyncKeys.of(REFRESH, profile)
    private val until = SyncKeys.of(UNTIL, profile)
    private val outbox = Outbox(storage, SyncKeys.of(QUEUE, profile))
    private val sending = Mutex()
    private val renewing = Mutex()

    private val clientId: String get() = BuildConfig.SIMKL_ID.ifBlank { storage.getString(ID, "") }
    override val hasKey get() = clientId.isNotBlank()
    override val isKeyBuiltIn get() = BuildConfig.SIMKL_ID.isNotBlank()
    override val isLinked get() = storage.getString(access, "").isNotBlank()
    /** Putting a title on the list there takes it out of "watching" or "completed", so both sides are looked at first. */
    override val savesByComparing get() = true

    override fun saveKey(id: String, secret: String) = storage.saveString(ID, id.trim())

    override fun forget() {
        val login = storage.getString(refresh, "")
        endLogin()
        outbox.save(emptyList())
        // Their side forgets it too. Without a connection it ends there by itself.
        if (login.isNotBlank()) http.newCall(form("oauth2/revoke", "token" to login)).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) = Unit
            override fun onResponse(call: Call, response: Response) = response.close()
        })
    }

    private fun endLogin() = listOf(access, refresh, until).forEach { storage.saveString(it, "") }

    override suspend fun requestCode(): LinkCode = try {
        val answer = JSONObject(ask(form("oauth2/device", "scope" to "media:read media:write")))
        val url = answer.optString("verification_uri").ifOurs() ?: "https://simkl.com/pin"
        LinkCode(
            answer.getString("device_code"), answer.getString("user_code"), url,
            answer.optLong("interval", 5L).coerceAtLeast(1L) * 1_000L, answer.optLong("expires_in", 900L) * 1_000L,
            answer.optString("verification_uri_complete").ifOurs() ?: url,
        )
    } catch (e: SiteError) {
        if (e.code != 400 && e.code != 401) throw e
        requestOldCode()
    }

    private fun String.ifOurs() = takeIf { it.startsWith("https://simkl.com/") || it.startsWith("https://www.simkl.com/") }

    private suspend fun requestOldCode(): LinkCode {
        val answer = JSONObject(send("GET", "oauth/pin", null, null))
        val url = answer.optString("verification_uri").ifBlank { answer.optString("verification_url") }
        return LinkCode(
            "", answer.getString("user_code"), url.ifOurs() ?: "https://simkl.com/pin",
            answer.optLong("interval", 5L).coerceAtLeast(1L) * 1_000L, answer.optLong("expires_in", 900L) * 1_000L,
        )
    }

    override suspend fun check(code: LinkCode): LinkAnswer = if (code.deviceCode.isEmpty()) checkOld(code) else try {
        keep(JSONObject(ask(form("oauth2/token", "grant_type" to "urn:ietf:params:oauth:grant-type:device_code", "device_code" to code.deviceCode))))
        LinkAnswer.Linked
    } catch (e: SiteError) {
        when {
            e.why == "slow_down" || e.code == 429 -> LinkAnswer.TooFast
            e.why == "access_denied" -> LinkAnswer.Refused("SIMKL says the request was declined.")
            e.why == "expired_token" || e.why == "invalid_grant" -> LinkAnswer.Refused("The code is no longer valid. Get a new one.")
            // They gave a code for this ID, but do not let an app without a secret use it.
            e.why == "invalid_client" || e.why == "unauthorized_client" -> LinkAnswer.Refused("This SIMKL app needs a secret. Make one of the type TV, devices & command line.")
            else -> LinkAnswer.Waiting
        }
    }

    private fun keep(tokens: JSONObject) {
        val token = tokens.getString("access_token")
        // They may leave the renewing one out when it stays the same.
        tokens.optString("refresh_token").takeIf { it.isNotBlank() && it != "null" }?.let { storage.saveString(refresh, it) }
        storage.saveString(until, (System.currentTimeMillis() + tokens.optLong("expires_in", 604_800L) * 1_000L).toString())
        storage.saveString(access, token)
    }

    /** The login to use now. [refused] is one they did not take. Renewing ends the one before, so only one may do it at a time. */
    private suspend fun token(refused: String? = null): String = renewing.withLock {
        val token = storage.getString(access, "")
        val renewer = storage.getString(refresh, "")
        val end = storage.getString(until, "").toLongOrNull() ?: Long.MAX_VALUE
        if (token.isBlank()) throw LoginEnded(Site.SIMKL)
        if (if (refused == null) renewer.isBlank() || System.currentTimeMillis() < end - 600_000L else token != refused) return@withLock token
        try {
            if (renewer.isBlank()) throw LoginEnded(Site.SIMKL)
            keep(JSONObject(ask(form("oauth2/token", "grant_type" to "refresh_token", "refresh_token" to renewer))))
        } catch (e: SiteError) {
            if (e.code != 400 && e.code != 401) throw e
            // Only the person can log in again. What still has to be sent waits for that.
            if (storage.getString(access, "") == token) endLogin()
            throw LoginEnded(Site.SIMKL)
        }
        storage.getString(access, "")
    }

    private suspend fun checkOld(code: LinkCode): LinkAnswer = try {
        val token = JSONObject(send("GET", "oauth/pin/${code.userCode}", null, null)).optString("access_token")
        if (token.isBlank() || token == "null") LinkAnswer.Waiting else { endLogin(); storage.saveString(access, token); LinkAnswer.Linked }
    } catch (e: SiteError) {
        when (e.code) {
            429 -> LinkAnswer.TooFast
            400, 401, 403, 412 -> LinkAnswer.Refused("SIMKL did not accept the key. Check the ID.")
            else -> LinkAnswer.Waiting
        }
    }

    private fun request(path: String, vararg more: Pair<String, String>): Request.Builder {
        val url = "$base/$path".toHttpUrl().newBuilder()
            .addQueryParameter("client_id", clientId).addQueryParameter("app-name", "pova").addQueryParameter("app-version", BuildConfig.VERSION_NAME)
            .apply { more.forEach { (name, value) -> addQueryParameter(name, value) } }.build()
        return Request.Builder().url(url).header("User-Agent", "pova-android/${BuildConfig.VERSION_NAME}")
    }

    private fun form(path: String, vararg fields: Pair<String, String>) =
        request(path).post(FormBody.Builder().add("client_id", clientId).apply { fields.forEach { (name, value) -> add(name, value) } }.build()).build()

    private suspend fun ask(request: Request): String = runInterruptible(Dispatchers.IO) {
        http.newCall(request).execute().use {
            val body = it.body?.string().orEmpty()
            if (!it.isSuccessful) throw SiteError(Site.SIMKL, it.code, runCatching { JSONObject(body).optString("error") }.getOrDefault(""))
            body
        }
    }

    private suspend fun send(method: String, path: String, body: String?, token: String?, vararg more: Pair<String, String>): String = ask(
        request(path, *more).header("simkl-api-key", clientId).apply { token?.let { header("Authorization", "Bearer $it") } }
            .method(method, body?.toRequestBody("application/json".toMediaType())).build(),
    )

    private suspend fun asMember(method: String, path: String, body: JSONObject?, vararg more: Pair<String, String>): String {
        val token = token()
        return try {
            send(method, path, body?.toString(), token, *more)
        } catch (e: SiteError) {
            if (e.code != 401) throw e
            send(method, path, body?.toString(), token(refused = token), *more)
        }
    }

    override suspend fun lists(stamp: String): SiteLists? {
        // They ask to look at this small answer first, and to read the whole library only after a change.
        val now = JSONObject(asMember("GET", "sync/activities", null)).optString("all")
        if (stamp.isNotEmpty() && now == stamp) return null
        val raw = asMember("GET", "sync/all-items/", null, "extended" to "full")
        return withContext(Work.heavy) { simklLists(raw, now) }
    }

    override suspend fun changeList(add: List<CatalogItem>, remove: List<CatalogItem>) {
        simklBody(add) { it.put("to", "plantowatch") }?.let { asMember("POST", "sync/add-to-list", it) }
        // This takes a title out of the library there. The caller only names titles that are nothing but planned.
        simklBody(remove)?.let { asMember("POST", "sync/history/remove", it) }
    }

    override suspend fun onSaved(item: CatalogItem, saved: Boolean) = Unit

    override suspend fun onWatched(item: CatalogItem, watched: Boolean) {
        val body = simklBody(listOf(item)) { if (watched) { it.put("watched_at", now()); if (item.isShow) it.put("status", "completed") } } ?: return
        push(if (watched) "sync/history" else "sync/history/remove", body)
    }

    override suspend fun onEpisodes(item: CatalogItem, episodes: List<Pair<String, EpisodeSpot>>, watched: Boolean) {
        val at = if (watched) now() else null
        // Anime with the numbers of its own website, each part of a season for itself.
        val (own, usual) = episodes.map { it to ownNumber(it.first) }.partition { it.second != null }
        val shows = own.mapNotNull { it.second }.groupBy({ it.first.toString() }, { it.second }).map { (about, numbers) ->
            JSONObject(about).put("episodes", JSONArray(numbers.distinct().map { n -> JSONObject().put("number", n).apply { at?.let { put("watched_at", it) } } }))
        }
        val body = listOfNotNull(if (shows.isEmpty()) null else JSONObject().put("shows", JSONArray(shows)), episodesBody(item, usual.map { it.first.second }, at))
        body.forEach { push(if (watched) "sync/history" else "sync/history/remove", it) }
    }

    override suspend fun onPlaying(item: CatalogItem, videoId: String, spot: EpisodeSpot?, percent: Float, playing: Boolean) {
        val body = simklPlaying(item, videoId, spot) ?: return
        body.put("progress", String.format(Locale.US, "%.1f", percent.coerceIn(0f, 100f)).toDouble())
        try {
            asMember("POST", if (playing) "scrobble/start" else "scrobble/stop", body)
        } catch (e: IOException) {
            // 409: it was counted a moment ago.
            if (!playing && percent >= 80f && (e as? SiteError)?.code != 409) simklHistory(item, videoId, spot, now())?.let { push("sync/history", it) }
        }
    }

    private suspend fun push(path: String, body: JSONObject) {
        sending.withLock { outbox.add(JSONObject().put("path", path).put("body", body)) }
        flush()
    }

    override suspend fun flush(): Boolean = sending.withLock {
        while (true) {
            val next = outbox.all().firstOrNull() ?: break
            try {
                asMember("POST", next.getString("path"), next.getJSONObject("body"))
            } catch (e: SiteError) {
                // Busy, or a new login is needed: keep it. Anything else will never be accepted.
                if (e.code in setOf(401, 403, 423, 429) || e.code >= 500) return@withLock false
            } catch (e: IOException) {
                return@withLock false
            }
            outbox.save(outbox.all().drop(1))
        }
        true
    }

    private fun now() = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS).toString()

    companion object {
        private const val ID = "simkl_id"
        private const val ACCESS = "simkl_access"
        private const val REFRESH = "simkl_refresh"
        private const val UNTIL = "simkl_until"
        private const val QUEUE = "simkl_queue"
        internal val logins = setOf(ACCESS, REFRESH, UNTIL, QUEUE)
        val secrets = logins + ID
        private val http by lazy { OkHttpClient.Builder().callTimeout(30, TimeUnit.SECONDS).build() }
    }
}

private val CatalogItem.isFilm get() = type.lowercase() in setOf("movie", "film")

internal fun simklBody(items: List<CatalogItem>, more: (JSONObject) -> Unit = {}): JSONObject? {
    fun rows(list: List<CatalogItem>) = JSONArray(list.mapNotNull { item -> item.imdbId?.let { JSONObject().put("ids", JSONObject().put("imdb", it)).also(more) } })
    val films = rows(items.filter { it.isFilm })
    val shows = rows(items.filter { it.isShow })
    if (films.length() + shows.length() == 0) return null
    return JSONObject().apply { if (films.length() > 0) put("movies", films); if (shows.length() > 0) put("shows", shows) }
}

/** An episode by the number of an anime website, such as kitsu:11134:5. */
private fun ownNumber(videoId: String): Pair<JSONObject, Int>? {
    val (site, id, episode) = AnimeNumbers.own.matchEntire(videoId)?.destructured ?: return null
    return JSONObject().put("ids", JSONObject().put(site, id)) to (episode.toIntOrNull() ?: return null)
}

internal fun simklPlaying(item: CatalogItem, videoId: String, spot: EpisodeSpot?): JSONObject? {
    ownNumber(videoId)?.let { (about, episode) -> return JSONObject().put("anime", about).put("episode", JSONObject().put("number", episode)) }
    return playingBody(item, spot)
}

internal fun simklHistory(item: CatalogItem, videoId: String, spot: EpisodeSpot?, at: String): JSONObject? {
    ownNumber(videoId)?.let { (about, episode) ->
        return JSONObject().put("shows", JSONArray().put(about.put("episodes", JSONArray().put(JSONObject().put("number", episode).put("watched_at", at)))))
    }
    return historyBody(item, spot, Instant.parse(at))
}

/** Their whole library, sorted into planned titles and all others. An empty library is the word "null". */
internal fun simklLists(raw: String, stamp: String): SiteLists {
    val all = runCatching { JSONObject(raw) }.getOrNull() ?: return SiteLists(emptyList(), emptyList(), stamp = stamp)
    val planned = LinkedHashMap<String, CatalogItem>()
    val others = mutableSetOf<String>()
    val films = mutableListOf<String>()
    for (kind in listOf("movies", "shows", "anime")) for (row in all.optJSONArray(kind).objects()) {
        val about = row.optJSONObject("movie") ?: row.optJSONObject("show") ?: row.optJSONObject("anime") ?: continue
        val id = about.optJSONObject("ids")?.optString("imdb")?.takeIf { it.matches(Regex("tt[0-9]+")) } ?: continue
        val isFilm = kind == "movies" || row.optString("anime_type") == "movie"
        when (row.optString("status")) {
            "plantowatch" -> about.optString("title").takeIf { it.isNotBlank() }?.let { planned[id] = siteItem(Site.SIMKL, id, isFilm, it, about.optInt("year"), about) }
            "completed" -> { others += id; if (isFilm) films += "movie:$id" }
            else -> others += id
        }
    }
    // Two seasons of an anime are two entries with one IMDb number. If one of them was started, the title is not only planned.
    return SiteLists(planned.filterKeys { it !in others }.values.toList(), films, others, stamp)
}
