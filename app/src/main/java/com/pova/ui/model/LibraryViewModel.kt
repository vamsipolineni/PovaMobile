package com.pova.ui.model

import com.pova.ui.data.EpisodeItem
import com.pova.ui.data.WatchedEpisodes
import com.pova.ui.data.isShow
import com.pova.ui.data.hasName
import com.pova.ui.data.releaseDay
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import com.pova.ui.data.CatalogItem
import com.pova.ui.data.OwnLibrary
import com.pova.ui.data.PovaStorage
import com.pova.ui.data.sameTitle

/** From here on only the credits are left. */
internal fun isFinished(position: Long, duration: Long) = duration > 0L && position >= duration * 0.96f

/** Saved titles, Continue Watching, watched marks, lists and history of whoever is watching. */
class LibraryViewModel(private val storage: PovaStorage, profiles: ProfilesViewModel, session: AppSession) : ViewModel() {
    private val tap = session::tap
    private var toastMessage by session::toastMessage
    private val activeProfile by profiles::activeProfile
    // Real persistent Library & Continue Watching
    private val histories = androidx.compose.runtime.mutableStateMapOf<String,List<CatalogItem>>()
    val savedItems = mutableStateListOf<CatalogItem>()
    val watchedKeys = mutableStateListOf<String>()
    val continueWatching = mutableStateListOf<CatalogItem>()

    /** Work that ends with the app. A lookup that fails changes nothing. */
    internal fun launch(work: suspend () -> Unit) = viewModelScope.launch {
        try { work() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { android.util.Log.w("Library", "Lookup failed", e) }
    }

    private fun keepSaved() = storage.saveCatalogItems(storage.ownKey(PovaStorage.SAVED, activeProfile.id), savedItems)
    private fun keepProgress() = storage.saveCatalogItems(storage.ownKey(PovaStorage.PROGRESS, activeProfile.id), continueWatching)
    /** Pages that were opened, the last one first. */
    val opened = mutableStateListOf<CatalogItem>()
    fun noteOpened(item: CatalogItem) {
        if (item.isLive || !item.hasName || item.id.startsWith("download:")) return
        opened.removeAll { it.id == item.id && it.type == item.type }
        opened.add(0, item.copy(alternatives = emptyList()))
        while (opened.size > MOST_OPENED) opened.removeAt(opened.lastIndex)
        storage.saveCatalogItems(PovaStorage.opened(activeProfile.id), opened)
    }
    fun forgetOpened() { opened.clear(); storage.saveCatalogItems(PovaStorage.opened(activeProfile.id), emptyList()) }

    /** Titles this profile does not want to be offered, as "movie:tt1". */
    var hiddenPicks by mutableStateOf<Set<String>>(emptySet())
        private set
    fun hidePick(item: CatalogItem) { keepHidden(hiddenPicks + "${item.type}:${item.id}"); toastMessage = "You will not see it in recommendations again" }
    fun showHiddenPicks() { keepHidden(emptySet()); toastMessage = "Hidden recommendations are back" }
    private fun keepHidden(now: Set<String>) { hiddenPicks = now; storage.saveString(PovaStorage.hiddenPicks(activeProfile.id), now.joinToString("\n")) }

    /** Single episodes, by [WatchedEpisodes]. */
    var watchedEpisodes by mutableStateOf<Set<String>>(emptySet())
        private set
    private fun keepWatched() = storage.saveWatched(watchedKeys + watchedEpisodes, activeProfile.id)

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
        keepSaved()
    }

    /** Changes that came from Trakt or SIMKL. */
    fun mergeSaved(add: List<CatalogItem>, remove: List<CatalogItem>) {
        if (add.isEmpty() && remove.isEmpty()) return
        val gone = remove.map { it.type to it.id }.toSet()
        savedItems.removeAll { (it.type to it.id) in gone }
        savedItems.addAll(0, add.filterNot(::isSaved))
        keepSaved()
    }

    /** Writes the IMDb numbers that were found next to the saved titles, by type and id. */
    fun learnNumbers(found: Map<Pair<String, String>, String>) {
        if (found.isEmpty()) return
        savedItems.forEachIndexed { place, item -> found[item.type to item.id]?.let { savedItems[place] = item.copy(imdbKey = it) } }
        keepSaved()
    }

    fun mergeWatched(keys: List<String>) {
        val fresh = keys.toSet() - watchedKeys.toSet() - watchedEpisodes
        if (fresh.isEmpty()) return
        watchedKeys.addAll(fresh)
        keepWatched()
    }

    // Own lists
    val lists = mutableStateListOf<OwnList>()
    private val listItems = androidx.compose.runtime.mutableStateMapOf<String, List<CatalogItem>>()

    init {
        reload()
        profiles.onSwitch = ::reload
    }

    private fun saveLists() = storage.saveLists(lists, activeProfile.id)

    /** What [person] has, also when somebody else is watching. */
    fun of(person: String): OwnLibrary = if (person != activeProfile.id) storage.libraryOf(person)
        else OwnLibrary(savedItems.toList(), continueWatching.toList(), watchedKeys + watchedEpisodes, lists.toList(), listItems.toMap())

    /** As somebody's account has it. */
    fun replace(person: String, now: OwnLibrary) {
        storage.saveLibrary(person, now)
        if (person == activeProfile.id) reload()
    }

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
            forgetEpisodes(item)
            val remaining=viewingHistory().filterNot { it.sameTitle(item) }
            histories[activeProfile.id]=remaining
            storage.saveCatalogItems("premiere_history_" + activeProfile.id,remaining)
            toastMessage = "Marked as unwatched"
        } else {
            watchedKeys.add(k)
            recordViewing(item)
            continueWatching.removeAll { it.id == item.id && it.type == item.type }
            keepProgress()
            toastMessage = "Marked as watched"
        }
        keepWatched()
    }

    private fun forgetEpisodes(item: CatalogItem) {
        val names = WatchedEpisodes.shows(item)
        watchedEpisodes = watchedEpisodes.filterNotTo(HashSet()) { key -> names.any(key::startsWith) }
    }

    /** A show marked as a whole counts for all its episodes, until single ones are marked. */
    fun isEpisodeWatched(item: CatalogItem, season: Int, episode: Int): Boolean =
        WatchedEpisodes.has(watchedEpisodes, item, season, episode) || (isWatched(item) && !WatchedEpisodes.any(watchedEpisodes, item))

    /** Marks [episodes] out of [all] of a show. Continue Watching goes on with what is left. */
    fun markEpisodes(item: CatalogItem, episodes: List<EpisodeItem>, all: List<EpisodeItem>, watched: Boolean) {
        if (episodes.isEmpty()) return
        val today = java.time.LocalDate.now().toString()
        val before = if (isWatched(item) && !WatchedEpisodes.any(watchedEpisodes, item)) all.filter { it.season > 0 && it.releaseDay.let { day -> day == null || day <= today } } else emptyList()
        val now = watchedEpisodes + before.map { WatchedEpisodes.key(item, it.season, it.episode) }
        val names = WatchedEpisodes.shows(item)
        val gone = episodes.flatMapTo(HashSet()) { ep -> names.map { it + "${ep.season}:${ep.episode}" } }
        watchedEpisodes = if (watched) now + episodes.map { WatchedEpisodes.key(item, it.season, it.episode) } else now - gone
        if (!watched) watchedKeys.remove("${item.type}:${item.id}")
        else {
            recordViewing(item)
            val place = continueWatching.indexOfFirst { it.id == item.id && it.type == item.type }
            val at = continueWatching.getOrNull(place)?.lastEpisodeId
            if (at != null && episodes.any { it.id == at }) {
                var next = com.pova.ui.data.nextEpisode(all, at, today)
                while (next != null && isEpisodeWatched(item, next.season, next.episode)) next = com.pova.ui.data.nextEpisode(all, next.id, today)
                if (next != null) continueWatching[place] = continueWatching[place].startingWith(next) else continueWatching.removeAt(place)
                keepProgress()
            }
        }
        keepWatched()
        toastMessage = if (watched) "Marked as watched" else "Marked as unwatched"
    }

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

    fun updateContinueWatching(item: CatalogItem, episodeId: String?, episodeLabel: String?, posMs: Long, durMs: Long, next: EpisodeItem? = null) {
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
        val isDone = isFinished(posMs, durMs)
        // Saved every few seconds while the credits run: once is enough.
        if (isDone && next != null && continueWatching.firstOrNull()?.let { it.id == item.id && it.type == item.type && it.lastEpisodeId == next.id } == true) return
        if (isDone && item.isShow && episodeId != null) WatchedEpisodes.spot(episodeId, episodeLabel)?.let { spot ->
            val key = WatchedEpisodes.key(item, spot.season, spot.episode)
            // Of a show that is marked as a whole every episode counts already.
            if (key !in watchedEpisodes && !isEpisodeWatched(item, spot.season, spot.episode)) { watchedEpisodes = watchedEpisodes + key; keepWatched() }
        }
        continueWatching.removeAll { it.id == item.id && it.type == item.type }
        if (!isDone) continueWatching.add(0, updated) else if (next != null) continueWatching.add(0, item.startingWith(next))
        keepProgress()
    }

    /** The next episode of a show that was watched to the end, when it was found only afterwards. */
    fun continueWith(item: CatalogItem, next: EpisodeItem) {
        if (continueWatching.any { it.id == item.id && it.type == item.type }) return
        continueWatching.add(0, item.startingWith(next))
        keepProgress()
    }

    private fun CatalogItem.startingWith(next: EpisodeItem) = copy(
        lastEpisodeId = next.id, lastEpisodeLabel = "S${next.season} · E${next.episode} · ${next.title}", positionMs = 0L, durationMs = 0L, alternatives = emptyList(),
    )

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
        keepProgress()
        toastMessage = "Removed from Continue Watching"
    }

    /** Reads the library of whoever is watching now. */
    fun reload() {
        val own = storage.libraryOf(activeProfile.id)
        savedItems.clear()
        savedItems.addAll(own.saved)
        watchedKeys.clear()
        val (episodes, titles) = own.watched.partition(WatchedEpisodes::isEpisode)
        watchedKeys.addAll(titles)
        watchedEpisodes = episodes.toSet()
        continueWatching.clear()
        continueWatching.addAll(own.progress)
        lists.clear()
        lists.addAll(own.lists)
        listItems.clear()
        listItems.putAll(own.titles)
        histories.clear()
        opened.clear()
        opened.addAll(storage.loadCatalogItems(PovaStorage.opened(activeProfile.id)))
        hiddenPicks = storage.getString(PovaStorage.hiddenPicks(activeProfile.id), "").lines().filterTo(LinkedHashSet()) { it.isNotBlank() }
    }

    private companion object { const val MOST_OPENED = 20 }
}
