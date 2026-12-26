package com.pova.ui.data

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Finds out which film or show a title is, for websites that must know it for sure: its IMDb number, and whether it is a film
 * or a show. Many add-ons give neither and call everything "other". What stays unsure is left as it was; nothing is guessed.
 */
class TitleFinder(private val context: Context, private val addons: List<InstalledAddon>, private val token: String) {
    private suspend fun <T> quietly(work: suspend () -> T?): T? =
        try { withTimeoutOrNull(9_000L) { work() } } catch (e: CancellationException) { throw e } catch (_: Exception) { null }

    suspend fun find(item: CatalogItem): CatalogItem {
        if (item.isLive) return item
        var about = item
        fun kind(show: Boolean?, sure: Boolean = false) {
            if (show != null && (sure || !about.saysKind)) about = about.copy(type = if (show) "series" else "movie")
        }
        if (namesSeason(item.title)) kind(true)
        var hasNoEpisodes = false
        // The add-on's own page often says more than its list.
        val own = addons.filter { it.enabled && it.baseUrl == item.addonBaseUrl && it.supportsResource("meta") }
        if (own.isNotEmpty() && (about.imdbId == null || !about.saysKind)) quietly { AddonRepository.fetchMeta(own, item) }?.let { page ->
            kind(page.tellsShow())
            hasNoEpisodes = page.episodes.size <= 1 && page.item.description.isNotBlank()
            about = about.copy(
                title = if (item.hasName) item.title else page.item.title, year = item.year.ifBlank { page.item.year },
                genres = item.genres.ifEmpty { page.item.genres }, imdbKey = item.imdbId ?: page.item.imdbId,
            )
        }
        if (about.imdbId == null && token.isNotBlank()) quietly {
            val tmdb = Tmdb(token)
            // The same number is a film in one list of TMDB and a show in the other.
            if (about.id.startsWith("tmdb:") && about.saysKind) tmdb.withImdb(about).imdbKey
            else CinemetaEnricher.atTmdb(about, token)?.let { (place, number) ->
                kind(place == "tv")
                tmdb.withImdb(about.copy(id = "tmdb:$number", type = if (place == "tv") "series" else "movie")).imdbKey
            }
        }?.let { about = about.copy(imdbKey = it) }
        if (about.imdbId == null && about.hasName) quietly { CinemetaEnricher.sureNumber(context, about) }?.let { (number, type) ->
            about = about.copy(imdbKey = number)
            kind(type == "series")
        }
        about.imdbId?.let { number -> quietly { CinemetaEnricher.factsOf(number) } }?.let { (show, genres) ->
            kind(show, sure = true)
            about = about.copy(genres = (about.genres + genres).distinctBy { it.lowercase() })
        }
        if (hasNoEpisodes) kind(false)
        return about
    }
}
