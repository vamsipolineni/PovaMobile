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
import com.pova.ui.data.TitleExtras
import com.pova.ui.data.Tmdb
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/** The open title and its metadata. */
class DetailsViewModel(private val storage: PovaStorage, private val settings: SettingsViewModel, session: AppSession) : ViewModel() {
    private val isOffline by session::isOffline
    private val installedAddons = session.installedAddons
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
    /** Pictures and stories for episodes whose add-on has none, by season and episode. */
    val stills = mutableStateMapOf<Pair<Int, Int>, EpisodeStill>()

    private fun tmdb() = Tmdb(if (settings.tmdbMasterEnabled) storage.getString("daily_token", "") else "")

    /** A title from TMDB's own rows, with the number that add-ons know. */
    suspend fun withImdb(item: CatalogItem) = tmdb().withImdb(item)

    suspend fun loadExtras(item: CatalogItem, country: String) {
        if (isOffline) return
        val found = tmdb().extras(item, settings.tmdbSimilarEnabled, settings.tmdbCollectionsEnabled && !item.isSeries, country.takeIf { settings.tmdbProvidersEnabled })
        standsStill()
        if (selectedDetails == item) extras = found
    }

    suspend fun loadStills(item: CatalogItem, season: Int) {
        if (isOffline || !settings.tmdbEpisodeStillsEnabled) return
        val found = tmdb().season(item, season)
        if (selectedDetails != null) stills.putAll(found.mapKeys { season to it.key })
    }

    fun openDetails(item: CatalogItem) {
        extras = TitleExtras()
        stills.clear()
        openedAt = android.os.SystemClock.uptimeMillis()
        selectedDetails = item
        detailsMeta = null
        isLoadingDetails = true
    }

    // The destination owns this job so leaving a catalog row cannot cancel its metadata.
    suspend fun loadDetails(opened: CatalogItem, context: android.content.Context) {
        isLoadingDetails = true
        try {
            val item = if (isOffline) opened else withImdb(opened)
            var metaResolved = false
            kotlinx.coroutines.coroutineScope {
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
                val raw = try {
                    kotlinx.coroutines.withTimeoutOrNull(9000L) {
                        AddonRepository.fetchMeta(installedAddons, item)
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
                val prior = detailsMeta?.item
                val fetched = raw.copy(
                    item = raw.item.copy(
                        backgroundUrl = item.backgroundUrl?.takeIf { it.startsWith("http") && it != item.posterUrl }
                            ?: prior?.backgroundUrl?.takeIf { it.startsWith("http") && it != item.posterUrl }
                            ?: raw.item.backgroundUrl,
                        logoUrl = item.logoUrl?.takeIf { it.startsWith("http") && it != item.posterUrl }
                            ?: prior?.logoUrl?.takeIf { it.startsWith("http") && it != item.posterUrl }
                            ?: raw.item.logoUrl,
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
                detailsMeta = fetched
                if (!isOffline && (fetched.episodes.isEmpty() || fetched.item.description.isBlank() ||
                        fetched.castMembers.isEmpty() || fetched.trailers.isEmpty() || fetched.item.logoUrl.isNullOrBlank())) {
                    val enriched = try {
                        kotlinx.coroutines.withTimeoutOrNull(8000L) {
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
            }
        } finally {
            if (selectedDetails == opened) isLoadingDetails = false
        }
    }

    private companion object {
        const val OPENING_MS = 420L
    }
}
