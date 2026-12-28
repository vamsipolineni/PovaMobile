package com.pova.ui.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject

private val numbered = Regex("""(?i)^\s*(?:episode|ep\.?|e)\s*\d+|\bS\d{1,2}\s*[:·-]?\s*E\d{1,3}\b""")

/** What the page of a title says about it: true for a show, false for a film, null when that is not sure. */
internal fun FullMeta.tellsShow(): Boolean? = when {
    episodes.distinctBy { it.season to it.episode }.size > 1 || episodes.any { it.season > 1 || it.episode > 1 || numbered.containsMatchIn(it.title) } -> true
    item.isShow -> true
    item.type.lowercase() in setOf("movie", "film") -> false
    else -> null
}

private val hours = Regex("(\\d+)\\s*h")
private val minutes = Regex("(\\d+)\\s*(?:m|$)")

/** The same title with the type its page tells, for looking it up: "The Clone Wars" is a film and a show of the same year. */
internal fun FullMeta.typedItem(): CatalogItem {
    if (item.type.lowercase() in setOf("movie", "film", "series", "show", "anime")) return item
    val length = runtime.ifBlank { item.runtime }.lowercase()
    val long = (hours.find(length)?.groupValues?.get(1)?.toIntOrNull() ?: 0) * 60 + (minutes.find(length)?.groupValues?.get(1)?.toIntOrNull() ?: 0)
    return when {
        tellsShow() == true -> item.copy(type = "series")
        // Nothing with several parts got this far, and a single thing of more than an hour is a film.
        long >= 65 -> item.copy(type = "movie")
        else -> item
    }
}

/** What is empty here, from what somebody else knows about the same title. Nothing that is there is changed. */
internal fun CatalogItem.filledFrom(other: CatalogItem): CatalogItem = copy(
    rating = rating.ifBlank { other.rating }, addonName = if (rating.isBlank() && other.rating.isNotBlank()) other.addonName else addonName,
    description = description.ifBlank { other.description }, year = year.ifBlank { other.year }, runtime = runtime.ifBlank { other.runtime },
    status = status.ifBlank { other.status }, certification = certification.ifBlank { other.certification }, language = language.ifBlank { other.language },
    awards = awards.ifBlank { other.awards },
    genres = genres.ifEmpty { other.genres }, logoUrl = logoUrl ?: other.logoUrl, imdbKey = imdbKey ?: other.imdbKey,
)

/**
 * Which titles are shows, for add-ons that call everything "other". Found on the page of a title, and kept, because a film
 * does not turn into a show.
 */
class Kinds(private val storage: PovaStorage) {
    private val shows = java.util.concurrent.ConcurrentHashMap<String, Boolean>()
    /** Nobody knew. Asked again after the next start. */
    private val asked = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    /** Goes up when more is known. */
    var version by mutableIntStateOf(0)
        private set

    init {
        runCatching { JSONObject(storage.getString(KEY, "{}")).let { kept -> kept.keys().forEach { shows[it] = kept.getBoolean(it) } } }
    }

    private fun key(item: CatalogItem) = item.type + ":" + item.id
    fun isShow(item: CatalogItem): Boolean? = shows[key(item)]
    fun wasAsked(item: CatalogItem) = key(item).let { shows.containsKey(it) || asked.contains(it) }

    /** From a page somebody opened. Nothing is sorted anew for what the label said already. */
    fun learnFromPage(item: CatalogItem, page: FullMeta) {
        val show = page.tellsShow() ?: return
        if (item.isShow || isShow(item) == show || (!show && item.type.lowercase() in setOf("movie", "film"))) return
        learn(item, show)
        tell()
    }

    fun learn(item: CatalogItem, show: Boolean?) {
        if (show == null) asked += key(item) else if (!item.isLive) shows[key(item)] = show
    }

    /** Lets the lists sort anew. Once for several titles, because each time they are all sorted and drawn again. */
    fun tell() {
        storage.saveString(KEY, JSONObject(shows.entries.take(4_000).associate { it.key to it.value }).toString())
        version++
    }

    private companion object { const val KEY = "title_kinds" }
}
