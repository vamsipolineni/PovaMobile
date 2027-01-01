@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
package com.pova.ui.player

import androidx.media3.common.Tracks
import com.pova.ui.data.CatalogItem
import com.pova.ui.data.PovaStorage
import org.json.JSONObject

/** The first five are those of Settings. The others came later, and saved choices are numbers. */
internal val playbackSpeeds = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 0.5f, 1.75f)

/** How fast [item] would play now: as it was chosen for the show, or else the usual speed. */
internal fun speedOf(store: PovaStorage, profile: String, item: CatalogItem, usual: Int): Float =
    playbackSpeeds[(SeriesChoices(store, seriesKey(profile, item)).speed ?: usual).coerceIn(0, playbackSpeeds.lastIndex)]

internal fun seriesKey(profile: String, item: CatalogItem): String? {
    if (item.type.lowercase() !in setOf("series", "show", "anime") || item.isLive || item.id.isBlank()) return null
    val imdb = listOfNotNull(item.imdbKey,item.id).firstOrNull { it.matches(Regex("tt[0-9]+")) }
    val identity = imdb ?: listOf(item.addonBaseUrl,item.type,item.id).joinToString("|")
    val digest = java.security.MessageDigest.getInstance("SHA-256").digest(identity.toByteArray())
    return "seriesChoice:${profile.length}:$profile:" + android.util.Base64.encodeToString(digest, android.util.Base64.NO_WRAP)
}

internal data class TrackChoice(val origin: String, val language: String = "", val role: Int = 0, val label: String = "") {
    fun json() = JSONObject().put("source", origin).put("lang", language).put("role", role).put("label", label)
    companion object {
        fun from(o: JSONObject?) = o?.takeIf { it.optString("source").isNotBlank() }?.let { TrackChoice(it.optString("source"),it.optString("lang"),it.optInt("role"),it.optString("label")) }
    }
}

internal fun Tracks.Group.choice(index: Int): TrackChoice {
    val fmt = getTrackFormat(index)
    val forced = fmt.selectionFlags and androidx.media3.common.C.SELECTION_FLAG_FORCED != 0
    return TrackChoice("embedded", fmt.language.orEmpty().lowercase(), fmt.roleFlags or (if (forced) Int.MIN_VALUE else 0),
        fmt.label.orEmpty().takeUnless { it.contains('/') || it.contains('\\') }?.take(96).orEmpty())
}

internal fun <T> TrackChoice.match(tracks: List<T>, describe: (T) -> TrackChoice): T? {
    if ((language.isBlank() || language == "und") && label.isEmpty()) return null
    val possible = tracks.filter {
        val candidate = describe(it)
        origin == candidate.origin && language.equals(candidate.language,true) && role == candidate.role
    }
    return possible.singleOrNull { describe(it).label == label }
        ?: possible.singleOrNull()?.takeIf { language.isNotBlank() && language != "und" && label.isEmpty() }
}

internal class SeriesChoices(private val store: PovaStorage, private val key: String?) {
    private val data = runCatching { JSONObject(key?.let { store.getString(it,"{}") } ?: "{}") }.getOrElse { JSONObject() }
    val enabled get() = key != null
    val audio = TrackChoice.from(data.optJSONObject("audio"))
    val text = TrackChoice.from(data.optJSONObject("text"))
    val speed get() = data.optInt("speed", -1).takeIf { it in 0..6 }
    fun speed(index: Int?) {
        if (key == null) return
        if (index == null) data.remove("speed") else data.put("speed", index)
        store.saveString(key, data.toString())
    }
    val delay = data.optInt("delay").coerceIn(-SubtitleTiming.LIMIT_MS,SubtitleTiming.LIMIT_MS)
    var manualText = false
    var manualAudio = false
    var pendingAudio: TrackChoice? = null
    var pendingText: TrackChoice? = null
    fun save(field: String, choice: TrackChoice?) {
        if (key == null) return
        data.put(field,choice?.json() as Any?)
        store.saveString(key,data.toString())
    }
    /** How the picture fills the screen: 0 fit, 1 fill, 2 zoom. Null follows Settings. */
    val picture get() = data.optInt("picture", -1).takeIf { it in 0..2 }
    fun picture(index: Int?) {
        if (key == null) return
        if (index == null) data.remove("picture") else data.put("picture", index)
        store.saveString(key, data.toString())
    }
    val drift = data.optDouble("drift", 0.0).takeIf { kotlin.math.abs(it) <= SubtitleTiming.LIMIT_DRIFT } ?: 0.0
    fun delay(ms: Int, drift: Double = 0.0) { if (key != null) store.saveString(key, data.put("delay", ms).put("drift", drift).toString()) }
    fun reset() {
        manualAudio = true
        manualText = true
        pendingAudio = null
        pendingText = null
        for (name in listOf("audio","text","delay","drift")) data.remove(name)
        if (key != null) store.saveString(key,data.toString())
    }
}
