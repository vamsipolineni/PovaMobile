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
import com.pova.ui.data.filledFrom
import com.pova.ui.data.hasName
import com.pova.ui.data.typedItem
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
    var loadingSummary by mutableStateOf(false)
        private set
    /** The add-on said nothing about the open title yet, and is asked again. */
    var isAskingAgain by mutableStateOf(false)
        private set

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
    val usesArt: Boolean get() = !isOffline && (settings.activeFanKey.isNotBlank() || settings.tmdbMasterEnabled && settings.tmdbArtworkEnabled && storage.getString("daily_token", "").isNotBlank())

    /** True until TMDB was asked everything that the page knows. A logo may still come. */
    var isLookingForArt by mutableStateOf(false)
        private set
    private val knownArt = session.knownArt
    init { com.pova.ui.PovaApp.scope.launch { knownArt.warm() } }

    /** Not waited for long: the page shows what the add-on has, and changes to this with a soft fade. */
    private suspend fun loadArt(item: CatalogItem, opened: CatalogItem, context: android.content.Context) {
        val found = kotlinx.coroutines.withTimeoutOrNull(6_000L) { com.pova.ui.data.OptionalMedia.art(item,
            if (settings.tmdbMasterEnabled && settings.tmdbArtworkEnabled) storage.getString("daily_token", "") else "",
            settings.activeFanKey, settings.artLanguage) } ?: TitleArt()
        // What is on the page already stays there. What was found now only adds to it.
        val before = art.takeIf { selectedDetails == opened } ?: TitleArt()
        val both = TitleArt(before.wide ?: found.wide, (before.logos + found.logos).distinct(), before.tall ?: found.tall)
        // The logo is fetched while the page still moves, so that it is there when it is wanted.
        if (before.logos.isEmpty()) both.logos.firstOrNull()?.let { logo ->
            runCatching { coil3.SingletonImageLoader.get(context).enqueue(coil3.request.ImageRequest.Builder(context).data(logo).build()) }
        }
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { if (settings.artLanguage == "Automatic" && settings.activeFanKey.isBlank()) knownArt.keep(opened, if (found == TitleArt()) both else found) }
        standsStill()
        if (selectedDetails == opened) art = both
    }
    private fun surelyNamed(item: CatalogItem) = item.id.startsWith("tt") || item.id.startsWith("tmdb:") || item.imdbKey != null || item.year.isNotBlank()

    /** Pictures and stories for episodes whose add-on has none, by season and episode. */
    val stills = mutableStateMapOf<Pair<Int, Int>, EpisodeStill>()
    /** The scores TMDB has for the rating map: by season, then by episode. */
    val episodeScores = mutableStateMapOf<Int, Map<Int, Double>>()

    private val usesTmdb get() = settings.tmdbMasterEnabled && storage.getString("daily_token", "").isNotBlank()
    private fun tmdb() = Tmdb(if (settings.tmdbMasterEnabled) storage.getString("daily_token", "") else "")

    /** A title from TMDB's own rows, with the number that add-ons know. */
    suspend fun withImdb(item: CatalogItem) = tmdb().withImdb(item)

    /** Titles with the same genres, for when TMDB is off or has none that are alike. */
    var sameGenres by mutableStateOf<List<CatalogItem>>(emptyList())
        private set

    /** The page once nothing more is on its way. */
    private suspend fun wholePage(item: CatalogItem) = kotlinx.coroutines.withTimeoutOrNull(if (item.hasName) 20_000L else 120_000L) {
        androidx.compose.runtime.snapshotFlow { detailsMeta.takeIf { !isLoadingDetails && !isAskingAgain } }.first { it != null }
    }

    val canLoadFacts get() = !isOffline && usesTmdb &&
        (settings.tmdbSimilarEnabled || settings.tmdbCollectionsEnabled || settings.tmdbProvidersEnabled)

    suspend fun loadExtras(item: CatalogItem, country: String, onFactsReady: () -> Unit = {}) {
        if (isOffline) return
        suspend fun ask(about: CatalogItem) = tmdb().extras(about, settings.tmdbSimilarEnabled, settings.tmdbCollectionsEnabled, country.takeIf { settings.tmdbProvidersEnabled })
        var found = ask(item)
        if (!found.isKnown && usesTmdb) {
            // Many add-ons give only a name at first. With the year or the number from the page it can be found.
            val full = wholePage(item)?.item
            if (full != null && selectedDetails == item) found = ask(full)
        }
        standsStill()
        if (selectedDetails == item) extras = found
        onFactsReady()
        if (found.similar.isNotEmpty()) return
        val alike = wholePage(item)?.let { CinemetaEnricher.sameGenres(it) }.orEmpty()
        standsStill()
        if (selectedDetails == item) sameGenres = alike
    }

    suspend fun loadStills(item: CatalogItem, season: Int) {
        if (isOffline || !settings.tmdbEpisodeStillsEnabled) return
        val found = tmdb().season(item, season)
        if (selectedDetails != null) stills.putAll(found.mapKeys { season to it.key })
    }

    /** Asks the same thing as [loadStills], so the answer is on the phone already when both want it. */
    suspend fun loadScores(item: CatalogItem, season: Int) {
        if (isOffline || !settings.tmdbRatingMapEnabled || season in episodeScores) return
        val opened = openedAt
        val found = tmdb().season(item, season)
        if (found.isNotEmpty() && openedAt == opened) episodeScores[season] = found.mapValues { it.value.score }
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

    fun openDetails(item: CatalogItem, hero: TitleArt? = null) {
        extras = TitleExtras()
        sameGenres = emptyList()
        art = if (usesArt) {
            val previous = if (settings.artLanguage == "Automatic" && settings.activeFanKey.isBlank()) knownArt.of(item) else null
            if (hero == null) previous else TitleArt(hero.wide ?: previous?.wide,
                (hero.logos + previous?.logos.orEmpty()).distinct(), hero.tall ?: previous?.tall)
        } else null
        isLookingForArt = usesArt
        stills.clear()
        episodeScores.clear()
        openedAt = android.os.SystemClock.uptimeMillis()
        selectedDetails = item
        detailsMeta = knownMeta(item)
        isLoadingDetails = detailsMeta == null
        loadingSummary = false
        isAskingAgain = false
    }

    // The destination owns this job so leaving a catalog row cannot cancel its metadata.
    suspend fun loadDetails(opened: CatalogItem, context: android.content.Context) {
        val before = knownMeta(opened)
        if (before != null) {
            detailsMeta = before
            isLoadingDetails = false
            if (!usesArt) art = TitleArt() else {
                if (surelyNamed(opened)) loadArt(withImdb(opened), opened, context)
                if (art?.logos.isNullOrEmpty()) loadArt(before.item, opened, context)
            }
            if (selectedDetails == opened) isLookingForArt = false
            return
        }
        isLoadingDetails = true
        val asked = sources()
        try {
            val item = if (isOffline) opened else withImdb(opened)
            var metaResolved = false
            var late: CatalogItem? = null
            kotlinx.coroutines.coroutineScope {
                val looking = if (usesArt) launch { loadArt(item, opened, context) } else { art = TitleArt(); null }
                // Fast parallel Cinemeta header metadata so year/runtime/status/rating/genres appear immediately
                if (!isOffline) {
                    loadingSummary = !opened.isLive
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
                        if (quick != null && selectedDetails == opened) {
                            // An add-on that was faster keeps its page, and gets what it left out.
                            if (metaResolved) { late = quick; detailsMeta = detailsMeta?.let { it.copy(item = it.item.filledFrom(quick)) } }
                            else detailsMeta = FullMeta(item = quick, cast = emptyList(), episodes = emptyList())
                        }
                        if (selectedDetails == opened) loadingSummary = false
                    }
                }
                // What the lists and the quick look knew stays where the add-on says nothing.
                fun joined(raw: FullMeta): FullMeta {
                    val prior = detailsMeta?.item
                    // An add-on can say one rating in its list and another on its page. What stands on the poster counts.
                    val listed = if (item.addonName.equals("TMDB", true)) "" else opened.rating
                    return raw.copy(
                        item = raw.item.copy(
                            backgroundUrl = item.backgroundUrl?.takeIf { it.startsWith("http") && it != item.posterUrl }
                                ?: prior?.backgroundUrl?.takeIf { it.startsWith("http") && it != item.posterUrl }
                                ?: raw.item.backgroundUrl,
                            logoUrl = item.logoUrl?.takeIf { it.startsWith("http") && it != item.posterUrl }
                                ?: prior?.logoUrl?.takeIf { it.startsWith("http") && it != item.posterUrl }
                                ?: raw.item.logoUrl,
                            description = raw.item.description.ifBlank { item.description.ifBlank { prior?.description.orEmpty() } },
                            rating = listed.ifBlank { raw.item.rating.ifBlank { item.rating.ifBlank { prior?.rating.orEmpty() } } },
                            addonName = when {
                                listed.isNotBlank() -> opened.addonName
                                raw.item.rating.isNotBlank() -> raw.item.addonName
                                item.rating.isNotBlank() -> item.addonName
                                !prior?.rating.isNullOrBlank() -> prior!!.addonName
                                else -> raw.item.addonName
                            },
                            status = raw.item.status.ifBlank { item.status.ifBlank { prior?.status.orEmpty() } },
                            awards = raw.item.awards.ifBlank { item.awards.ifBlank { prior?.awards.orEmpty() } },
                            runtime = raw.item.runtime.ifBlank { item.runtime.ifBlank { prior?.runtime.orEmpty() } },
                            certification = raw.item.certification.ifBlank { item.certification.ifBlank { prior?.certification.orEmpty() } },
                            year = raw.item.year.ifBlank { item.year.ifBlank { prior?.year.orEmpty() } },
                            genres = raw.item.genres.ifEmpty { item.genres.ifEmpty { prior?.genres.orEmpty() } },
                        ),
                    )
                }
                var silent = false
                // Without a name there is nothing to look up elsewhere, so its add-on gets more time.
                val patience = if (opened.hasName) AddonRepository.META_PATIENCE_MS else LONG_PATIENCE_MS
                val raw = try {
                    kotlinx.coroutines.withTimeoutOrNull(patience + 1_000L) {
                        AddonRepository.fetchMeta(installedAddons, item, first = { own ->
                            // The page does not wait for the other add-ons.
                        standsStill()
                            if (selectedDetails == opened) { metaResolved = true; detailsMeta = joined(own) }
                        }, patience = patience, onSilent = { silent = true })
                    }
                } catch (cancel: kotlinx.coroutines.CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    null
                } ?: FullMeta(item = item, cast = emptyList(), episodes = emptyList())
                suspend fun show(raw: FullMeta) {
                    standsStill()
                    metaResolved = true
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    if (selectedDetails != opened) return
                    var fetched = joined(raw)
                    kinds.learnFromPage(opened, raw)
                    detailsMeta = fetched
                    // Several titles can have this name. The episodes and the cast tell which one it is.
                    val known = if (isOffline) null else try {
                        kotlinx.coroutines.withTimeoutOrNull(6_000L) { CinemetaEnricher.identified(raw, if (tmdbMasterEnabled) storage.getString("daily_token", "") else "") }
                    } catch (cancel: kotlinx.coroutines.CancellationException) {
                        throw cancel
                    } catch (_: Exception) {
                        null
                    }
                    if (selectedDetails != opened) return
                    if (known != null && known != raw) { fetched = joined(known); detailsMeta = fetched }
                    // A film and a show can have the same name and year. The page tells which one it is.
                    fun typed(page: FullMeta) = page.copy(item = page.typedItem())
                    if (!isOffline && (fetched.item.rating.isBlank() || fetched.item.year.isBlank() || fetched.item.genres.isEmpty() || fetched.episodes.isEmpty() || fetched.item.description.isBlank() ||
                            fetched.castMembers.isEmpty() || fetched.trailers.isEmpty() || fetched.item.logoUrl.isNullOrBlank())) {
                        val enriched = try {
                            kotlinx.coroutines.withTimeoutOrNull(5000L) {
                                CinemetaEnricher.enrichFullMeta(context, typed(fetched)).let { it.copy(item = it.item.copy(type = fetched.item.type)) }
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
                    val quick = late
                    if (quick != null && selectedDetails == opened) detailsMeta = detailsMeta?.let { it.copy(item = it.item.filledFrom(quick)) }
                    val full = detailsMeta?.takeIf { selectedDetails == opened }
                    // The page tells more than the list: the year, the number, the full name. Now the title may be found that was not before.
                    if (full != null && (surelyNamed(full.item) || !item.hasName && full.item.hasName)) {
                        if (usesArt) this@coroutineScope.launch {
                            // Only what came with nothing is asked again.
                            if (surelyNamed(item) || !item.hasName) looking?.join()
                            // By its name a picture may have been found and no logo. With the number or the year there can be one.
                            if (art?.logos.isNullOrEmpty()) loadArt(typed(full).item, opened, context)
                        }
                        if (!isOffline && (full.item.description.isBlank() || full.item.genres.isEmpty() || full.item.rating.isBlank())) {
                            val more = kotlinx.coroutines.withTimeoutOrNull(4_000L) { CinemetaEnricher.enrichHero(context, typed(full).item, if (tmdbMasterEnabled) storage.getString("daily_token", "") else "", "", tmdbArtworkEnabled, now = true) }
                            if (more != null && selectedDetails == opened) detailsMeta = full.copy(item = more.copy(type = full.item.type))
                        }
                    }
                }
                val own = installedAddons.filter { it.enabled && it.baseUrl == opened.addonBaseUrl && it.supportsResource("meta") }
                fun isBare() = selectedDetails == opened && detailsMeta.let { it == null || !it.saysSomething() && (silent || !it.item.hasName) }
                show(raw)
                // Set first, so that the page does not say in between that there is nothing.
                isAskingAgain = own.isNotEmpty() && !opened.isLive && isBare()
                // Pictures may still come. They do not keep the page loading.
                if (selectedDetails == opened) isLoadingDetails = false
                // Servers stumble. The page keeps asking by itself while it is open, less and less often.
                val asksAgain = isAskingAgain
                if (isOffline) isAskingAgain = false
                if (asksAgain) for (pause in if (opened.hasName) NAMED_PAUSES else NAMELESS_PAUSES) {
                    kotlinx.coroutines.delay(pause)
                    if (isOffline) {
                        // Nothing is on its way until there is a connection.
                        if (selectedDetails == opened) isAskingAgain = false
                        androidx.compose.runtime.snapshotFlow { isOffline }.first { !it }
                        if (selectedDetails == opened) isAskingAgain = true
                    }
                    silent = false
                    val again = kotlinx.coroutines.withTimeoutOrNull(LONG_PATIENCE_MS + 1_000L) {
                        AddonRepository.fetchMeta(own, item, patience = LONG_PATIENCE_MS, onSilent = { silent = true })
                    }
                    if (selectedDetails != opened) break
                    if (again != null && !silent) show(again)
                    if (!isBare()) break
                }
                if (selectedDetails == opened) isAskingAgain = false
            }
            if (selectedDetails == opened) isLookingForArt = false
            detailsMeta?.takeIf { selectedDetails == opened && !isOffline && it.saysSomething() }?.let { known.put(keyOf(opened), Known(it, android.os.SystemClock.elapsedRealtime(), asked)) }
        } finally {
            if (selectedDetails == opened) { isLoadingDetails = false; loadingSummary = false; isAskingAgain = false; isLookingForArt = false }
        }
    }

    private companion object {
        const val OPENING_MS = 420L
        const val LONG_PATIENCE_MS = 20_000L
        val NAMED_PAUSES = listOf(1_000L, 4_000L)
        val NAMELESS_PAUSES = listOf(1_000L, 3_000L, 6_000L, 12_000L, 25_000L)
        const val KNOWN_MS = 30 * 60_000L
    }
}
