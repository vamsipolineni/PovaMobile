package com.pova.ui.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pova.ui.data.AddonRepository
import com.pova.ui.data.CatalogItem
import com.pova.ui.data.InstalledAddon
import com.pova.ui.data.PovaStorage
import com.pova.ui.data.SourceQuality
import com.pova.ui.data.SourceTaste
import com.pova.ui.data.StreamSource
import com.pova.ui.data.StreamDevice
import com.pova.ui.data.StreamRules
import com.pova.ui.data.cameraCopy
import com.pova.ui.data.choose
import com.pova.ui.data.sameTitle
import com.pova.ui.data.taste
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** Finds streams for a title and holds what is playing. */
class PlaybackViewModel(private val storage: PovaStorage, details: DetailsViewModel, catalog: CatalogViewModel, search: SearchViewModel, session: AppSession,
    private val device: () -> StreamDevice = { StreamDevice(mobile = false, hdr = false, dolby = false) }) : ViewModel() {
    private var toastMessage by session::toastMessage
    private val isOffline by session::isOffline
    private val installedAddons = session.installedAddons
    private val catalogRows = catalog.catalogRows
    private val searchResults = search.searchResults
    private val selectedDetails by details::selectedDetails
    private val detailsMeta by details::detailsMeta
    private val isLoadingDetails by details::isLoadingDetails

    var showStreamPicker by mutableStateOf(false)
    var streamTargetVideoId by mutableStateOf<String?>(null)
    var streamTargetLabel by mutableStateOf("")
    var isLoadingStreams by mutableStateOf(false)
    var streamResults = mutableStateListOf<StreamSource>()
    var streamError by mutableStateOf<String?>(null)
    internal val failedSources = com.pova.ui.player.FailedSources()
    var activePlayer by mutableStateOf<PlayerSession?>(null)
    private var streamJob: kotlinx.coroutines.Job? = null
    var streamItem by mutableStateOf<CatalogItem?>(null)
    var pendingProviders by mutableIntStateOf(0)
    var failedProviders by mutableIntStateOf(0)

    fun openStreamPicker(item: CatalogItem, videoId: String, label: String, inPlayer: Boolean = false) {
        streamJob?.cancel()
        streamTargetVideoId = videoId
        streamTargetLabel = label
        streamItem = item
        showStreamPicker = !inPlayer
        streamError = null
        streamResults.clear()
        val providers = installedAddons.filter { it.enabled && !it.configurationRequired && it.supportsResource("stream") }
        pendingProviders = providers.size
        failedProviders = 0
        isLoadingStreams = false
        if (isOffline || providers.isEmpty()) {
            streamError = if (isOffline) "No internet connection." else "Enable an add-on that provides streams."
            return
        }
        val title = selectedDetails?.takeIf { it.id == item.id } ?: item
        val candidates = (listOf(title, item) + title.alternatives + item.alternatives +
            catalogRows.flatMap { it.items }.filter { title.sameTitle(it) } +
            searchResults.filter { title.sameTitle(it) }).distinctBy { Triple(it.addonBaseUrl, it.type, it.id) }
        val ep = detailsMeta?.episodes?.firstOrNull { it.id == videoId }
        isLoadingStreams = true
        streamJob = viewModelScope.launch {
            val permits = Semaphore(8)
            val seen = mutableSetOf<Pair<String, String>>()
            val requests = mutableSetOf<Triple<String, String, String>>()
            suspend fun query(provider: InstalledAddon, type: String, id: String) {
                if (!requests.add(Triple(provider.baseUrl, type, id))) return
                permits.withPermit {
                    try {
                        val results = kotlinx.coroutines.withTimeoutOrNull(20000L) {
                            AddonRepository.fetchStreams(provider, type, id)
                        } ?: throw java.io.IOException()
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        streamResults.addAll(results.filter { seen.add(provider.baseUrl to it.url.orEmpty()) })
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        failedProviders++
                    }
                }
            }
            suspend fun resolve(provider: InstalledAddon) = coroutineScope {
                // Ask for the original ID immediately, then add matching provider and IMDb aliases.
                launch { query(provider, title.type, videoId) }
                val matches = candidates.filter { it.addonBaseUrl == provider.baseUrl || it.id.startsWith("tt") }
                for (alias in matches) launch {
                    if (videoId == title.id) query(provider, alias.type, alias.id)
                    else if (ep != null && alias.id != title.id && !alias.id.startsWith("tt")) {
                        val corresponding = runCatching {
                            AddonRepository.fetchMeta(listOf(provider), alias).episodes
                                .firstOrNull { it.season == ep.season && it.episode == ep.episode }
                        }.getOrNull()
                        if (corresponding != null) query(provider, alias.type, corresponding.id)
                    }
                }
                if (videoId.startsWith("tt")) launch { query(provider, if (videoId.contains(':')) "series" else "movie", videoId) }
                if (videoId == title.id && title.type == "other") launch { query(provider, "movie", title.id) }
                if (ep != null) launch { query(provider, "series", videoId) }
                if (detailsMeta?.item?.imdbKey == null && isLoadingDetails) {
                    kotlinx.coroutines.withTimeoutOrNull(16000L) {
                        while (isLoadingDetails && selectedDetails?.id == title.id && detailsMeta?.item?.imdbKey == null) kotlinx.coroutines.delay(150)
                    }
                }
                val imdb = item.imdbKey ?: detailsMeta?.item?.takeIf { selectedDetails?.id == title.id }?.imdbKey
                    ?: candidates.firstOrNull { it.id.startsWith("tt") }?.id
                if (imdb != null) {
                    if (ep != null) query(provider, "series", "$imdb:${ep.season}:${ep.episode}")
                    else if (videoId == title.id && !title.isSeries) query(provider, "movie", imdb)
                }
            }
            coroutineScope {
                providers.map { provider -> launch { resolve(provider); pendingProviders-- } }
            }
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            isLoadingStreams = false
            if (streamResults.isEmpty()) streamError = if (failedProviders > 0) "Some requests failed. Try again." else "No playable streams returned."
        }
    }

    fun retrySources(inPlayer: Boolean = false) {
        val title = streamItem ?: return
        openStreamPicker(title, streamTargetVideoId ?: title.id, streamTargetLabel, inPlayer)
    }

    fun playSource(source: StreamSource, position: Long? = null) {
        val title = streamItem ?: return
        val video = streamTargetVideoId ?: title.id
        val resume = position ?: if (title.lastEpisodeId == null || title.lastEpisodeId == video) title.positionMs else 0L
        showStreamPicker = false
        autoPick?.cancel()
        isAutoPicking = false
        rememberTaste(title, source)
        failedUrls.clear()
        autoSwitchesLeft = AUTO_SWITCHES
        activePlayer = PlayerSession(title.copy(positionMs = resume), video, streamTargetLabel, source)
    }

    private var autoPick: kotlinx.coroutines.Job? = null
    /** Looking for a source to start by itself. */
    var isAutoPicking by mutableStateOf(false)
        private set

    /**
     * Starts [videoId] without asking, from the source most like the one last used for this title.
     * [onNothing] runs when no source turned up in time.
     */
    fun playAutomatically(item: CatalogItem, videoId: String, label: String, position: Long?, onNothing: () -> Unit) {
        autoPick?.cancel()
        val before = activePlayer
        val page = selectedDetails?.id
        val ready = streamTargetVideoId == videoId && streamItem?.id == item.id && (isLoadingStreams || streamResults.isNotEmpty())
        if (!ready) openStreamPicker(item, videoId, label, inPlayer = true)
        isAutoPicking = true
        autoPick = viewModelScope.launch {
            val taste = tasteFor(item)
            val rules = StreamRules.read(storage)
            val device = device()
            // One that the rules allow. A camera copy or 4K over mobile data is no reason to stop looking.
            fun familiar() = taste != null && rules.choose(streamResults, taste, device)?.taste()?.copy(name = taste.name) == taste
            kotlinx.coroutines.withTimeoutOrNull(AUTO_PICK_MS) {
                while (isLoadingStreams && !familiar()) kotlinx.coroutines.delay(200)
            }
            isAutoPicking = false
            // The person closed the player, left the page or chose something else meanwhile.
            if (activePlayer !== before || selectedDetails?.id != page || streamTargetVideoId != videoId) return@launch
            val source = rules.choose(streamResults, taste, device)
            if (source == null) onNothing() else {
                autoPick = null
                playSource(source, position)
            }
        }
    }

    fun stopAutoPick() {
        autoPick?.cancel()
        isAutoPicking = false
    }

    internal fun tasteFor(item: CatalogItem): SourceTaste? = tastes()[item.type + ":" + item.id]

    private fun tastes(): Map<String, SourceTaste> = storage.getString(TASTES, "").lines().mapNotNull { line ->
        val parts = line.split('\t')
        val quality = SourceQuality.entries.firstOrNull { it.name == parts.getOrNull(3) } ?: return@mapNotNull null
        parts[0] to SourceTaste(parts[1], parts[2], quality)
    }.toMap()

    private fun rememberTaste(item: CatalogItem, source: StreamSource) {
        fun flat(text: String) = text.replace(Regex("[\\t\\r\\n]"), " ")
        val taste = source.taste()
        val key = flat(item.type + ":" + item.id)
        val kept = (listOf(key to taste) + tastes().filterKeys { it != key }.toList()).take(30)
        storage.saveString(TASTES, kept.joinToString("\n") { (k, t) -> listOf(k, flat(t.addonName), flat(t.name), t.quality.name).joinToString("\t") })
    }

    private val failedUrls = mutableSetOf<String>()
    var autoSwitchesLeft = AUTO_SWITCHES
        private set

    /** Replaces a dead source with the next one found for the same video. False when there is none. */
    fun playNextSource(position: Long): Boolean {
        val playing = activePlayer ?: return false
        playing.stream.url?.let(failedUrls::add)
        if (autoSwitchesLeft <= 0 || streamTargetVideoId != playing.videoId) return false
        val rules = StreamRules.read(storage)
        // Whoever chose a camera copy by hand may get another one.
        val isCamera = cameraCopy(playing.stream.name, playing.stream.title)
        val next = rules.copy(hideCam = rules.hideCam && !isCamera)
            .choose(streamResults.filter { it.url !in failedUrls }, playing.stream.taste(), device()) ?: return false
        autoSwitchesLeft--
        toastMessage = "Source failed. Trying ${next.addonName}"
        activePlayer = playing.copy(item = playing.item.copy(positionMs = position), stream = next)
        return true
    }

    /** Where a player that Android closed and built again has to go on. */
    private var left: Pair<PlayerSession, Long>? = null
    fun leaveAt(session: PlayerSession, position: Long) { left = session to position }
    fun startOf(session: PlayerSession): Long = left?.takeIf { it.first === session }?.second ?: session.item.positionMs

    private companion object {
        const val AUTO_SWITCHES = 2
        const val AUTO_PICK_MS = 15_000L
        const val TASTES = "source_tastes"
    }
}
