package com.pova.ui.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.pova.ui.data.AddonRepository
import com.pova.ui.data.CatalogItem
import com.pova.ui.data.SearchMatch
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
    /** Nothing was found, and an add-on did not answer. That is not the same as nothing being there. */
    var noAnswer by mutableStateOf(false)
        private set
    private var silent = 0
    /** What the page shows. Kept, so that coming back does not start again. */
    val found = Later<com.pova.ui.screens.FoundTitles?>(null)

    suspend fun runSearch(query: String) {
        val q = query.trim()
        searchResults.clear()
        noAnswer = false
        silent = 0
        isSearching = q.length >= 2
        if (!isSearching) return
        try {
            kotlinx.coroutines.delay(250)
            ask(q, 9000L)
            // Add-ons want the name almost exactly. One word too many should not end in an empty page.
            for (fewer in SearchMatch.shorter(q)) {
                if (searchResults.isNotEmpty()) break
                ask(fewer, 5000L)
            }
            noAnswer = searchResults.isEmpty() && silent > 0
        } finally {
            isSearching = false
        }
    }

    private suspend fun ask(q: String, patience: Long) {
        val whole = kotlinx.coroutines.withTimeoutOrNull(patience) {
            val permits = Semaphore(5)
            for (addon in installedAddons.filter { it.canSearchCatalogs }) {
                for (cat in addon.catalogs.filter { it.supportsSearch }) launch {
                    permits.withPermit {
                        try {
                            fun stillEnabled() = installedAddons.any { it.manifestUrl == addon.manifestUrl && it.canSearchCatalogs }
                            if (!stillEnabled()) return@withPermit
                            val from = android.os.SystemClock.elapsedRealtime()
                            val matches = try {
                                AddonRepository.fetchCatalog(addon, cat, searchQuery = q)
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                // A quick no is asked once more.
                                if (android.os.SystemClock.elapsedRealtime() - from > 3_000L) throw e
                                kotlinx.coroutines.delay(700)
                                AddonRepository.fetchCatalog(addon, cat, searchQuery = q)
                            }
                            kotlinx.coroutines.currentCoroutineContext().ensureActive()
                            if (stillEnabled()) searchResults.addAll(SearchMatch.answers(q, matches))
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            // Other providers and local results remain available.
                            silent++
                        }
                    }
                }
            }
            true
        }
        if (whole == null) silent++
    }
}
