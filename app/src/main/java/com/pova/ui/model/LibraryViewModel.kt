package com.pova.ui.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.pova.ui.data.CatalogItem
import com.pova.ui.data.PovaStorage
import com.pova.ui.data.sameTitle

/** Saved titles, Continue Watching, watched marks and each profile's history. */
class LibraryViewModel(private val storage: PovaStorage, profiles: ProfilesViewModel, session: AppSession) : ViewModel() {
    private val tap = session::tap
    private var toastMessage by session::toastMessage
    private val activeProfile by profiles::activeProfile
    // Real persistent Library & Continue Watching
    val savedItems = mutableStateListOf<CatalogItem>().apply {
        addAll(storage.loadCatalogItems("saved_items"))
    }
    val watchedKeys = mutableStateListOf<String>().apply { addAll(storage.loadWatched()) }
    val continueWatching = mutableStateListOf<CatalogItem>().apply {
        addAll(storage.loadCatalogItems("cw_items").filterNot { it.isLive })
    }

    fun toggleSaved(item: CatalogItem) {
        tap()
        val idx = savedItems.indexOfFirst { it.id == item.id && it.type == item.type }
        if (idx >= 0) {
            savedItems.removeAt(idx)
            toastMessage = "Removed ${item.title} from Saved"
        } else {
            savedItems.add(0, item)
            toastMessage = "Saved ${item.title} to Library"
        }
        storage.saveCatalogItems("saved_items", savedItems)
    }

    /** Changes that came from Trakt. */
    fun mergeSaved(add: List<CatalogItem>, remove: List<CatalogItem>) {
        if (add.isEmpty() && remove.isEmpty()) return
        val gone = remove.map { it.type to it.id }.toSet()
        savedItems.removeAll { (it.type to it.id) in gone }
        savedItems.addAll(0, add.filterNot(::isSaved))
        storage.saveCatalogItems("saved_items", savedItems)
    }

    fun mergeWatched(keys: List<String>) {
        val fresh = keys.toSet() - watchedKeys.toSet()
        if (fresh.isEmpty()) return
        watchedKeys.addAll(fresh)
        storage.saveWatched(watchedKeys)
    }

    // Own lists
    val lists = mutableStateListOf<OwnList>()
    private val listItems = androidx.compose.runtime.mutableStateMapOf<String, List<CatalogItem>>()

    init {
        loadLists()
    }

    private fun loadLists() {
        val saved = runCatching {
            val rows = org.json.JSONArray(storage.getString("own_lists", "[]"))
            List(rows.length()) { rows.getJSONObject(it) }.map { OwnList(it.getString("id"), it.getString("name")) }
        }.getOrDefault(emptyList())
        lists.clear()
        lists.addAll(saved)
        listItems.clear()
        saved.forEach { listItems[it.id] = storage.loadCatalogItems("list_" + it.id) }
    }

    private fun saveLists() = storage.saveString(
        "own_lists", org.json.JSONArray(lists.map { org.json.JSONObject().put("id", it.id).put("name", it.name) }).toString(),
    )

    fun itemsOf(list: OwnList): List<CatalogItem> = listItems[list.id].orEmpty()
    fun isIn(list: OwnList, item: CatalogItem) = itemsOf(list).any { it.id == item.id && it.type == item.type }

    /** Null when the name is empty or already used. */
    fun createList(name: String): OwnList? {
        val clean = name.trim().take(40)
        if (clean.isEmpty()) return null
        if (lists.any { it.name.equals(clean, true) }) {
            toastMessage = "You already have a list with that name"
            return null
        }
        return OwnList("l" + System.currentTimeMillis(), clean).also { lists.add(it); listItems[it.id] = emptyList(); saveLists() }
    }

    fun renameList(list: OwnList, name: String) {
        val clean = name.trim().take(40)
        val index = lists.indexOfFirst { it.id == list.id }
        if (clean.isEmpty() || index < 0) return
        lists[index] = list.copy(name = clean)
        saveLists()
    }

    fun deleteList(list: OwnList) {
        lists.removeAll { it.id == list.id }
        listItems.remove(list.id)
        storage.saveCatalogItems("list_" + list.id, emptyList())
        saveLists()
        toastMessage = "Deleted ${list.name}"
    }

    fun toggleInList(list: OwnList, item: CatalogItem) {
        tap()
        val before = itemsOf(list)
        val without = before.filterNot { it.id == item.id && it.type == item.type }
        val after = if (without.size < before.size) without else listOf(item.copy(alternatives = emptyList())) + before
        listItems[list.id] = after
        storage.saveCatalogItems("list_" + list.id, after)
    }

    fun isSaved(item: CatalogItem): Boolean = savedItems.any { it.id == item.id && it.type == item.type }

    fun isWatched(item: CatalogItem): Boolean = watchedKeys.contains("${item.type}:${item.id}")

    fun toggleWatched(item: CatalogItem) {
        val k = "${item.type}:${item.id}"
        if (watchedKeys.contains(k)) {
            watchedKeys.remove(k)
            val remaining=viewingHistory().filterNot { it.sameTitle(item) }
            histories[activeProfile.id]=remaining
            storage.saveCatalogItems("premiere_history_" + activeProfile.id,remaining)
            toastMessage = "Marked as unwatched"
        } else {
            watchedKeys.add(k)
            recordViewing(item)
            continueWatching.removeAll { it.id == item.id && it.type == item.type }
            storage.saveCatalogItems("cw_items", continueWatching)
            toastMessage = "Marked as watched"
        }
        storage.saveWatched(watchedKeys)
    }
    private val histories = androidx.compose.runtime.mutableStateMapOf<String,List<CatalogItem>>()

    fun viewingHistory(): List<CatalogItem> {
        val id=activeProfile.id
        return histories[id] ?: storage.loadCatalogItems("premiere_history_" + id)
    }

    private fun recordViewing(item: CatalogItem) {
        if (item.type.lowercase() !in listOf("movie","film","series","show")) return
        val id=activeProfile.id
        val recent = histories.getOrPut(id) { storage.loadCatalogItems("premiere_history_" + id) }
        if (recent.firstOrNull()?.sameTitle(item) == true) return
        val updated=listOf(item.copy(alternatives=emptyList())) + recent.filterNot { it.sameTitle(item) }.take(49)
        histories[id]=updated
        storage.saveCatalogItems("premiere_history_" + id, updated)
    }

    fun updateContinueWatching(item: CatalogItem, episodeId: String?, episodeLabel: String?, posMs: Long, durMs: Long) {
        // A download from before 1.4 does not say which title it is.
        if (item.id.startsWith("download:")) return
        // Television goes on without us: there is no place in it to come back to.
        if (item.isLive) return
        if (posMs >= 30000L && durMs > 0L) recordViewing(item)
        val updated = item.copy(
            lastEpisodeId = episodeId ?: item.lastEpisodeId,
            lastEpisodeLabel = episodeLabel ?: item.lastEpisodeLabel,
            positionMs = posMs,
            durationMs = durMs,
        )
        continueWatching.removeAll { it.id == item.id && it.type == item.type }
        if (durMs <= 0L || posMs < (durMs * 0.96f)) {
            continueWatching.add(0, updated)
        }
        storage.saveCatalogItems("cw_items", continueWatching)
    }

    /** Counts [ms] of real playing time towards this profile's year. */
    fun addWatchTime(item: CatalogItem, genres: List<String>, ms: Long) = storage.addWatchTime(
        com.pova.ui.data.db.WatchTimeEntity(
            month = java.time.YearMonth.now().toString(), profileId = activeProfile.id, titleKey = "${item.type}:${item.id}",
            title = item.title, posterUrl = item.posterUrl ?: item.backgroundUrl,
            genres = genres.map { it.replace(",", " ").trim() }.filter { it.isNotBlank() }.distinct().take(5).joinToString(","), watchedMs = ms,
        ),
    )

    fun removeFromContinueWatching(item: CatalogItem) {
        continueWatching.removeAll { it.id == item.id && it.type == item.type }
        storage.saveCatalogItems("cw_items", continueWatching)
        toastMessage = "Removed from Continue Watching"
    }

    // As somebody's account has them.
    fun replaceSaved(items: List<CatalogItem>) {
        savedItems.clear()
        savedItems.addAll(items)
        storage.saveCatalogItems("saved_items", savedItems)
    }

    fun replaceProgress(items: List<CatalogItem>) {
        continueWatching.clear()
        continueWatching.addAll(items.filterNot { it.isLive })
        storage.saveCatalogItems("cw_items", continueWatching)
    }

    fun replaceWatched(keys: List<String>) {
        watchedKeys.clear()
        watchedKeys.addAll(keys)
        storage.saveWatched(watchedKeys)
    }

    fun replaceLists(all: Map<OwnList, List<CatalogItem>>) {
        lists.filter { old -> all.keys.none { it.id == old.id } }.forEach { storage.saveCatalogItems("list_" + it.id, emptyList()) }
        lists.clear()
        lists.addAll(all.keys)
        listItems.clear()
        all.forEach { (list, items) -> listItems[list.id] = items; storage.saveCatalogItems("list_" + list.id, items) }
        saveLists()
    }

    fun reload() {
        savedItems.clear()
        savedItems.addAll(storage.loadCatalogItems("saved_items"))
        watchedKeys.clear()
        watchedKeys.addAll(storage.loadWatched())
        continueWatching.clear()
        continueWatching.addAll(storage.loadCatalogItems("cw_items").filterNot { it.isLive })
        histories.clear()
        loadLists()
    }
}
