package com.pova.ui.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.pova.ui.data.db.ChannelEntity
import com.pova.ui.data.db.LiveDatabase
import com.pova.ui.data.db.ProgrammeEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.TimeUnit

/** A list of channels somebody added. [url] is empty when it came from a file. */
data class Playlist(
    val id: String, val name: String, val url: String,
    /** The guide somebody typed in. Empty means: the one the playlist names, [foundGuide]. */
    val guideUrl: String = "", val foundGuide: String = "",
    val channels: Int = 0, val groups: Int = 0, val updatedAt: Long = 0L, val guideAt: Long = 0L,
) {
    val guide: String get() = guideUrl.ifBlank { foundGuide }
}

data class LiveChannel(
    /** Stays the same when the playlist is fetched again, also when the addresses in it change. */
    val key: String,
    val playlist: String, val name: String, val group: String, val logo: String?, val url: String, val headers: Map<String, String>, val guideId: String,
) {
    /** As the player and the rest of the app know it. */
    fun asTitle() = CatalogItem(
        "live:$key", "channel", name, logo, null, logoUrl = logo, posterShape = "landscape", description = "", year = "", rating = "",
        genres = listOf(group).filter { it.isNotBlank() }, addonName = "Live TV", addonBaseUrl = "",
    )

    fun source() = StreamSource(name, name, url, group.ifBlank { "Live TV" }, headers)
}

/** Fetches playlists and guides, and keeps what they say. */
class LiveTv(private val context: Context, private val storage: PovaStorage, private val db: LiveDatabase) {
    private val dao = db.live()
    private val files get() = File(context.noBackupFilesDir, "playlists")
    private val client by lazy {
        OkHttpClient.Builder().connectTimeout(12, TimeUnit.SECONDS).readTimeout(40, TimeUnit.SECONDS).callTimeout(5, TimeUnit.MINUTES).build()
    }

    fun playlists(): List<Playlist> = runCatching {
        JSONArray(storage.getString(PLAYLISTS, "[]")).objects().map {
            Playlist(
                it.getString("id"), it.getString("name"), it.optString("url"), it.optString("guide"), it.optString("foundGuide"),
                it.optInt("channels"), it.optInt("groups"), it.optLong("updatedAt"), it.optLong("guideAt"),
            )
        }
    }.getOrDefault(emptyList())

    fun save(playlists: List<Playlist>) = storage.saveString(
        PLAYLISTS,
        JSONArray(playlists.map {
            JSONObject().put("id", it.id).put("name", it.name).put("url", it.url).put("guide", it.guideUrl).put("foundGuide", it.foundGuide)
                .put("channels", it.channels).put("groups", it.groups).put("updatedAt", it.updatedAt).put("guideAt", it.guideAt)
        }).toString(),
    )

    suspend fun channels(): List<LiveChannel> = withContext(Work.heavy) { dao.channels().map { it.toChannel() } }

    /** Keeps a copy, because the file itself may be moved or deleted. */
    suspend fun keepFile(id: String, from: Uri) = withContext(Dispatchers.IO) {
        files.mkdirs()
        val input = context.contentResolver.openInputStream(from) ?: throw IOException("Couldn't open this file")
        input.use { source -> File(files, id).outputStream().use { source.copyTo(it) } }
        Unit
    }

    /** Reads the playlist again. What was there stays when it cannot be read or has no channels. */
    suspend fun refresh(playlist: Playlist): Playlist {
        val rows = ArrayList<ChannelEntity>()
        val times = HashMap<String, Int>()
        val result = open(playlist) { input ->
            M3u.read(input.bufferedReader()) { entry ->
                val plain = entry.guideId.ifBlank { entry.name } + "|" + entry.name
                val again = times.merge(plain, 1, Int::plus)!!
                rows += ChannelEntity(
                    playlist.id, rows.size, playlist.id + "|" + plain + if (again > 1) "#$again" else "", entry.name, entry.group, entry.logo, entry.url,
                    entry.headers.entries.joinToString("\n") { "${it.key}: ${it.value}" }, entry.guideId.ifBlank { "~" + plainChannelName(entry.name) },
                )
            }
        }
        if (rows.isEmpty()) throw IOException(if (result.films > 0) "This playlist has films but no channels" else "This playlist has no channels")
        db.withTransaction {
            dao.clearChannels(playlist.id)
            rows.chunked(500).forEach { dao.putChannels(it) }
        }
        return playlist.copy(
            foundGuide = result.guideUrl.orEmpty(), channels = rows.size, groups = rows.map { it.groupName }.filter { it.isNotBlank() }.distinct().size,
            updatedAt = System.currentTimeMillis(),
        )
    }

    /** Fetches the guide for the channels of [playlist]: from a little before now to the end of the day after tomorrow. */
    suspend fun refreshGuide(playlist: Playlist, now: Long = System.currentTimeMillis()): Playlist {
        val byId = HashMap<String, String>()
        val byName = HashMap<String, String>()
        dao.channels(playlist.id).forEach {
            byId.putIfAbsent(it.guideId.lowercase(), it.guideId)
            byName.putIfAbsent(plainChannelName(it.name), it.guideId)
        }
        val to = java.time.LocalDate.now().plusDays(3).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val taken = HashSet<String>()
        val packed = File.createTempFile("guide", null, context.cacheDir)
        try {
            // First the whole file: a slow server must not hold the database up, and half a guide must not replace a good one.
            fetch(playlist.guide) { input -> packed.outputStream().use { input.copyTo(it) } }
            withContext(Dispatchers.IO) {
                db.withTransaction {
                    dao.clearProgrammes(playlist.id)
                    val waiting = ArrayList<ProgrammeEntity>()
                    packed.inputStream().use { input ->
                        Xmltv.read(
                            input, now - 30 * 60_000L, to,
                            idFor = { id, names -> (byId[id.lowercase()] ?: names.firstNotNullOfOrNull { byName[plainChannelName(it)] })?.takeIf(taken::add) },
                        ) {
                            waiting += ProgrammeEntity(playlist.id, it.guideId, it.start, it.end, it.title, it.about, it.picture, it.event?.name.orEmpty())
                            if (waiting.size >= 500) { dao.putProgrammes(waiting); waiting.clear() }
                        }
                    }
                    dao.putProgrammes(waiting)
                }
            }
        } finally {
            packed.delete()
        }
        return playlist.copy(guideAt = now)
    }

    suspend fun remove(playlist: Playlist) {
        db.withTransaction { dao.clearChannels(playlist.id); dao.clearProgrammes(playlist.id) }
        withContext(Dispatchers.IO) { File(files, playlist.id).delete() }
    }

    suspend fun upNext(channel: LiveChannel, now: Long): List<Programme> = dao.upNext(channel.playlist, channel.guideId, now).map { it.toProgramme() }
    suspend fun between(channel: LiveChannel, from: Long, to: Long): List<Programme> = dao.between(channel.playlist, channel.guideId, from, to).map { it.toProgramme() }
    /** The events that are on now, with the first channel that shows each. The order is that of the channels. */
    suspend fun eventsNow(channels: List<LiveChannel>, now: Long): List<LiveEvent> {
        val found = dao.eventsNow(now)
        if (found.isEmpty()) return emptyList()
        return withContext(Work.heavy) {
            val on = found.associateBy { it.playlist to it.guideId }
            // Playlists have most channels several times, in other sizes.
            channels.mapNotNull { channel -> on[channel.playlist to channel.guideId]?.toProgramme()?.let { show -> show.event?.let { LiveEvent(channel, show, it) } } }
                .distinctBy { Triple(it.programme.title.lowercase(), it.programme.start, it.programme.end) }.take(MOST_EVENTS)
        }
    }

    fun favourites(profile: String): List<String> = strings("live_favourites|$profile")
    fun saveFavourites(profile: String, keys: List<String>) = storage.saveString("live_favourites|$profile", JSONArray(keys).toString())
    fun group(profile: String) = storage.getString("live_group|$profile", "All")
    fun saveGroup(profile: String, group: String) = storage.saveString("live_group|$profile", group)
    fun last(profile: String): String = storage.getString("live_last|$profile", "")
    fun saveLast(profile: String, key: String) = storage.saveString("live_last|$profile", key)
    fun recent(profile: String): List<String> = strings("live_recent|$profile")
    fun saveRecent(profile: String, keys: List<String>) = storage.saveString("live_recent|$profile", JSONArray(keys).toString())

    private suspend fun <T> open(playlist: Playlist, read: (InputStream) -> T): T =
        if (playlist.url.isBlank()) runInterruptible(Dispatchers.IO) { File(files, playlist.id).inputStream().use(read) } else fetch(playlist.url, read)

    private suspend fun <T> fetch(address: String, read: (InputStream) -> T): T {
        if (!isWebAddress(address)) throw IOException("The link must start with http:// or https://")
        val call = client.newCall(Request.Builder().url(address).header("User-Agent", "pova-android").build())
        return withContext(Dispatchers.IO) {
            // Reading blocks its thread, so somebody else has to hang up when the work is called off.
            val stopped = launch { try { awaitCancellation() } finally { call.cancel() } }
            try {
                call.execute().use { answer ->
                    if (!answer.isSuccessful) throw IOException("The server answered with ${answer.code}")
                    answer.body!!.byteStream().use(read)
                }
            } finally {
                stopped.cancel()
            }
        }
    }

    private fun strings(key: String) = runCatching { JSONArray(storage.getString(key, "[]")).let { all -> List(all.length()) { all.getString(it) } } }.getOrDefault(emptyList())

    private fun ChannelEntity.toChannel() = LiveChannel(
        channelKey, playlist, name, groupName, logo, url,
        headers.lines().filter { ": " in it }.associate { it.substringBefore(": ") to it.substringAfter(": ") }, guideId,
    )

    private fun ProgrammeEntity.toProgramme() = Programme(guideId, start, end, title, about, picture, EventKind.entries.firstOrNull { it.name == event })

    companion object {
        private const val PLAYLISTS = PLAYLISTS_KEY
        private const val MOST_EVENTS = 20
    }
}
