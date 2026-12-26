package com.pova.ui.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pova.ui.data.AddonRepository
import com.pova.ui.data.CatalogItem
import com.pova.ui.data.CatalogRow
import com.pova.ui.data.CinemetaEnricher
import com.pova.ui.data.InstalledAddon
import com.pova.ui.data.PovaStorage
import com.pova.ui.data.catalogRowTitle
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** Installed add-ons and the Home rows and hero built from them. */
class CatalogViewModel(private val storage: PovaStorage, private val settings: SettingsViewModel, search: SearchViewModel, session: AppSession) : ViewModel() {
    private var toastMessage by session::toastMessage
    private val isOffline by session::isOffline
    private val installedAddons = session.installedAddons
    private val searchResults = search.searchResults
    private val heroSourceRowKeys = settings.heroSourceRowKeys
    private val heroTmdbFiltersRaw by settings::heroTmdbFiltersRaw
    private val tmdbMasterEnabled by settings::tmdbMasterEnabled
    private val tmdbArtworkEnabled by settings::tmdbArtworkEnabled
    private val mdblistMasterEnabled by settings::mdblistMasterEnabled
    private val mdblistApiKey by settings::mdblistApiKey
    private fun persistPrefs() = settings.persistPrefs()

    val extras = HomeExtras(storage, settings)
    var loadedTmdbHeroFilterKey by mutableStateOf("")
    val enrichedHeroKeys = mutableSetOf<String>()
    var isLoadingHome by mutableStateOf(false)
    var addonError by mutableStateOf<String?>(null)
    val catalogRows = mutableStateListOf<CatalogRow>()
    val heroItems = mutableStateListOf<CatalogItem>()
    var heroIndex by mutableIntStateOf(0)
    val hasEnabledAddons: Boolean get() = installedAddons.any { it.enabled }

    suspend fun addAddonByUrl(rawUrl: String): Boolean {
        addonError = null
        return try {
            val addon = AddonRepository.fetchManifest(rawUrl)
            val index = installedAddons.indexOfFirst { it.manifestUrl == addon.manifestUrl }
            if (index < 0) installedAddons.add(addon) else {
                val previous = installedAddons[index]
                installedAddons[index] = addon.copy(disabledResources = previous.disabledResources,
                    disabledCatalogKeys = previous.disabledCatalogKeys)
                rowCache.keys.removeAll { it.first == previous.baseUrl }
            }
            storage.saveAddons(installedAddons)
            toastMessage = "Added ${addon.name}"
            syncCatalogs()
            true
        } catch (e: Exception) {
            addonError = "Could not load addon: ${e.message ?: "Invalid URL"}"
            false
        }
    }

    suspend fun refreshAddonManifest(addon: InstalledAddon) {
        try {
            val fresh = AddonRepository.fetchManifest(addon.manifestUrl).copy(enabled = addon.enabled)
            val idx = installedAddons.indexOfFirst { it.manifestUrl == addon.manifestUrl }
            if (idx >= 0) {
                val prev = installedAddons[idx]
                installedAddons[idx] = fresh.copy(
                    enabled = prev.enabled,
                    disabledResources = prev.disabledResources,
                    disabledCatalogKeys = prev.disabledCatalogKeys,
                )
                storage.saveAddons(installedAddons)
            }
            refreshHomeCatalogs()
            toastMessage = "Refreshed ${fresh.name}"
        } catch (e: Exception) {
            toastMessage = "Could not refresh ${addon.name}"
        }
    }
    private var catalogJob: kotlinx.coroutines.Job? = null
    private val rowCache = mutableMapOf<Pair<String, String>, CatalogRow>()

    fun syncCatalogs() {
        catalogJob?.cancel()
        catalogJob = viewModelScope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
            loadCatalogs(false)
        }
    }

    fun isAddonEnabled(baseUrl: String): Boolean {
        if (baseUrl.isBlank()) return true
        return installedAddons.any { it.enabled && it.baseUrl.equals(baseUrl, ignoreCase = true) }
    }

    private fun purgeAddonContent(baseUrl: String) {
        catalogRows.removeAll { row -> row.items.any { it.addonBaseUrl.equals(baseUrl, ignoreCase = true) } }
        heroItems.removeAll { it.addonBaseUrl.equals(baseUrl, ignoreCase = true) }
        enrichedHeroKeys.removeAll { it.startsWith("$baseUrl:") }
        searchResults.removeAll { it.addonBaseUrl.equals(baseUrl, ignoreCase = true) }
        if (heroIndex >= heroItems.size) heroIndex = 0
    }

    suspend fun toggleAddonEnabled(addon: InstalledAddon) {
        val idx = installedAddons.indexOfFirst { it.manifestUrl == addon.manifestUrl }
        if (idx >= 0) {
            val nowEnabled = !installedAddons[idx].enabled
            installedAddons[idx] = addon.copy(enabled = nowEnabled)
            storage.saveAddons(installedAddons)
            if (!nowEnabled) {
                purgeAddonContent(addon.baseUrl)
            }
            rowCache.clear()
            catalogRows.clear()
            if (heroTmdbFiltersRaw.isBlank()) {
                heroItems.clear()
                enrichedHeroKeys.clear()
                heroIndex = 0
            }
            syncCatalogs()
        }
    }

    suspend fun removeAddon(addon: InstalledAddon) {
        installedAddons.removeAll { it.manifestUrl == addon.manifestUrl }
        storage.saveAddons(installedAddons)
        purgeAddonContent(addon.baseUrl)
        toastMessage = "Removed ${addon.name}"
        syncCatalogs()
    }

    suspend fun moveAddon(index: Int, delta: Int) {
        val target = index + delta
        if (index !in installedAddons.indices || target !in installedAddons.indices) return
        val item = installedAddons.removeAt(index)
        installedAddons.add(target, item)
        storage.saveAddons(installedAddons)
        syncCatalogs()
    }

    fun toggleAddonResource(addon: InstalledAddon, resourceName: String) {
        val idx = installedAddons.indexOfFirst { it.manifestUrl == addon.manifestUrl }
        if (idx < 0) return
        val cur = installedAddons[idx]
        val key = resourceName.lowercase()
        val updatedSet = cur.disabledResources.toMutableSet().apply {
            if (!add(key)) remove(key)
        }
        installedAddons[idx] = cur.copy(disabledResources = updatedSet)
        storage.saveAddons(installedAddons)
        val nowOn = key !in updatedSet
        toastMessage = "${cur.name}: ${resourceName.replaceFirstChar { it.uppercase() }} ${if (nowOn) "enabled" else "disabled"}"
        if (key == "catalog") {
            if (!nowOn) {
                searchResults.removeAll { it.addonBaseUrl.equals(cur.baseUrl, true) }
                catalogRows.removeAll { row -> row.items.any { x -> x.addonBaseUrl.equals(cur.baseUrl, true) } }
            }
            rowCache.clear()
            syncCatalogs()
        }
    }

    fun applyHomeCatalogs(addon: InstalledAddon, selected: Set<String>) {
        val idx = installedAddons.indexOfFirst { it.manifestUrl == addon.manifestUrl }
        if (idx < 0) return
        val cur = installedAddons[idx]
        val keys = cur.homeCatalogs.map(cur::catalogKey).toSet()
        val disabled = (cur.disabledCatalogKeys - keys) + (keys - selected)
        if (disabled == cur.disabledCatalogKeys) return
        installedAddons[idx] = cur.copy(disabledCatalogKeys = disabled)
        storage.saveAddons(installedAddons)
        rowCache.clear()
        syncCatalogs()
    }
    val hasSelectedHomeCatalogs: Boolean get() = installedAddons.any {
        it.enabled && it.isResourceEnabled("catalog") && it.enabledCatalogCount > 0
    }

    suspend fun refreshHomeCatalogs() {
        catalogJob?.cancel()
        catalogJob = viewModelScope.launch { loadCatalogs(true) }
        catalogJob?.join()
    }

    private var restoredRows = false

    private suspend fun loadCatalogs(force: Boolean) {
        val installed = installedAddons.map { it.baseUrl }.toSet()
        rowCache.keys.removeAll { it.first !in installed }
        val active = installedAddons.filter { it.enabled }
        if (active.isEmpty()) {
            catalogRows.clear()
            heroItems.clear()
            searchResults.clear()
            addonError = null
            isLoadingHome = false
            return
        }
        isLoadingHome = true
        addonError = null
        val configWarnings = mutableListOf<String>()
        val jobs = buildList {
            for (addon in active) {
                if (!addon.isResourceEnabled("catalog") || addon.enabledCatalogCount == 0) continue
                if (addon.configurationRequired) {
                    configWarnings.add("${addon.name} requires configuration (API key) before returning content.")
                    continue
                }
                addon.homeCatalogs.filter(addon::isCatalogEnabled).forEach { cat ->
                    add(addon to cat)
                }
            }
        }
        val keys = jobs.map { (addon, cat) -> addon.baseUrl to addon.rowKey(cat) }
        val tmdbHeroActive = tmdbMasterEnabled &&
            storage.getString("daily_token", "").isNotBlank() &&
            heroTmdbFiltersRaw.isNotBlank()
        var lastPublishMs = 0L
        var publishedCount = 0
        fun publish(forceFlush: Boolean = false) {
            val now = android.os.SystemClock.elapsedRealtime()
            // New rows below a moving finger make the scroll stutter. They come when it rests.
            if (!forceFlush && publishedCount >= 2 && (homeMoving || (now - lastPublishMs) < 450L)) return
            val rows = keys.mapNotNull { rowCache[it] }.distinctBy { it.key }
            if (rows == catalogRows.toList() && heroItems.isNotEmpty()) return
            lastPublishMs = now
            publishedCount = rows.size
            catalogRows.clear()
            catalogRows.addAll(rows)
            if (!tmdbHeroActive) {
                val hero = buildHeroFromSources(rows, heroSourceRowKeys)
                if (hero.map { it.id } != heroItems.map { it.id } || hero.map { it.addonBaseUrl } != heroItems.map { it.addonBaseUrl }) {
                    heroItems.clear()
                    enrichedHeroKeys.clear()
                    heroItems.addAll(hero)
                    heroIndex = 0
                }
            }
        }
        if (!restoredRows) {
            restoredRows = true
            storage.pruneCachedRows(installed)
            storage.loadCachedRows().forEach { (key, row) -> if (key.first in installed) rowCache.putIfAbsent(key, row) }
        }
        // Restore enabled rows in manifest order before doing any network work.
        publish(forceFlush = true)
        val semaphore = Semaphore(4)
        val failedMessages = mutableListOf<String>()
        try {
            coroutineScope {
                jobs.forEachIndexed { i, (addon, cat) ->
                    val key = keys[i]
                    if (!force && key in rowCache) return@forEachIndexed
                    launch {
                        semaphore.withPermit {
                            try {
                                val titles = AddonRepository.fetchCatalog(addon, cat)
                                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                                if (titles.isEmpty()) rowCache.remove(key)
                                else {
                                    val row = CatalogRow(key.second, catalogRowTitle(addon.name, cat.name, cat.type), titles)
                                    if (rowCache[key] != row) {
                                        rowCache[key] = row
                                        storage.saveCachedRow(addon.baseUrl, row)
                                    }
                                }
                                publish(forceFlush = false)
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                failedMessages.add("${addon.name}: ${e.message ?: "Request failed"}")
                            }
                        }
                    }
                }
            }
            snapshotFlow { homeMoving }.first { !it }
        } finally {
            if (kotlinx.coroutines.currentCoroutineContext().isActive) {
                publish(forceFlush = true)
                isLoadingHome = false
            }
        }
        val newRows = catalogRows
        if (newRows.isEmpty() && configWarnings.isNotEmpty()) {
            addonError = configWarnings.distinct().joinToString("\n")
        } else if (newRows.isEmpty() && failedMessages.isNotEmpty()) {
            addonError = failedMessages.first().let { msg ->
                if (msg.contains("HTTP 500")) {
                    "$msg\n\nThis addon server returned an error (many addons like RPDB require a configured API key URL)."
                } else {
                    msg
                }
            }
        } else if (newRows.isEmpty() && jobs.isNotEmpty()) {
            addonError = "Enabled addons did not return any catalog items. Check addon URLs or configuration."
        } else if (configWarnings.isNotEmpty()) {
            addonError = configWarnings.distinct().joinToString(" ")
        }
        isLoadingHome = false
    }

    suspend fun enrichHeroItems(context: android.content.Context) {
        if (isOffline || heroItems.isEmpty()) return
        val activeTmdbToken = if (tmdbMasterEnabled) storage.getString("daily_token", "") else ""
        val activeMdbKey = if (mdblistMasterEnabled) mdblistApiKey else ""
        val snapshot = heroItems.toList()
        fun key(item: CatalogItem) = "${item.addonBaseUrl}:${item.type}:${item.id}"
        val waiting = snapshot.filter { key(it) !in enrichedHeroKeys }
        // The film on the screen first and the others together. One change for each answer made Home stutter for seconds.
        val first = snapshot.getOrNull(heroIndex)
        val (now, later) = waiting.partition { it === first }
        val permits = Semaphore(2)
        for (group in listOf(now, later)) {
            if (group.isEmpty()) continue
            val found = coroutineScope {
                group.map { item ->
                    async { permits.withPermit { item to CinemetaEnricher.enrichHero(context, item, activeTmdbToken, activeMdbKey, tmdbArtworkEnabled) } }
                }.awaitAll()
            }
            // Never under a finger that is moving the cards.
            snapshotFlow { heroHeld || homeHidden }.first { !it }
            Snapshot.withMutableSnapshot {
                for ((item, enriched) in found) {
                    if (!unclear(enriched)) enrichedHeroKeys.add(key(item))
                    val place = heroItems.indexOfFirst { it.id == item.id && it.type == item.type && it.addonBaseUrl == item.addonBaseUrl }
                    if (place >= 0 && enriched != heroItems[place]) heroItems[place] = enriched
                }
            }
        }
        // Some lists give only a name, and several films can have it. The add-on's own page has the year, so those are looked up once more.
        val names = waiting.mapTo(HashSet()) { key(it) }
        val (nowUnclear, laterUnclear) = heroItems.toList().filter { key(it) in names && unclear(it) }.partition { first != null && key(it) == key(first) }
        for (group in listOf(nowUnclear, laterUnclear)) {
            if (group.isEmpty()) continue
            val found = coroutineScope {
                group.map { item -> async { permits.withPermit { item to askAddon(context, item, activeTmdbToken, activeMdbKey) } } }.awaitAll()
            }
            snapshotFlow { heroHeld || homeHidden }.first { !it }
            Snapshot.withMutableSnapshot {
                for ((item, clear) in found) {
                    enrichedHeroKeys.add(key(item))
                    val place = heroItems.indexOfFirst { key(it) == key(item) }
                    if (place >= 0 && clear != heroItems[place]) heroItems[place] = clear
                }
            }
        }
    }

    /** Only a name is known, and its add-on can say more. */
    private fun unclear(item: CatalogItem) = !item.isLive && item.year.isBlank() && item.imdbKey == null && !item.id.startsWith("tt") && !item.id.startsWith("tmdb:") &&
        installedAddons.any { it.enabled && it.baseUrl == item.addonBaseUrl && it.supportsResource("meta") }

    private suspend fun askAddon(context: android.content.Context, item: CatalogItem, tmdbToken: String, mdbKey: String): CatalogItem {
        val own = installedAddons.filter { it.enabled && it.baseUrl == item.addonBaseUrl }
        val told = try {
            kotlinx.coroutines.withTimeoutOrNull(9_000L) { AddonRepository.fetchMeta(own, item) }?.item
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } ?: return item
        fun good(url: String?) = url?.takeIf { it.startsWith("http") && it != item.posterUrl }
        val known = told.copy(
            posterUrl = item.posterUrl ?: told.posterUrl, backgroundUrl = good(item.backgroundUrl) ?: good(told.backgroundUrl), logoUrl = good(item.logoUrl) ?: good(told.logoUrl),
            year = told.year, rating = item.rating.ifBlank { told.rating }, genres = item.genres.ifEmpty { told.genres }, description = item.description.ifBlank { told.description },
        )
        val more = if (unclear(known)) known else CinemetaEnricher.enrichHero(context, known, tmdbToken, mdbKey, tmdbArtworkEnabled)
        // It stays the same title of the same add-on, so that playing it still works.
        return more.copy(id = item.id, type = item.type, title = item.title, addonBaseUrl = item.addonBaseUrl, imdbKey = more.imdbKey ?: told.id.takeIf { it.matches(Regex("tt[0-9]+")) })
    }

    /** A finger is moving the large cards. */
    var heroHeld by mutableStateOf(false)
    /** Another page covers Home. It stays ready below, but nothing on it changes by itself. */
    var homeHidden by mutableStateOf(false)
    /** Home is being scrolled. */
    var homeMoving by mutableStateOf(false)

    fun rebuildHeroFromCurrentRows() {
        val hero = buildHeroFromSources(catalogRows, heroSourceRowKeys)
        heroItems.clear()
        enrichedHeroKeys.clear()
        heroItems.addAll(hero)
        heroIndex = 0
    }

    private fun buildHeroFromSources(rows: List<CatalogRow>, selectedKeys: List<String>): List<CatalogItem> {
        val matchedRows = selectedKeys.mapNotNull { k -> rows.firstOrNull { it.key == k } }
        return when {
            matchedRows.size >= 2 -> {
                val a = matchedRows[0].items.take(4)
                val b = matchedRows[1].items.take(4)
                buildList {
                    val maxLen = maxOf(a.size, b.size)
                    for (i in 0 until maxLen) {
                        if (i < a.size) add(a[i])
                        if (i < b.size) add(b[i])
                    }
                }.distinctBy { "${it.type}:${it.id}" }.take(8)
            }
            matchedRows.size == 1 -> matchedRows[0].items.take(8)
            else -> rows.firstOrNull()?.items?.take(8).orEmpty()
        }
    }

    fun setHeroSources(keys: List<String>) {
        heroSourceRowKeys.clear()
        heroSourceRowKeys.addAll(keys.distinct().take(2))
        persistPrefs()
        val rebuilt = buildHeroFromSources(catalogRows, heroSourceRowKeys)
        heroItems.clear()
        heroItems.addAll(rebuilt)
        heroIndex = 0
    }

    /** Every title of [row]'s catalog; rows that are not an add-on catalog have just the one page. */
    fun pages(row: CatalogRow): kotlinx.coroutines.flow.Flow<androidx.paging.PagingData<com.pova.ui.data.CatalogItem>> {
        val baseUrl = row.items.firstOrNull()?.addonBaseUrl
        val addon = installedAddons.firstOrNull { it.enabled && it.baseUrl == baseUrl }
        val catalog = addon?.homeCatalogs?.firstOrNull { addon.rowKey(it) == row.key }
        val fetch: (suspend (Int) -> List<com.pova.ui.data.CatalogItem>)? =
            if (addon == null || catalog == null) null else { skip -> AddonRepository.fetchCatalog(addon, catalog, skip = skip) }
        return androidx.paging.Pager(androidx.paging.PagingConfig(pageSize = 60, prefetchDistance = 18, enablePlaceholders = false)) {
            com.pova.ui.data.CatalogPages(row.items, fetch)
        }.flow
    }

    fun reload() {
        extras.reload()
        loadedTmdbHeroFilterKey = ""
        enrichedHeroKeys.clear()
        installedAddons.clear()
        installedAddons.addAll(storage.loadAddons())
        syncCatalogs()
    }
}
