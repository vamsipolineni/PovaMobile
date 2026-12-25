package com.pova.ui.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.room.withTransaction
import com.pova.ui.data.db.AddonEntity
import com.pova.ui.data.db.CachedRowEntity
import com.pova.ui.data.db.PovaDatabase
import com.pova.ui.data.db.WatchTimeEntity
import com.pova.ui.data.db.WatchedEntity
import com.pova.ui.data.db.toEntity
import com.pova.ui.data.db.toItem
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/**
 * Settings live in SharedPreferences; titles, add-ons and watched marks live in Room.
 *
 * [hydrate] reads the library into memory once, before the first screen. Reads are then instant,
 * and writes update memory at once and reach the database in order, off the main thread.
 */
class PovaStorage(context: Context, private val db: PovaDatabase, scope: CoroutineScope) {
    private val prefs = context.getSharedPreferences("pova_prefs", Context.MODE_PRIVATE)
    /** Never part of a phone backup. */
    val privateFolder: java.io.File = context.noBackupFilesDir
    val photoFolder = com.pova.ui.components.ProfilePhoto.folder(context)
    private val library = db.library()
    private val watchTime = db.watchTime()
    private val shelves = ConcurrentHashMap<String, List<CatalogItem>>()
    @Volatile private var addons: List<InstalledAddon> = emptyList()
    @Volatile private var watched: List<String> = emptyList()
    private val writes = Channel<suspend () -> Unit>(Channel.UNLIMITED)

    init {
        scope.launch {
            for (write in writes) {
                runCatching { write() }.onFailure { android.util.Log.e("PovaStorage", "Write failed", it) }
            }
        }
    }

    suspend fun hydrate() {
        importLegacy()
        shelves.clear()
        library.libraryShelves().groupBy { it.shelf }.forEach { (key, rows) -> shelves[key] = rows.map { it.toItem() }.eachOnce() }
        addons = library.addons().mapNotNull { decodeAddons("[${it.json}]").firstOrNull() }
        watched = library.watched().map { it.titleKey }
    }

    /** Returns once every write made so far is in the database. */
    suspend fun flush() {
        val done = CompletableDeferred<Unit>()
        writes.send { done.complete(Unit) }
        done.await()
    }

    /** Moves lists that older versions (and their backups) kept as JSON preferences into Room. */
    private suspend fun importLegacy() {
        val moved = prefs.all.keys.filter(::isLibraryKey)
        if (moved.isEmpty()) return
        db.withTransaction {
            for (key in moved) {
                val raw = prefs.getString(key, null).orEmpty()
                when (key) {
                    ADDONS -> library.replaceAddons(addonRows(decodeAddons(raw)))
                    WATCH_TIME -> watchTime.replaceAll(decodeWatchTime(raw))
                    WATCHED -> library.replaceWatched(watchedRows(raw.split(",")))
                    else -> library.replaceShelf(key, decodeItems(raw).mapIndexed { i, item -> item.toEntity(key, i) })
                }
            }
        }
        // Only after the transaction committed.
        prefs.edit().apply { moved.forEach(::remove) }.commit()
    }

    private fun isLibraryKey(key: String) = key == ADDONS || key == WATCHED || key == WATCH_TIME ||
        key in setOf("saved_items", "cw_items", "daily_movies", "daily_previous") || key.startsWith("premiere_history_") || key.startsWith("list_")

    private fun addonRows(list: List<InstalledAddon>) =
        list.mapIndexed { i, addon -> AddonEntity(addon.manifestUrl, i, encodeAddons(listOf(addon)).getJSONObject(0).toString()) }

    private fun watchedRows(keys: List<String>) =
        keys.filter { it.isNotBlank() }.distinct().mapIndexed { i, key -> WatchedEntity(key, i) }

    fun loadWatched(): List<String> = watched

    fun addWatchTime(row: WatchTimeEntity) {
        if (row.watchedMs > 0L) writes.trySend { watchTime.add(row) }
    }

    /** Includes everything recorded so far. */
    suspend fun loadWatchTime(): List<WatchTimeEntity> {
        flush()
        return watchTime.all()
    }

    private fun encodeWatchTime(rows: List<WatchTimeEntity>) = JSONArray().apply {
        rows.forEach { row ->
            put(
                JSONObject().put("month", row.month).put("profileId", row.profileId).put("titleKey", row.titleKey)
                    .put("title", row.title).put("posterUrl", row.posterUrl ?: "").put("genres", row.genres).put("watchedMs", row.watchedMs),
            )
        }
    }

    private fun decodeWatchTime(raw: String): List<WatchTimeEntity> = runCatching {
        val rows = JSONArray(raw)
        List(rows.length()) { rows.getJSONObject(it) }.map { o ->
            WatchTimeEntity(
                o.getString("month"), o.getString("profileId"), o.getString("titleKey"), o.optString("title"),
                o.optString("posterUrl").takeIf { it.isNotBlank() }, o.optString("genres"), o.optLong("watchedMs"),
            )
        }
    }.getOrDefault(emptyList())

    fun saveWatched(keys: List<String>) {
        val snapshot = keys.toList()
        watched = snapshot
        writes.trySend { library.replaceWatched(watchedRows(snapshot)) }
    }

    /** Home rows from the last visit, keyed by add-on base URL and row key. */
    suspend fun loadCachedRows(): Map<Pair<String, String>, CatalogRow> =
        library.cachedRows().associate { row ->
            (row.baseUrl to row.rowKey) to
                CatalogRow(row.rowKey, row.title, library.shelf(rowShelf(row.baseUrl, row.rowKey)).map { it.toItem() }.eachOnce())
        }.filterValues { it.items.isNotEmpty() }

    fun saveCachedRow(baseUrl: String, row: CatalogRow) {
        val shelf = rowShelf(baseUrl, row.key)
        val items = row.items.mapIndexed { i, item -> item.toEntity(shelf, i) }
        writes.trySend {
            library.saveCachedRow(CachedRowEntity(baseUrl, row.key, row.title, System.currentTimeMillis()), shelf, items)
        }
    }

    /** Forgets cached rows of add-ons that are no longer installed. */
    fun pruneCachedRows(installed: Set<String>) {
        writes.trySend {
            library.cachedRows().filter { it.baseUrl !in installed }
                .forEach { library.dropCachedRow(it, rowShelf(it.baseUrl, it.rowKey)) }
        }
    }

    private fun rowShelf(baseUrl: String, rowKey: String) = "row|$baseUrl|$rowKey"

    fun saveString(key: String, value: String) = prefs.edit().putString(key, value).apply()
    fun getString(key: String, default: String): String = prefs.getString(key, default) ?: default

    fun saveBool(key: String, value: Boolean) = prefs.edit().putBoolean(key, value).apply()
    fun getBool(key: String, default: Boolean): Boolean = prefs.getBoolean(key, default)

    fun saveAddons(list: List<InstalledAddon>) {
        val snapshot = list.toList()
        addons = snapshot
        writes.trySend { library.replaceAddons(addonRows(snapshot)) }
    }

    fun loadAddons(): List<InstalledAddon> = addons

    private fun encodeAddons(addons: List<InstalledAddon>): JSONArray {
        val arr = JSONArray()
        addons.forEach { a ->
            val obj = JSONObject().apply {
                put("id", a.id)
                put("name", a.name)
                put("description", a.description)
                put("manifestUrl", a.manifestUrl)
                put("baseUrl", a.baseUrl)
                put("version", a.version)
                put("types", JSONArray(a.types))
                put("resources", JSONArray(a.resources))
                put("enabled", a.enabled)
                put("configurable", a.configurable)
                put("configurationRequired", a.configurationRequired)
                put("disabledResources", JSONArray(a.disabledResources.toList()))
                put("disabledCatalogKeys", JSONArray(a.disabledCatalogKeys.toList()))
                val catArr = JSONArray()
                a.catalogs.forEach { c ->
                    catArr.put(
                        JSONObject().apply {
                            put("type", c.type)
                            put("id", c.id)
                            put("name", c.name)
                            put("supportsSearch", c.supportsSearch)
                            put("extraRequired", JSONArray(c.extraRequired))
                            put("defaultGenre", c.defaultGenre ?: "")
                        },
                    )
                }
                put("catalogs", catArr)
            }
            arr.put(obj)
        }
        return arr
    }

    private fun decodeAddons(raw: String): List<InstalledAddon> {
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val catArr = o.optJSONArray("catalogs") ?: JSONArray()
                    val cats = buildList {
                        for (j in 0 until catArr.length()) {
                            val c = catArr.optJSONObject(j) ?: continue
                            add(
                                AddonCatalog(
                                    type = c.optString("type", "movie"),
                                    id = c.optString("id", ""),
                                    name = c.optString("name", "Catalog"),
                                    supportsSearch = c.optBoolean("supportsSearch", false),
                                    extraRequired = c.optJSONArray("extraRequired").toList(),
                                    defaultGenre = c.optString("defaultGenre").takeIf { it.isNotBlank() },
                                ),
                            )
                        }
                    }
                    add(
                        InstalledAddon(
                            id = o.optString("id"),
                            name = o.optString("name"),
                            description = o.optString("description"),
                            manifestUrl = o.optString("manifestUrl"),
                            baseUrl = o.optString("baseUrl"),
                            version = o.optString("version", "1.0.0"),
                            types = o.optJSONArray("types").toList(),
                            resources = o.optJSONArray("resources").toList(),
                            catalogs = cats,
                            enabled = o.optBoolean("enabled", true),
                            configurable = o.optBoolean("configurable", false),
                            configurationRequired = o.optBoolean("configurationRequired", false),
                            disabledResources = o.optJSONArray("disabledResources").toList().map { it.lowercase() }.toSet(),
                            disabledCatalogKeys = o.optJSONArray("disabledCatalogKeys").toList().toSet(),
                        ),
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveCatalogItems(key: String, items: List<CatalogItem>) {
        val snapshot = items.eachOnce()
        shelves[key] = snapshot
        writes.trySend { library.replaceShelf(key, snapshot.mapIndexed { i, item -> item.toEntity(key, i) }) }
    }

    fun loadCatalogItems(key: String): List<CatalogItem> = shelves[key].orEmpty()

    private fun encodeItems(items: List<CatalogItem>): JSONArray {
        val arr = JSONArray()
        items.forEach { it ->
            arr.put(
                JSONObject().apply {
                    put("id", it.id)
                    put("type", it.type)
                    put("title", it.title)
                    put("posterUrl", it.posterUrl ?: "")
                    put("backgroundUrl", it.backgroundUrl ?: "")
                    put("logoUrl", it.logoUrl ?: "")
                    put("posterShape", it.posterShape)
                    put("description", it.description)
                    put("year", it.year)
                    put("rating", it.rating)
                    put("genres", JSONArray(it.genres))
                    put("addonName", it.addonName)
                    put("addonBaseUrl", it.addonBaseUrl)
                    put("runtime", it.runtime)
                    put("country", it.country)
                    put("language", it.language)
                    put("status", it.status)
                    put("awards", it.awards)
                    put("certification", it.certification)
                    put("imdbKey", it.imdbKey ?: "")
                    put("lastEpisodeId", it.lastEpisodeId ?: "")
                    put("lastEpisodeLabel", it.lastEpisodeLabel ?: "")
                    put("positionMs", it.positionMs)
                    put("durationMs", it.durationMs)
                },
            )
        }
        return arr
    }

    private fun decodeItems(raw: String): List<CatalogItem> {
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        CatalogItem(
                            id = o.optString("id"),
                            type = o.optString("type", "movie"),
                            title = o.optString("title"),
                            posterUrl = o.optString("posterUrl").takeIf { it.isNotBlank() },
                            backgroundUrl = o.optString("backgroundUrl").takeIf { it.isNotBlank() },
                            logoUrl = o.optString("logoUrl").takeIf { it.isNotBlank() },
                            posterShape = o.optString("posterShape", "poster").ifBlank { "poster" },
                            description = o.optString("description"),
                            year = o.optString("year"),
                            rating = o.optString("rating"),
                            genres = o.optJSONArray("genres").toList(),
                            addonName = o.optString("addonName"),
                            addonBaseUrl = o.optString("addonBaseUrl"),
                            runtime = o.optString("runtime"),
                            country = o.optString("country"),
                            language = o.optString("language"),
                            status = o.optString("status"),
                            awards = o.optString("awards"),
                            certification = o.optString("certification"),
                            imdbKey = o.optString("imdbKey").takeIf { it.isNotBlank() },
                            lastEpisodeId = o.optString("lastEpisodeId").takeIf { it.isNotBlank() },
                            lastEpisodeLabel = o.optString("lastEpisodeLabel").takeIf { it.isNotBlank() },
                            positionMs = o.optLong("positionMs", 0L),
                            durationMs = o.optLong("durationMs", 0L),
                        ),
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveProfiles(profiles: List<Pair<String, Pair<String, Long>>>) {
        val arr = JSONArray()
        profiles.forEach { (id, nameColor) ->
            arr.put(
                JSONObject().apply {
                    put("id", id)
                    put("name", nameColor.first)
                    put("color", nameColor.second)
                },
            )
        }
        prefs.edit().putString("profiles_json", arr.toString()).apply()
    }

    fun loadProfiles(): List<Pair<String, Pair<String, Long>>> {
        val raw = prefs.getString("profiles_json", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(o.optString("id") to (o.optString("name") to o.optLong("color", 0xFF1A6ED8)))
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun exportBackupJson(excludeKeys: Set<String> = setOf("daily_token", "mdblist_api_key", "live_playlists") + PinLock.secrets + TraktAccount.secrets): String {
        val prefsObj = JSONObject()
        prefs.all.forEach { (key, value) ->
            if (key in excludeKeys || value == null) return@forEach
            val entry = JSONObject()
            when (value) {
                is Boolean -> entry.put("type", "bool").put("value", value)
                is Int -> entry.put("type", "int").put("value", value)
                is Long -> entry.put("type", "long").put("value", value)
                is Float -> entry.put("type", "float").put("value", value.toDouble())
                is String -> entry.put("type", "string").put("value", value)
                is Set<*> -> entry.put("type", "set").put("value", JSONArray(value.filterIsInstance<String>()))
            }
            if (entry.has("type")) prefsObj.put(key, entry)
        }
        // Library lists keep the format of earlier backups, so files work in both directions.
        fun putList(key: String, value: String) = prefsObj.put(key, JSONObject().put("type", "string").put("value", value))
        shelves.forEach { (key, items) -> putList(key, encodeItems(items).toString()) }
        putList(ADDONS, encodeAddons(addons).toString())
        putList(WATCHED, watched.joinToString(","))
        putList(WATCH_TIME, encodeWatchTime(loadWatchTime()).toString())
        return JSONObject()
            .put("app", "pova")
            .put("version", 1)
            .put("exportedAt", System.currentTimeMillis())
            .put("prefs", prefsObj)
            .toString(2)
    }

    suspend fun importBackupJson(raw: String): Int {
        val root = JSONObject(raw)
        if (root.optString("app") != "pova") return -1
        val prefsObj = root.optJSONObject("prefs") ?: return -1
        val editor = prefs.edit()
        var count = 0
        val keys = prefsObj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val entry = prefsObj.optJSONObject(key) ?: continue
            when (entry.optString("type")) {
                "bool" -> { editor.putBoolean(key, entry.optBoolean("value")); count++ }
                "int" -> { editor.putInt(key, entry.optInt("value")); count++ }
                "long" -> { editor.putLong(key, entry.optLong("value")); count++ }
                "float" -> { editor.putFloat(key, entry.optDouble("value").toFloat()); count++ }
                "string" -> { editor.putString(key, entry.optString("value")); count++ }
                "set" -> {
                    val arr = entry.optJSONArray("value")
                    val set = mutableSetOf<String>()
                    if (arr != null) for (i in 0 until arr.length()) set.add(arr.optString(i))
                    editor.putStringSet(key, set)
                    count++
                }
            }
        }
        editor.commit()
        flush()
        hydrate()
        return count
    }

    private fun JSONArray?.toList(): List<String> {
        if (this == null) return emptyList()
        return buildList {
            for (i in 0 until length()) {
                optString(i).takeIf { it.isNotBlank() }?.let { add(it) }
            }
        }
    }

    companion object {
        private const val ADDONS = "addons_json"
        private const val WATCHED = "watched_keys"
        private const val WATCH_TIME = "watch_time"

        fun isNetworkAvailable(context: Context): Boolean {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
            val net = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(net) ?: return false
            return isOnline(caps)
        }

        fun isOnline(caps: NetworkCapabilities): Boolean =
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }
}
