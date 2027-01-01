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
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/** The AniList account of one profile. It is only written to, and only about anime. */
class AniListAccount(
    private val storage: PovaStorage, private val base: String = "https://graphql.anilist.co", profile: String = "", private val numbers: AnimeNumbers = AnimeNumbers(),
) : SyncAccount {
    private val access = SyncKeys.of(ACCESS, profile)
    private val outbox = Outbox(storage, SyncKeys.of(QUEUE, profile))
    private val note = SyncKeys.of(NOTE, profile)
    private val sending = Mutex()

    /** What became of the last title, so that nobody has to guess. */
    enum class Fate { SENT, THERE, UNSURE, NOT_ANIME, WAITS }
    val lastFate: Pair<Fate, String>? get() = storage.getString(note, "").split('|', limit = 2).takeIf { it.size == 2 }
        ?.let { (fate, title) -> Fate.entries.firstOrNull { it.name == fate }?.let { it to title } }
    private fun note(fate: Fate, change: JSONObject) = storage.saveString(note, "${fate.name}|${change.optString("title")}")

    private val clientId: String get() = BuildConfig.ANILIST_ID.ifBlank { storage.getString(ID, "") }
    override val hasKey get() = clientId.isNotBlank()
    override val isKeyBuiltIn get() = BuildConfig.ANILIST_ID.isNotBlank()
    override val isLinked get() = storage.getString(access, "").isNotBlank()
    /** Where the person allows pova. The page after it shows the code to copy. */
    val loginPage get() = "https://anilist.co/api/v2/oauth/authorize?client_id=$clientId&response_type=token"

    override fun saveKey(id: String, secret: String) = storage.saveString(ID, id.filter(Char::isDigit))

    override fun forget() {
        storage.saveString(access, "")
        storage.saveString(note, "")
        outbox.save(emptyList())
    }

    /** Tries the code that was copied from their page, or the whole address with the code in it. */
    suspend fun logIn(pasted: String): LinkAnswer {
        val token = pasted.substringAfter("access_token=").substringBefore('&').filterNot(Char::isWhitespace)
        if (!token.matches(Regex("[A-Za-z0-9_.\\-]{20,4000}"))) return LinkAnswer.Refused("This is not the code from AniList. Copy all of it.")
        return try {
            if (ask("query { Viewer { id } }", JSONObject(), token).optJSONObject("Viewer") == null) throw LoginEnded(Site.ANILIST)
            storage.saveString(access, token)
            LinkAnswer.Linked
        } catch (e: LoginEnded) {
            LinkAnswer.Refused("AniList did not accept this code. Get a new one.")
        }
    }

    private suspend fun ask(query: String, values: JSONObject, token: String): JSONObject {
        val body = JSONObject().put("query", query).put("variables", values).toString()
        val (code, raw) = runInterruptible(Dispatchers.IO) {
            val request = Request.Builder().url(base).header("Authorization", "Bearer $token").header("Accept", "application/json")
                .header("User-Agent", "pova-android/${BuildConfig.VERSION_NAME}").post(body.toRequestBody("application/json".toMediaType())).build()
            http.newCall(request).execute().use { it.code to it.body?.string().orEmpty() }
        }
        val answer = runCatching { JSONObject(raw) }.getOrNull()
        val error = answer?.optJSONArray("errors").objects().firstOrNull()
        if (code == 401 || error?.optString("message").orEmpty().contains("invalid token", ignoreCase = true)) throw LoginEnded(Site.ANILIST)
        if (code !in 200..299) throw SiteError(Site.ANILIST, code)
        if (error != null) throw SiteError(Site.ANILIST, error.optInt("status", 400))
        return answer?.optJSONObject("data") ?: throw SiteError(Site.ANILIST, 502)
    }

    private suspend fun asMember(query: String, values: JSONObject): JSONObject {
        val token = storage.getString(access, "")
        if (token.isBlank()) throw LoginEnded(Site.ANILIST)
        return try {
            ask(query, values, token)
        } catch (e: LoginEnded) {
            if (storage.getString(access, "") == token) storage.saveString(access, "")
            throw e
        }
    }

    override suspend fun lists(stamp: String): SiteLists? = null
    override suspend fun changeList(add: List<CatalogItem>, remove: List<CatalogItem>) = Unit
    override suspend fun onSaved(item: CatalogItem, saved: Boolean) = push(item, if (saved) PLAN else UNPLAN, "", null)

    /** Taking the mark away changes nothing there: pova does not know what the list said before. */
    override suspend fun onWatched(item: CatalogItem, watched: Boolean) {
        if (watched) push(item, ALL, "", null)
    }

    /** The list there only knows how far one is. As with whole titles, taking marks away changes nothing. */
    override suspend fun onEpisodes(item: CatalogItem, episodes: List<Pair<String, EpisodeSpot>>, watched: Boolean) {
        if (watched) episodes.groupBy { it.second.season }.values.forEach { season -> season.maxBy { it.second.episode }.let { push(item, SEEN, it.first, it.second) } }
    }

    override suspend fun onPlaying(item: CatalogItem, videoId: String, spot: EpisodeSpot?, percent: Float, playing: Boolean) {
        if (!playing && percent >= 80f) push(item, SEEN, videoId, spot)
    }

    private suspend fun push(item: CatalogItem, what: String, videoId: String, spot: EpisodeSpot?) {
        val change = change(item, what, videoId, spot) ?: return
        sending.withLock { outbox.add(change) }
        flush()
    }

    /** Titles that were saved before AniList was connected. What is on the list there already stays as it is. */
    suspend fun plan(items: List<CatalogItem>) {
        val changes = items.mapNotNull { change(it, PLAN, "", null) }
        if (changes.isNotEmpty()) sending.withLock { outbox.save(outbox.all() + changes) }
    }

    private fun change(item: CatalogItem, what: String, videoId: String, spot: EpisodeSpot?): JSONObject? {
        // Some add-ons do not say what kind of title it is. Then the list of numbers knows.
        val mayBe = item.mayBeAnime || AnimeNumbers.own.matches(videoId) || (item.genres.isEmpty() && item.imdbId != null)
        if (item.isLive || !mayBe) return null
        val change = JSONObject().put("title", item.title).put("sure", item.mayBeAnime).put("what", what).put("id", item.id).put("imdb", item.imdbId.orEmpty()).put("film", !item.isShow).put("video", videoId)
        spot?.let { change.put("season", it.season).put("episode", it.episode) }
        return change
    }

    override suspend fun flush(): Boolean = sending.withLock {
        val left = mutableListOf<JSONObject>()
        val waiting = ArrayDeque(outbox.all())
        while (waiting.isNotEmpty()) {
            val change = waiting.first()
            try {
                // The list of numbers does not answer: try again later, but not for ever, and go on with the others.
                if (!carryOut(change)) {
                    note(Fate.WAITS, change)
                    if (change.optInt("tries") < 10) left += change.put("tries", change.optInt("tries") + 1)
                }
            } catch (e: SiteError) {
                if (e.code in setOf(401, 403, 429) || e.code >= 500) { note(Fate.WAITS, change); break }
            } catch (e: IOException) {
                note(Fate.WAITS, change)
                break
            }
            waiting.removeFirst()
            outbox.save(left + waiting)
        }
        outbox.save(left + waiting)
        left.isEmpty() && waiting.isEmpty()
    }

    /** False when it is not known yet which anime is meant. */
    private suspend fun carryOut(change: JSONObject): Boolean {
        val what = change.getString("what")
        val isFilm = change.optBoolean("film")
        val own = (AnimeNumbers.own.matchEntire(change.optString("video")) ?: AnimeNumbers.own.matchEntire(change.optString("id")))?.destructured
        val season = if (what == SEEN && !isFilm) change.optInt("season", -1) else null
        val imdb = change.optString("imdb")
        val media = when {
            own != null -> numbers.bySite(own.component1(), own.component2(), AnimeNumbers.ANILIST)
            // Season 0 holds extras, which have their own numbers there.
            imdb.isEmpty() || (season != null && season < 1) -> 0
            what == PLAN || what == UNPLAN -> numbers.firstByImdb(imdb, isFilm, AnimeNumbers.ANILIST)
            else -> numbers.byImdb(imdb, season, AnimeNumbers.ANILIST)
        } ?: return false
        if (media <= 0) {
            // A film without a kind that is no anime is nothing to talk about.
            if (change.optBoolean("sure")) note(if (what == PLAN) Fate.NOT_ANIME else Fate.UNSURE, change)
            return true
        }
        val about = asMember("query (\$id: Int) { Media(id: \$id, type: ANIME) { episodes mediaListEntry { id status progress } } }", JSONObject().put("id", media)).optJSONObject("Media") ?: return true
        val entry = about.optJSONObject("mediaListEntry")
        val status = entry?.optString("status").orEmpty()
        val total = about.optInt("episodes")
        when (what) {
            PLAN -> if (entry == null) { save(media, "PLANNING", null); note(Fate.SENT, change) } else note(Fate.THERE, change)
            // Only a title that is still waiting there. What was started stays.
            UNPLAN -> if (status == "PLANNING") asMember("mutation (\$id: Int) { DeleteMediaListEntry(id: \$id) { deleted } }", JSONObject().put("id", entry!!.getInt("id")))
            else -> {
                val episode = if (what == ALL) total else own?.component3()?.toIntOrNull() ?: if (isFilm) 1 else change.optInt("episode")
                // More episodes than there are: the two websites count differently. Never go back, and leave a finished title alone.
                if (episode < 1 || (total in 1 until episode) || status == "COMPLETED" || episode <= (entry?.optInt("progress") ?: 0)) { note(if (episode < 1 || (total in 1 until episode)) Fate.UNSURE else Fate.THERE, change); return true }
                save(media, if (episode == total) "COMPLETED" else if (status == "REPEATING") status else "CURRENT", episode)
                note(Fate.SENT, change)
            }
        }
        return true
    }

    private suspend fun save(media: Int, status: String, progress: Int?) {
        asMember(
            "mutation (\$media: Int, \$status: MediaListStatus, \$progress: Int) { SaveMediaListEntry(mediaId: \$media, status: \$status, progress: \$progress) { id } }",
            JSONObject().put("media", media).put("status", status).apply { progress?.let { put("progress", it) } },
        )
    }

    companion object {
        private const val PLAN = "plan"
        private const val UNPLAN = "unplan"
        private const val ALL = "all"
        private const val SEEN = "seen"
        private const val ID = "anilist_id"
        private const val ACCESS = "anilist_access"
        private const val QUEUE = "anilist_queue"
        private const val NOTE = "anilist_note"
        internal val logins = setOf(ACCESS, QUEUE, NOTE)
        val secrets = logins + ID
        private val http by lazy { OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS).build() }
    }
}
