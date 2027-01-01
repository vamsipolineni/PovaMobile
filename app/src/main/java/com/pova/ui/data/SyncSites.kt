package com.pova.ui.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

/** The websites that can remember what somebody watched. */
enum class Site(val key: String, val label: String, val covers: String) {
    TRAKT("trakt", "Trakt", "Movies and series"),
    SIMKL("simkl", "SIMKL", "Movies, series and anime"),
    ANILIST("anilist", "AniList", "Anime"),
}

/** What to type at the website to link this device. [direct] is the same page with the code already in it. */
data class LinkCode(val deviceCode: String, val userCode: String, val url: String, val intervalMs: Long, val lastsMs: Long, val direct: String = url)

sealed interface LinkAnswer {
    data object Linked : LinkAnswer
    data object Waiting : LinkAnswer
    data object TooFast : LinkAnswer
    data class Refused(val why: String) : LinkAnswer
}

/** [why] is the short name the website gives to what went wrong, when it says one. */
open class SiteError(val site: Site, val code: Int, val why: String = "") : IOException("${site.label} answered with $code")

/** The website no longer knows this login. Only the person can make a new one. */
class LoginEnded(site: Site) : SiteError(site, 401)

/**
 * What a website knows. [elsewhere] are titles it has in another place than the watchlist, such as "watching": those are
 * neither put on the list nor taken off it. [stamp] tells the next time whether anything changed since.
 */
data class SiteLists(val saved: List<CatalogItem>, val watchedMovies: List<String>, val elsewhere: Set<String> = emptySet(), val stamp: String = "")

/** The account of one profile at one website. */
interface SyncAccount {
    val hasKey: Boolean
    val isKeyBuiltIn: Boolean
    val isLinked: Boolean
    /** Saving is sent by comparing both lists, not title by title. */
    val savesByComparing: Boolean get() = false
    fun saveKey(id: String, secret: String)
    fun forget()
    /** Sends what could not be sent before. True when nothing is left. */
    suspend fun flush(): Boolean
    /** Null when nothing changed since [stamp], or when this website is only written to. */
    suspend fun lists(stamp: String): SiteLists?
    suspend fun changeList(add: List<CatalogItem>, remove: List<CatalogItem>)
    suspend fun onSaved(item: CatalogItem, saved: Boolean)
    suspend fun onWatched(item: CatalogItem, watched: Boolean)
    /** Episodes that were marked by hand, each with its id at the add-on. */
    suspend fun onEpisodes(item: CatalogItem, episodes: List<Pair<String, EpisodeSpot>>, watched: Boolean) = Unit
    suspend fun onPlaying(item: CatalogItem, videoId: String, spot: EpisodeSpot?, percent: Float, playing: Boolean)
}

/** Links by typing a code at the website. */
interface CodeAccount : SyncAccount {
    suspend fun requestCode(): LinkCode
    suspend fun check(code: LinkCode): LinkAnswer
}

object SyncKeys {
    private const val WATCHED = "sync_watched"
    private const val SAVED = "sync_saved"
    private val perProfile get() = Site.entries.flatMap { listOf("${it.key}_known", "${it.key}_here", "${it.key}_last", "${it.key}_stamp", "${it.key}_ended") }
    private val secrets get() = TraktAccount.secrets + SimklAccount.secrets + AniListAccount.secrets

    fun of(name: String, profile: String) = if (profile.isEmpty()) name else "$name@$profile"
    fun watched(profile: String) = of(WATCHED, profile)
    fun saved(profile: String) = of(SAVED, profile)

    /** Never part of a backup file. */
    fun isSecret(key: String) = key.substringBefore('@') in secrets

    /** A profile that is gone leaves no login behind. */
    fun forget(storage: PovaStorage, profile: String) {
        (TraktAccount.logins + SimklAccount.logins + AniListAccount.logins + perProfile).forEach { if (storage.getString(of(it, profile), "").isNotEmpty()) storage.saveString(of(it, profile), "") }
        storage.saveBool(watched(profile), true)
        storage.saveBool(saved(profile), true)
    }

    /** Until 1.0.1 there was one Trakt login, which belonged to one profile. That profile keeps it. */
    fun moveOldTrakt(storage: PovaStorage, profiles: List<String>, active: String) {
        if (storage.getString("trakt_access", "").isBlank()) return
        val owner = storage.getString("trakt_profile", "").takeIf { it in profiles } ?: active
        (TraktAccount.logins + "trakt_known" + "trakt_last").forEach {
            storage.saveString(of(it, owner), storage.getString(it, ""))
            storage.saveString(it, "")
        }
        storage.saveString("trakt_profile", "")
    }
}

/** Changes that still have to be sent. They outlive the app and a missing connection. */
internal class Outbox(private val storage: PovaStorage, private val key: String) {
    fun all(): List<JSONObject> = runCatching { JSONArray(storage.getString(key, "[]")).objects() }.getOrDefault(emptyList())
    fun save(list: List<JSONObject>) = storage.saveString(key, JSONArray(list.takeLast(500)).toString())
    fun add(change: JSONObject) = save(all() + change)
}

/** A title as it stands in the list of a website. */
internal fun siteItem(site: Site, id: String, isFilm: Boolean, title: String, year: Int, about: JSONObject? = null) = CatalogItem(
    id = id, type = if (isFilm) "movie" else "series", title = title,
    posterUrl = "https://images.metahub.space/poster/large/$id/img", backgroundUrl = "https://images.metahub.space/background/large/$id/img",
    logoUrl = "https://images.metahub.space/logo/large/$id/img", description = about?.optString("overview").orEmpty(),
    year = year.takeIf { it > 0 }?.toString().orEmpty(), rating = "",
    genres = List(about?.optJSONArray("genres")?.length() ?: 0) { about!!.getJSONArray("genres").optString(it).replace('-', ' ').replaceFirstChar(Char::uppercase) },
    addonName = site.label, addonBaseUrl = "", imdbKey = id,
)
