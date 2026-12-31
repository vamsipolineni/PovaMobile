package com.pova.ui.data

import android.net.Uri
import org.json.JSONObject

/** Which film or episode a download is, and the kind of source it came from. */
data class DownloadAbout(val item: CatalogItem, val videoId: String, val label: String, val taste: SourceTaste?) {
    internal fun sameVideo(other: DownloadAbout) = videoId == other.videoId && item.id == other.item.id &&
        item.type == other.item.type && (item.id.startsWith("tt") || item.addonBaseUrl == other.item.addonBaseUrl)

    val isEpisode: Boolean get() = item.isShow && videoId != item.id

    fun toJson(): String = JSONObject()
        .put("id", item.id).put("type", item.type).put("title", item.title).put("poster", item.posterUrl ?: "").put("background", item.backgroundUrl ?: "")
        .put("genres", item.genres.joinToString("|")).put("certification", item.certification).put("advisories", org.json.JSONArray(item.advisories))
        .put("addon", item.addonName).put("base", item.addonBaseUrl).put("imdb", item.imdbKey ?: "").put("video", videoId).put("label", label)
        .apply { taste?.let { put("from", it.addonName).put("source", it.name).put("quality", it.quality.name) } }
        .toString()

    companion object {
        fun of(raw: String): DownloadAbout? = runCatching {
            val o = JSONObject(raw)
            fun text(key: String) = o.optString(key).ifBlank { null }
            DownloadAbout(
                CatalogItem(
                    id = o.getString("id"), type = o.getString("type"), title = o.getString("title"), posterUrl = text("poster"),
                    backgroundUrl = text("background"), description = "", year = "", rating = "",
                    genres = o.optString("genres").split('|').filter { it.isNotBlank() }, addonName = o.optString("addon"),
                    addonBaseUrl = o.optString("base"), certification = o.optString("certification"), advisories = advisoryTags(o), imdbKey = text("imdb"),
                ),
                o.getString("video"), o.optString("label"),
                SourceQuality.entries.firstOrNull { it.name == o.optString("quality") }?.let { SourceTaste(o.optString("from"), o.optString("source"), it) },
            )
        }.getOrNull()
    }
}

/** The file type to save [source] as, or null when it is a live playlist rather than a file. */
fun downloadExtension(source: StreamSource): String? {
    val uri = Uri.parse(source.url ?: return null)
    val ext = uri.lastPathSegment.orEmpty().substringAfterLast('.', "").lowercase()
    if (uri.scheme !in listOf("https", "http") || ext in setOf("mpd", "m3u8", "m3u", "ism")) return null
    if (listOf("HLS", "DASH").any { source.name.contains(it, true) }) return null
    return ext.takeIf { it in listOf("mkv", "webm", "mov", "m4v", "mp4", "avi") } ?: "mp4"
}
