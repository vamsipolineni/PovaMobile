@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
package com.pova.ui.player

import androidx.media3.common.Tracks
import com.pova.ui.data.CatalogItem
import com.pova.ui.data.PovaStorage
import org.json.JSONObject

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
    fun delay(ms: Int) { if (key != null) store.saveString(key,data.put("delay",ms).toString()) }
    fun reset() {
        manualAudio = true
        manualText = true
        pendingAudio = null
        pendingText = null
        for (name in listOf("audio","text","delay")) data.remove(name)
        if (key != null) store.saveString(key,data.toString())
    }
}
