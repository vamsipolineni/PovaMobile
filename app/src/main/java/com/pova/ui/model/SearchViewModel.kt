package com.pova.ui.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.pova.ui.data.AddonRepository
import com.pova.ui.data.CatalogItem
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** Search text, filters and results from every add-on that supports search. */
class SearchViewModel(session: AppSession) : ViewModel() {
    private val installedAddons = session.installedAddons
    var searchQuery by mutableStateOf("")
    var searchFilter by mutableStateOf("All")
    var searchGenre by mutableStateOf("All Genres")
    var searchSort by mutableStateOf("Default")
    var lastAppliedSearchKey by mutableStateOf("All|All Genres|Default|")
    // Search state
    val searchResults = mutableStateListOf<CatalogItem>()
    var isSearching by mutableStateOf(false)
    /** What the page shows. Kept, so that coming back does not start again. */
    val found = Later<com.pova.ui.screens.FoundTitles?>(null)

    suspend fun runSearch(query: String) {
        val q = query.trim()
        searchResults.clear()
        isSearching = q.length >= 2
        if (!isSearching) return
        try {
            kotlinx.coroutines.delay(250)
            kotlinx.coroutines.withTimeoutOrNull(9000L) {
                val permits = Semaphore(5)
                for (addon in installedAddons.filter { it.canSearchCatalogs }) {
                    for (cat in addon.catalogs.filter { it.supportsSearch }) launch {
                        permits.withPermit {
                            try {
                                fun stillEnabled() = installedAddons.any { it.manifestUrl == addon.manifestUrl && it.canSearchCatalogs }
                                if (!stillEnabled()) return@withPermit
                                val matches = AddonRepository.fetchCatalog(addon, cat, searchQuery = q)
                                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                                if (stillEnabled()) searchResults.addAll(matches)
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                // Other providers and local results remain available.
                            }
                        }
                    }
                }
            }
        } finally {
            isSearching = false
        }
    }
}
