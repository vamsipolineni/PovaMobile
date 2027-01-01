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
import com.pova.ui.data.hasName
import com.pova.ui.data.CatalogItem
import com.pova.ui.data.CatalogRow
import com.pova.ui.data.CinemetaEnricher
import com.pova.ui.data.InstalledAddon
import com.pova.ui.data.PovaStorage
import com.pova.ui.data.Tmdb
import com.pova.ui.screens.heroArt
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
class CatalogViewModel(private val storage: PovaStorage, private val settings: SettingsViewModel, search: SearchViewModel, private val session: AppSession) : ViewModel() {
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

    // Only the two header labels are shared. Leave the provider metadata intact.
    private val learnedGenres = androidx.compose.runtime.mutableStateMapOf<String, List<String>>()

    internal fun headerGenres(hero: CatalogItem?, vararg sources: List<String>): List<String> {
        val pair = ArrayList<String>(2)
        fun append(labels: List<String>) {
            for (raw in labels) {
                if (pair.size == 2) return
                val label = raw.trim()
                if (label.isNotEmpty() && !label.equals("null", true) && !label.equals("N/A", true)
                    && pair.none { it.equals(label, true) }) pair.add(label)
            }
        }
        if (hero != null) {
            append(hero.genres)
            if (pair.size < 2) append(learnedGenres[genreKey(hero)].orEmpty())
        }
        for (source in sources) append(source)
        return pair
    }

    internal fun rememberHeaderGenres(hero: CatalogItem, genres: List<String>) {
        if (genres.size <= headerGenres(hero).size) return
        if (learnedGenres.size >= 64) learnedGenres.remove(learnedGenres.keys.first())
        learnedGenres[genreKey(hero)] = genres
    }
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
    /** Add-ons whose rows have to be fetched even when there are some already. They stay here until that was done. */
    private val askAnew = mutableSetOf<String>()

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
            installedAddons[idx] = installedAddons[idx].copy(enabled = nowEnabled)
            storage.saveAddons(installedAddons)
            // What it showed before is there at once, and it is asked for news. The others stay as they are.
            if (nowEnabled) askAnew.add(addon.baseUrl) else purgeAddonContent(addon.baseUrl)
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
            } else askAnew.add(cur.baseUrl)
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

    /** Asks once more for rows that did not come, while the rest of Home can be used. */
    private var later: kotlinx.coroutines.Job? = null
    private fun askLater() {
        later = viewModelScope.launch {
            for (pause in ROW_PAUSES) {
                kotlinx.coroutines.delay(pause)
                snapshotFlow { homeHidden || isOffline }.first { !it }
                if (loadCatalogs(false, quietly = true)) return@launch
            }
        }
    }

    /** False when a row is missing because its add-on did not answer. */
    private suspend fun loadCatalogs(force: Boolean, quietly: Boolean = false): Boolean {
        if (!quietly) later?.cancel()
        val installed = installedAddons.map { it.baseUrl }.toSet()
        rowCache.keys.removeAll { it.first !in installed }
        val active = installedAddons.filter { it.enabled }
        if (active.isEmpty()) {
            catalogRows.clear()
            heroItems.clear()
            // The TMDB choice for the large cards has to come back too.
            loadedTmdbHeroFilterKey = ""
            searchResults.clear()
            addonError = null
            isLoadingHome = false
            return true
        }
        if (!quietly) {
            isLoadingHome = true
            addonError = null
        }
        if (force) askAnew.addAll(active.map { it.baseUrl })
        val anew = askAnew.toSet()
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
        val tmdbHeroActive = tmdbMasterEnabled && settings.tmdbHeroFiltersEnabled &&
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
        val silent = mutableSetOf<String>()
        val missingRows = mutableSetOf<Pair<String, String>>()
        try {
            coroutineScope {
                jobs.forEachIndexed { i, (addon, cat) ->
                    val key = keys[i]
                    if (key.first !in anew && key in rowCache) return@forEachIndexed
                    launch {
                        semaphore.withPermit {
                            try {
                                val titles = askTwice(knownBefore = key in rowCache) { AddonRepository.fetchCatalog(addon, cat) }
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
                                silent.add(addon.name)
                                if (key !in rowCache) missingRows.add(key)
                            }
                        }
                    }
                }
            }
            askAnew.removeAll(anew)
            snapshotFlow { homeMoving }.first { !it }
        } finally {
            if (kotlinx.coroutines.currentCoroutineContext().isActive) {
                publish(forceFlush = true)
                if (!quietly) isLoadingHome = false
            }
        }
        val newRows = catalogRows
        val isWhole = missingRows.isEmpty()
        if (quietly) {
            if (newRows.isNotEmpty()) addonError = configWarnings.distinct().joinToString(" ").ifEmpty { null }
            return isWhole
        }
        if (!isWhole) askLater()
        // With rows of other add-ons on Home nobody would see that one is missing.
        val missing = active.firstOrNull { it.name in silent && keys.none { key -> key.first == it.baseUrl && key in rowCache } }
        if (newRows.isNotEmpty() && missing != null) toastMessage = "${missing.name} does not answer. Try again later."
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
        return isWhole
    }

    /** Servers stumble. A quick no is asked once more after a moment; one that was slow already is not, and neither is one whose rows are there from before. */
    private suspend fun <T> askTwice(knownBefore: Boolean, ask: suspend () -> T): T {
        val from = android.os.SystemClock.elapsedRealtime()
        return try {
            ask()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            if (knownBefore || android.os.SystemClock.elapsedRealtime() - from > 5_000L) throw e
            kotlinx.coroutines.delay(1_200)
            ask()
        }
    }

    /** Facts, logos and pictures for the large films. What came with nothing is asked again after a while. */
    suspend fun enrichHeroItems(context: android.content.Context) {
        coroutineScope {
            // Pictures do not wait for the facts: with a number a title is found at once.
            launch { findLogos(heroItems.filter { !unclear(it) }, if (tmdbMasterEnabled) storage.getString("daily_token", "") else "") }
            enrichHeroOnce(context)
        }
        for (pause in HERO_PAUSES) {
            val bare = heroItems.filter { !it.isLive && it.genres.isEmpty() && it.rating.isBlank() }
            if (isOffline || bare.isEmpty()) return
            kotlinx.coroutines.delay(pause)
            bare.forEach { enrichedHeroKeys.remove("${it.addonBaseUrl}:${it.type}:${it.id}") }
            enrichHeroOnce(context)
        }
    }

    private suspend fun enrichHeroOnce(context: android.content.Context) {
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
        findLogos(heroItems.filter { !unclear(it) }, activeTmdbToken)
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
            findLogos(found.map { it.second }, activeTmdbToken)
        }
    }

    /** Logos TMDB has for the large films, in English or their own language. */
    private val heroArtwork = androidx.compose.runtime.mutableStateMapOf<String, com.pova.ui.data.TitleArt>()
    private fun genreKey(item: CatalogItem) = "${item.addonBaseUrl}:${item.type}:${item.id}"
    private fun logoKey(item: CatalogItem) = "${settings.artLanguage}:${settings.activeFanKey.isNotEmpty()}:${tmdbArtworkEnabled && tmdbMasterEnabled}:${item.addonBaseUrl}:${item.type}:${item.id}"

    /** MetaHub has an address for every number, but not always a logo there. So TMDB is asked as well, before anybody sees the film. */
    private suspend fun findLogos(items: List<CatalogItem>, token: String) {
        if ((token.isBlank() || !tmdbArtworkEnabled) && settings.activeFanKey.isBlank()) return
        val setup = settings.artSetup
        val open = items.filter { logoKey(it) !in heroArtwork }
        val kept = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { open.mapNotNull { item -> session.knownArt.of(item, setup)?.let { logoKey(item) to it } } }
        if (kept.isNotEmpty()) Snapshot.withMutableSnapshot { heroArtwork.putAll(kept) }
        val permits = Semaphore(3)
        val first = heroItems.getOrNull(heroIndex)?.let(::logoKey)
        coroutineScope {
            open.sortedByDescending { logoKey(it) == first }.forEach { item ->
                val key = logoKey(item)
                if (key in heroArtwork || !askedForArt.add(key)) return@forEach
                // The film on the screen does not stand in the queue of the others.
                launch(if (key == first) kotlin.coroutines.EmptyCoroutineContext else com.pova.ui.data.Online.InBackground) {
                    try {
                        val art = permits.withPermit {
                            kotlinx.coroutines.withTimeoutOrNull(8_000L) { com.pova.ui.data.OptionalMedia.art(item, if (tmdbArtworkEnabled) token else "", settings.activeFanKey, settings.artLanguage) }
                        }
                        if (art != null && art != com.pova.ui.data.TitleArt()) {
                            snapshotFlow { heroHeld }.first { !it }
                            heroArtwork[key] = art
                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { session.knownArt.keep(item, art, setup) }
                        }
                    } finally {
                        askedForArt.remove(key)
                    }
                }
            }
        }
    }
    /** Being looked up at the moment. */
    private val askedForArt = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    /** All logos known for a film in the hero, best first. */
    fun artOf(item: CatalogItem) = if ((tmdbMasterEnabled && tmdbArtworkEnabled) || settings.activeFanKey.isNotBlank()) heroArtwork[logoKey(item)] else null
    fun logosOf(item: CatalogItem): List<String> = (artOf(item)?.logos.orEmpty() + item.heroArt("logo")).distinct()

    /** Only a name is known, and its add-on can say more. */
    private fun unclear(item: CatalogItem) = !item.isLive && item.year.isBlank() && item.imdbKey == null && !item.id.startsWith("tt") && !item.id.startsWith("tmdb:") &&
        installedAddons.any { it.enabled && it.baseUrl == item.addonBaseUrl && it.supportsResource("meta") }

    private suspend fun askAddon(context: android.content.Context, item: CatalogItem, tmdbToken: String, mdbKey: String, now: Boolean = false): CatalogItem {
        val own = installedAddons.filter { it.enabled && it.baseUrl == item.addonBaseUrl }
        val told = try {
            kotlinx.coroutines.withTimeoutOrNull(9_000L) { AddonRepository.fetchMeta(own, item) }
                ?.let { page -> kotlinx.coroutines.withTimeoutOrNull(6_000L) { CinemetaEnricher.identified(page, tmdbToken) } ?: page }?.item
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
        val more = if (unclear(known)) known else CinemetaEnricher.enrichHero(context, known, tmdbToken, mdbKey, tmdbArtworkEnabled, now = now)
        // It stays the same title of the same add-on, so that playing it still works.
        return more.copy(id = item.id, type = item.type, title = if (item.hasName) item.title else told.title, addonBaseUrl = item.addonBaseUrl, imdbKey = more.imdbKey ?: told.id.takeIf { it.matches(Regex("tt[0-9]+")) })
    }

    /** The story, the facts and the logo of one title that somebody looks at, when its row did not have them. */
    suspend fun about(context: android.content.Context, item: CatalogItem): CatalogItem {
        if (isOffline || item.isLive) return item
        val token = if (tmdbMasterEnabled) storage.getString("daily_token", "") else ""
        val asks = item.description.isBlank() && installedAddons.any { it.enabled && it.baseUrl == item.addonBaseUrl && it.supportsResource("meta") }
        val told = when {
            item.description.isNotBlank() && !item.logoUrl.isNullOrBlank() -> item
            asks -> askAddon(context, item, token, "", now = true)
            unclear(item) -> item
            else -> kotlinx.coroutines.withTimeoutOrNull(6_000L) { CinemetaEnricher.enrichHero(context, item, token, "", tmdbArtworkEnabled, now = true) }
                ?.let { it.copy(id = item.id, type = item.type, title = item.title, addonBaseUrl = item.addonBaseUrl) } ?: item
        }
        findLogos(listOf(told), token)
        return told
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

    private companion object { val ROW_PAUSES = listOf(15_000L, 60_000L, 240_000L); val HERO_PAUSES = listOf(5_000L, 20_000L) }
}
