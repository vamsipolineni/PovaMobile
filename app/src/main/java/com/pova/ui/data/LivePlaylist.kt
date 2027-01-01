package com.pova.ui.data

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.InputStream
import java.net.URLDecoder
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.zip.GZIPInputStream

/** One channel as a playlist names it. */
data class PlaylistEntry(
    val name: String, val group: String, val logo: String?, val url: String, val headers: Map<String, String>, val guideId: String,
)

/** What a guide says about one channel at one time. Times are in milliseconds. */
data class Programme(val guideId: String, val start: Long, val end: Long, val title: String, val about: String = "", val picture: String? = null, val event: EventKind? = null) {
    fun progress(now: Long): Float = if (end <= start) 0f else ((now - start).toFloat() / (end - start)).coerceIn(0f, 1f)
}

/** Reads M3U playlists line by line, because some hold tens of thousands of channels. */
object M3u {
    class Result(val guideUrl: String?, val channels: Int, val films: Int)

    private val attribute = Regex("""([A-Za-z0-9_-]+)="([^"]*)"""")
    private val film = Regex("""(?i)\.(?:mp4|mkv|avi|mov|wmv|flv|webm|m4v)$""")

    /** Films and episodes are left out: they are not channels. [found] gets each channel in the order of the list. */
    fun read(lines: BufferedReader, found: (PlaylistEntry) -> Unit): Result {
        var guide: String? = null
        var channels = 0
        var films = 0
        var isPlaylist = false
        var name = ""
        var facts = emptyMap<String, String>()
        var groupLine = ""
        val headers = linkedMapOf<String, String>()
        fun forget() { name = ""; facts = emptyMap(); groupLine = ""; headers.clear() }
        while (true) {
            val line = (lines.readLine() ?: break).trim().removePrefix("\uFEFF")
            when {
                line.isEmpty() -> Unit
                line.startsWith("#EXTM3U", true) -> {
                    isPlaylist = true
                    val head = attributes(line)
                    guide = guide ?: (head["url-tvg"] ?: head["x-tvg-url"] ?: head["tvg-url"])?.split(',')?.map { it.trim() }?.firstOrNull(::isWebAddress)
                }
                line.startsWith("#EXTINF", true) -> {
                    isPlaylist = true
                    forget()
                    facts = attributes(line)
                    name = nameOf(line)
                }
                line.startsWith("#EXTGRP:", true) -> groupLine = line.substring(8).trim()
                line.startsWith("#EXTVLCOPT:", true) -> {
                    val (key, value) = line.substring(11).split('=', limit = 2).let { it[0].trim().lowercase() to it.getOrElse(1) { "" }.trim() }
                    if (value.isNotEmpty()) when (key) {
                        "http-user-agent" -> headers["User-Agent"] = value
                        "http-referrer", "http-referer" -> headers["Referer"] = value
                        "http-origin" -> headers["Origin"] = value
                    }
                }
                line.startsWith("#") -> Unit
                // Anything else is an address. Without the line above it, this is not a list of channels but one stream.
                name.isEmpty() && facts.isEmpty() -> Unit
                else -> {
                    val address = line.substringBefore('|')
                    if (line.contains('|')) line.substringAfter('|').split('&').forEach { part ->
                        val key = when (part.substringBefore('=').trim().lowercase()) { "user-agent" -> "User-Agent"; "referer", "referrer" -> "Referer"; "origin" -> "Origin"; else -> null }
                        val value = runCatching { URLDecoder.decode(part.substringAfter('=', ""), "UTF-8") }.getOrDefault("")
                        if (key != null && value.isNotBlank()) headers[key] = value
                    }
                    val path = address.substringBefore('?')
                    when {
                        !isWebAddress(address) -> Unit
                        film.containsMatchIn(path) || "/movie/" in path || "/series/" in path -> films++
                        else -> {
                            channels++
                            found(
                                PlaylistEntry(
                                    name.ifBlank { facts["tvg-name"].orEmpty() }.ifBlank { "Channel $channels" },
                                    (facts["group-title"].orEmpty().ifBlank { groupLine }).substringBefore(';').trim(),
                                    facts["tvg-logo"]?.takeIf(::isWebAddress), address, headers.toMap(), facts["tvg-id"].orEmpty().trim(),
                                ),
                            )
                        }
                    }
                    forget()
                }
            }
        }
        require(isPlaylist) { "This is not a playlist" }
        return Result(guide, channels, films)
    }

    private fun attributes(line: String) = attribute.findAll(line).associate { it.groupValues[1].lowercase() to it.groupValues[2] }

    /** The name follows the first comma that is not inside quotes. */
    private fun nameOf(line: String): String {
        var quoted = false
        line.forEachIndexed { at, letter ->
            if (letter == '"') quoted = !quoted
            else if (letter == ',' && !quoted) return line.substring(at + 1).trim()
        }
        return ""
    }
}

internal fun isWebAddress(text: String) = text.startsWith("http://", true) || text.startsWith("https://", true)

/** Names are written differently in a playlist and in its guide: "BBC One HD" and "bbc one". */
internal fun plainChannelName(name: String): String =
    name.lowercase().replace(Regex("""\b(?:hd|fhd|uhd|sd|4k|hevc|1080p|720p)\b|[\[(].*?[])]"""), " ").replace(Regex("""[^\p{L}\p{N}]+"""), "")

/** Reads XMLTV guides, plain or packed with gzip. They can hold weeks for thousands of channels, so only what is asked for is kept. */
object Xmltv {
    /**
     * [idFor] gives the id the app uses for a channel of the guide, from the guide's id and its names, or null for a channel nobody has.
     * [found] gets every programme that is on between [from] and [to].
     */
    suspend fun read(input: InputStream, from: Long, to: Long, idFor: (id: String, names: List<String>) -> String?, found: suspend (Programme) -> Unit) {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(unpacked(input), null)
        val ids = HashMap<String, String?>()
        while (true) {
            when (parser.next()) {
                XmlPullParser.END_DOCUMENT -> return
                XmlPullParser.START_TAG -> when (parser.name) {
                    "channel" -> {
                        val id = parser.getAttributeValue(null, "id").orEmpty()
                        val names = mutableListOf<String>()
                        parser.children { if (it == "display-name") names += parser.words() }
                        ids[id] = idFor(id, names)
                    }
                    "programme" -> {
                        val channel = parser.getAttributeValue(null, "channel").orEmpty()
                        val start = time(parser.getAttributeValue(null, "start"))
                        val end = time(parser.getAttributeValue(null, "stop"))
                        val id = if (channel in ids) ids[channel] else idFor(channel, emptyList()).also { ids[channel] = it }
                        if (id == null || start == null || end == null || end <= from || start >= to) continue
                        var title = ""
                        var about = ""
                        var picture: String? = null
                        val kinds = mutableListOf<String>()
                        var isLive = false
                        parser.children {
                            when (it) {
                                "title" -> parser.words().let { words -> if (title.isEmpty()) title = words }
                                "desc" -> parser.words().let { words -> if (about.isEmpty()) about = words.take(600) }
                                "category" -> kinds += parser.words()
                                "live" -> isLive = true
                                "icon" -> picture = picture ?: parser.getAttributeValue(null, "src")?.takeIf(::isWebAddress)
                            }
                        }
                        if (title.isNotEmpty()) found(Programme(id, start, end, title, about, picture, LiveEvents.kindOf(title, kinds, isLive)))
                    }
                }
            }
        }
    }

    /** "20261225203000 +0530". Without a zone it is universal time. */
    internal fun time(text: String?): Long? {
        val digits = text?.trim()?.takeWhile { it.isDigit() }?.takeIf { it.length >= 12 } ?: return null
        fun part(at: Int, size: Int) = digits.substring(at, at + size).toInt()
        val zone = text.trim().drop(digits.length).trim()
        return runCatching {
            LocalDateTime.of(part(0, 4), part(4, 2), part(6, 2), part(8, 2), part(10, 2), if (digits.length >= 14) part(12, 2) else 0)
                .toInstant(if (zone.matches(Regex("""[+-]\d{4}"""))) ZoneOffset.of(zone) else ZoneOffset.UTC).toEpochMilli()
        }.getOrNull()
    }

    private fun unpacked(input: InputStream): InputStream {
        val start = BufferedInputStream(input, 64 * 1024)
        start.mark(2)
        val packed = start.read() == 0x1f && start.read() == 0x8b
        start.reset()
        return if (packed) BufferedInputStream(GZIPInputStream(start, 64 * 1024), 64 * 1024) else start
    }

    /** Calls [on] for each tag directly inside the current one, and ends behind it. */
    private inline fun XmlPullParser.children(on: (String) -> Unit) {
        val outside = depth
        while (true) {
            val event = next()
            if (event == XmlPullParser.END_DOCUMENT || event == XmlPullParser.END_TAG && depth == outside) return
            if (event == XmlPullParser.START_TAG && depth == outside + 1) on(name)
        }
    }

    private fun XmlPullParser.words(): String {
        val inside = depth
        val text = StringBuilder()
        while (true) {
            val event = next()
            if (event == XmlPullParser.TEXT) text.append(this.text)
            if (event == XmlPullParser.END_DOCUMENT || event == XmlPullParser.END_TAG && depth == inside) return text.toString().trim()
        }
    }
}
