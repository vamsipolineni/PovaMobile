package com.pova.ui.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.pova.ui.data.AddonRepository
import com.pova.ui.data.CatalogItem
import com.pova.ui.data.CinemetaEnricher
import com.pova.ui.data.FullMeta
import com.pova.ui.data.EpisodeStill
import com.pova.ui.data.PovaStorage
import com.pova.ui.data.TitleArt
import com.pova.ui.data.TitleExtras
import com.pova.ui.data.Tmdb
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** The open title and its metadata. */
class DetailsViewModel(private val storage: PovaStorage, private val settings: SettingsViewModel, session: AppSession) : ViewModel() {
    private val isOffline by session::isOffline
    private val installedAddons = session.installedAddons
    private val kinds = session.kinds
    private val tmdbMasterEnabled by settings::tmdbMasterEnabled
    private val tmdbArtworkEnabled by settings::tmdbArtworkEnabled
    private val mdblistMasterEnabled by settings::mdblistMasterEnabled
    private val mdblistApiKey by settings::mdblistApiKey

    var selectedDetails by mutableStateOf<CatalogItem?>(null)
    var detailsMeta by mutableStateOf<FullMeta?>(null)
    var isLoadingDetails by mutableStateOf(false)

    private var openedAt = 0L

    /** What arrives while the page is still sliding in waits until it stands. Filling it at the same time makes it stutter. */
    private suspend fun standsStill() {
        kotlinx.coroutines.delay((openedAt + OPENING_MS - android.os.SystemClock.uptimeMillis()).coerceIn(0L, OPENING_MS))
    }

    /** What TMDB adds: similar titles, the film series, where to watch. */
    var extras by mutableStateOf(TitleExtras())
    /** Pictures without letters, and logos. Null while they are looked for. */
    var art by mutableStateOf<TitleArt?>(null)
        private set

    /** Whether [art] can come at all. */
    val usesArt: Boolean get() = !isOffline && settings.tmdbMasterEnabled && settings.tmdbArtworkEnabled && storage.getString("daily_token", "").isNotBlank()

    /** True until TMDB was asked everything that the page knows. A logo may still come. */
    var isLookingForArt by mutableStateOf(false)
        private set
    private val knownArt = session.knownArt
    init { com.pova.ui.PovaApp.scope.launch { knownArt.warm() } }

    /** Not waited for long: the page shows what the add-on has, and changes to this with a soft fade. */
    private suspend fun loadArt(item: CatalogItem, opened: CatalogItem, context: android.content.Context) {
        val found = kotlinx.coroutines.withTimeoutOrNull(6_000L) { tmdb().art(item) } ?: TitleArt()
        // What is on the page already stays there. What was found now only adds to it.
        val before = art.takeIf { selectedDetails == opened } ?: TitleArt()
        val both = TitleArt(before.wide ?: found.wide, (before.logos + found.logos).distinct(), before.tall ?: found.tall)
        // The logo is fetched while the page still moves, so that it is there when it is wanted.
        if (before.logos.isEmpty()) both.logos.firstOrNull()?.let { logo ->
            runCatching { coil3.SingletonImageLoader.get(context).enqueue(coil3.request.ImageRequest.Builder(context).data(logo).build()) }
        }
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { knownArt.keep(opened, if (found == TitleArt()) both else found) }
        standsStill()
        if (selectedDetails == opened) art = both
    }
    private fun surelyNamed(item: CatalogItem) = item.id.startsWith("tt") || item.id.startsWith("tmdb:") || item.imdbKey != null || item.year.isNotBlank()

    /** Pictures and stories for episodes whose add-on has none, by season and episode. */
    val stills = mutableStateMapOf<Pair<Int, Int>, EpisodeStill>()

    private val usesTmdb get() = settings.tmdbMasterEnabled && storage.getString("daily_token", "").isNotBlank()
    private fun tmdb() = Tmdb(if (settings.tmdbMasterEnabled) storage.getString("daily_token", "") else "")

    /** A title from TMDB's own rows, with the number that add-ons know. */
    suspend fun withImdb(item: CatalogItem) = tmdb().withImdb(item)

    suspend fun loadExtras(item: CatalogItem, country: String) {
        if (isOffline) return
        suspend fun ask(about: CatalogItem) = tmdb().extras(about, settings.tmdbSimilarEnabled, settings.tmdbCollectionsEnabled, country.takeIf { settings.tmdbProvidersEnabled })
        var found = ask(item)
        if (!found.isKnown && usesTmdb) {
            // Many add-ons give only a name at first. With the year or the number from the page it can be found.
            val full = kotlinx.coroutines.withTimeoutOrNull(20_000L) {
                androidx.compose.runtime.snapshotFlow { detailsMeta?.item.takeIf { !isLoadingDetails } }.first { it != null }
            }
            if (full != null && selectedDetails == item) found = ask(full)
        }
        standsStill()
        if (selectedDetails == item) extras = found
    }

    suspend fun loadStills(item: CatalogItem, season: Int) {
        if (isOffline || !settings.tmdbEpisodeStillsEnabled) return
        val found = tmdb().season(item, season)
        if (selectedDetails != null) stills.putAll(found.mapKeys { season to it.key })
    }

    /** Pages that were open a while ago are there at once. */
    private class Known(val meta: FullMeta, val at: Long, val from: Any)
    /** Another add-on that is on can know more. */
    private fun sources() = installedAddons.filter { it.enabled }.map { it.baseUrl to it.disabledResources }
    private val known = android.util.LruCache<String, Known>(30)
    private fun keyOf(item: CatalogItem) = "${item.addonBaseUrl}:${item.type}:${item.id}"
    private fun FullMeta.saysSomething() = item.description.isNotBlank() || episodes.isNotEmpty()
    private fun knownMeta(item: CatalogItem) = known.get(keyOf(item))?.takeIf { android.os.SystemClock.elapsedRealtime() - it.at < KNOWN_MS && it.from == sources() }?.meta
        // How far somebody watched is not a fact about the title: that always comes from now.
        ?.let { it.copy(item = it.item.copy(positionMs = item.positionMs, durationMs = item.durationMs, lastEpisodeId = item.lastEpisodeId, lastEpisodeLabel = item.lastEpisodeLabel)) }

    /** After the cache was cleared, pages are asked for anew too. */
    fun forgetPages() { known.evictAll(); knownArt.forget() }

    fun openDetails(item: CatalogItem) {
        extras = TitleExtras()
        art = if (usesArt) knownArt.of(item) else null
        isLookingForArt = usesArt
        stills.clear()
        openedAt = android.os.SystemClock.uptimeMillis()
        selectedDetails = item
        detailsMeta = knownMeta(item)
        isLoadingDetails = detailsMeta == null
    }

    // The destination owns this job so leaving a catalog row cannot cancel its metadata.
    suspend fun loadDetails(opened: CatalogItem, context: android.content.Context) {
        val before = knownMeta(opened)
        if (before != null) {
            detailsMeta = before
            isLoadingDetails = false
            if (!usesArt) art = TitleArt() else {
                if (surelyNamed(opened)) loadArt(withImdb(opened), opened, context)
                if (art == null || art == TitleArt()) loadArt(before.item, opened, context)
            }
            if (selectedDetails == opened) isLookingForArt = false
            return
        }
        isLoadingDetails = true
        val asked = sources()
        try {
            val item = if (isOffline) opened else withImdb(opened)
            var metaResolved = false
            kotlinx.coroutines.coroutineScope {
                val looking = if (usesArt) launch { loadArt(item, opened, context) } else { art = TitleArt(); null }
                // Fast parallel Cinemeta header metadata so year/runtime/status/rating/genres appear immediately
                if (!isOffline) {
                    launch {
                        val activeTmdbToken = if (tmdbMasterEnabled) storage.getString("daily_token", "") else ""
                        val activeMdbKey = if (mdblistMasterEnabled) mdblistApiKey else ""
                        val quick = try {
                            kotlinx.coroutines.withTimeoutOrNull(4500L) {
                                CinemetaEnricher.enrichHero(context, item, activeTmdbToken, activeMdbKey, tmdbArtworkEnabled, now = true)
                            }
                        } catch (cancel: kotlinx.coroutines.CancellationException) {
                            throw cancel
                        } catch (_: Exception) {
                            null
                        }
                        standsStill()
                        if (quick != null && !metaResolved && selectedDetails == opened) {
                            detailsMeta = FullMeta(item = quick, cast = emptyList(), episodes = emptyList())
                        }
                    }
                }
                // What the lists and the quick look knew stays where the add-on says nothing.
                fun joined(raw: FullMeta): FullMeta {
                    val prior = detailsMeta?.item
                    return raw.copy(
                        item = raw.item.copy(
                            backgroundUrl = item.backgroundUrl?.takeIf { it.startsWith("http") && it != item.posterUrl }
                                ?: prior?.backgroundUrl?.takeIf { it.startsWith("http") && it != item.posterUrl }
                                ?: raw.item.backgroundUrl,
                            logoUrl = item.logoUrl?.takeIf { it.startsWith("http") && it != item.posterUrl }
                                ?: prior?.logoUrl?.takeIf { it.startsWith("http") && it != item.posterUrl }
                                ?: raw.item.logoUrl,
                            description = raw.item.description.ifBlank { item.description.ifBlank { prior?.description.orEmpty() } },
                            rating = raw.item.rating.ifBlank { item.rating.ifBlank { prior?.rating.orEmpty() } },
                            addonName = when {
                                raw.item.rating.isNotBlank() -> raw.item.addonName
                                item.rating.isNotBlank() -> item.addonName
                                !prior?.rating.isNullOrBlank() -> prior!!.addonName
                                else -> raw.item.addonName
                            },
                            status = raw.item.status.ifBlank { item.status.ifBlank { prior?.status.orEmpty() } },
                            runtime = raw.item.runtime.ifBlank { item.runtime.ifBlank { prior?.runtime.orEmpty() } },
                            certification = raw.item.certification.ifBlank { item.certification.ifBlank { prior?.certification.orEmpty() } },
                            year = raw.item.year.ifBlank { item.year.ifBlank { prior?.year.orEmpty() } },
                            genres = raw.item.genres.ifEmpty { item.genres.ifEmpty { prior?.genres.orEmpty() } },
                        ),
                    )
                }
                val raw = try {
                    kotlinx.coroutines.withTimeoutOrNull(9000L) {
                        AddonRepository.fetchMeta(installedAddons, item) { own ->
                            // The page does not wait for the other add-ons.
                            standsStill()
                            if (selectedDetails == opened) { metaResolved = true; detailsMeta = joined(own) }
                        }
                    }
                } catch (cancel: kotlinx.coroutines.CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    null
                } ?: FullMeta(item = item, cast = emptyList(), episodes = emptyList())
                standsStill()
                metaResolved = true
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                if (selectedDetails != opened) return@coroutineScope
                val fetched = joined(raw)
                kinds.learnFromPage(opened, raw)
                detailsMeta = fetched
                if (!isOffline && (fetched.episodes.isEmpty() || fetched.item.description.isBlank() ||
                        fetched.castMembers.isEmpty() || fetched.trailers.isEmpty() || fetched.item.logoUrl.isNullOrBlank())) {
                    val enriched = try {
                        kotlinx.coroutines.withTimeoutOrNull(5000L) {
                            CinemetaEnricher.enrichFullMeta(context, fetched)
                        }
                    } catch (cancel: kotlinx.coroutines.CancellationException) {
                        throw cancel
                    } catch (_: Exception) {
                        null
                    }
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    if (enriched != null && selectedDetails == opened) {
                        detailsMeta = enriched.copy(
                            item = enriched.item.copy(
                                backgroundUrl = fetched.item.backgroundUrl?.takeIf { it.startsWith("http") && it != fetched.item.posterUrl }
                                    ?: enriched.item.backgroundUrl,
                                logoUrl = fetched.item.logoUrl?.takeIf { it.startsWith("http") && it != fetched.item.posterUrl }
                                    ?: enriched.item.logoUrl,
                            ),
                        )
                    }
                }
                val full = detailsMeta?.takeIf { selectedDetails == opened }
                // The page tells more than the list: the year, the number, the full name. Now the title may be found that was not before.
                if (full != null && surelyNamed(full.item)) {
                    if (usesArt) launch {
                        // Only what came with nothing is asked again.
                        if (surelyNamed(item)) looking?.join()
                        if (art == null || art == TitleArt()) loadArt(full.item, opened, context)
                    }
                    if (tmdbMasterEnabled && (full.item.description.isBlank() || full.item.genres.isEmpty())) {
                        val more = kotlinx.coroutines.withTimeoutOrNull(4_000L) { CinemetaEnricher.enrichHero(context, full.item, storage.getString("daily_token", ""), "", tmdbArtworkEnabled, now = true) }
                        if (more != null && selectedDetails == opened) detailsMeta = full.copy(item = more.copy(type = full.item.type))
                    }
                }
                // Pictures may still come. They do not keep the page loading.
                if (selectedDetails == opened) isLoadingDetails = false
            }
            if (selectedDetails == opened) isLookingForArt = false
            detailsMeta?.takeIf { selectedDetails == opened && !isOffline && it.saysSomething() }?.let { known.put(keyOf(opened), Known(it, android.os.SystemClock.elapsedRealtime(), asked)) }
        } finally {
            if (selectedDetails == opened) { isLoadingDetails = false; isLookingForArt = false }
        }
    }

    private companion object {
        const val OPENING_MS = 420L
        const val KNOWN_MS = 30 * 60_000L
    }
}
