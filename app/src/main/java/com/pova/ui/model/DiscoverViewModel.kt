package com.pova.ui.model

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pova.ui.data.AddonRepository
import com.pova.ui.data.CatalogItem
import com.pova.ui.data.CinemetaEnricher
import com.pova.ui.data.ComingUp
import com.pova.ui.data.Mood
import com.pova.ui.data.Pick
import com.pova.ui.data.PovaStorage
import com.pova.ui.data.TimeLeft
import com.pova.ui.data.decodeUpcoming
import com.pova.ui.data.encodeUpcoming
import com.pova.ui.data.episodesOf
import com.pova.ui.data.isShow
import com.pova.ui.data.loadUpcoming
import com.pova.ui.data.pickOne
import com.pova.ui.data.runtimeMinutes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull

/** Helps to choose: "Pick for me", movie night, and what is coming for saved shows. */
class DiscoverViewModel(private val storage: PovaStorage, private val session: AppSession) : ViewModel() {
    // Pick for me
    var showPick by mutableStateOf(false)
    var pick by mutableStateOf<Pick?>(null)
        private set
    private val shown = mutableSetOf<String>()

    fun pickAgain(candidates: List<CatalogItem>, saved: List<CatalogItem>, history: List<CatalogItem>, watched: Set<String>) {
        var next = pickOne(candidates, saved, history, watched, shown)
        if (next == null && shown.isNotEmpty()) {
            // Everything had its turn: start over, but not with the one on screen.
            shown.clear()
            pick?.let { shown.add(it.item.type + ":" + it.item.id) }
            next = pickOne(candidates, saved, history, watched, shown)
        }
        next?.let { shown.add(it.item.type + ":" + it.item.id) }
        pick = next ?: pick?.takeIf { p -> (candidates + saved).any { it.id == p.item.id } }
    }

    // Movie night
    var showMovieNight by mutableStateOf(false)
    var mood by mutableStateOf<Mood?>(null)
    var time by mutableStateOf(TimeLeft.ANY)
    /** Minutes by "type:id"; 0 when nobody knows. */
    private val lengths = mutableStateMapOf<String, Int>()
    var isMeasuring by mutableStateOf(false)
        private set
    private var measuring: Job? = null

    private fun key(item: CatalogItem) = item.type + ":" + item.id
    fun lengthOf(item: CatalogItem): Int? = runtimeMinutes(item.runtime) ?: lengths[key(item)]?.takeIf { it > 0 }

    fun matches(candidates: List<CatalogItem>, watched: Set<String>): List<CatalogItem> = candidates.filter { item ->
        item.type.equals("movie", true) && key(item) !in watched && mood?.fits(item) != false &&
            (time == TimeLeft.ANY || lengthOf(item)?.let { it in time.minutes } == true)
    }.distinctBy(::key).sortedByDescending { it.rating.toFloatOrNull() ?: 0f }

    /** Catalogs rarely say how long a film is, so the best candidates are looked up when a length matters. */
    fun measure(context: Context, candidates: List<CatalogItem>, watched: Set<String>) {
        measuring?.cancel()
        isMeasuring = false
        if (time == TimeLeft.ANY || session.isOffline) return
        val unknown = candidates.filter { it.type.equals("movie", true) && key(it) !in watched && mood?.fits(it) != false && lengthOf(it) == null && key(it) !in lengths }
            .distinctBy(::key).sortedByDescending { it.rating.toFloatOrNull() ?: 0f }.take(40)
        if (unknown.isEmpty()) return
        val app = context.applicationContext
        measuring = viewModelScope.launch {
            isMeasuring = true
            val permits = Semaphore(5)
            coroutineScope {
                unknown.forEach { item ->
                    launch {
                        permits.withPermit {
                            val text = try {
                                withTimeoutOrNull(9_000L) {
                                    val meta = AddonRepository.fetchMeta(session.installedAddons, item)
                                    meta.runtime.ifBlank { meta.item.runtime }.ifBlank { CinemetaEnricher.enrichFullMeta(app, meta).runtime }
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                null
                            }
                            lengths[key(item)] = text?.let(::runtimeMinutes) ?: 0
                        }
                    }
                }
            }
            isMeasuring = false
        }
    }

    // Coming soon
    val upcoming = mutableStateListOf<ComingUp>().apply { addAll(decodeUpcoming(storage.getString(UPCOMING, ""))) }
    var isLoadingUpcoming by mutableStateOf(false)
        private set
    var upcomingFailed by mutableStateOf(false)
        private set
    private var loading: Job? = null

    /** Shows that were saved when the calendar was last made, so a change is noticed. */
    private fun mark(shows: List<CatalogItem>) = java.time.LocalDate.now().toString() + "|" + shows.map(::key).sorted().joinToString(",")

    fun refreshUpcoming(context: Context, saved: List<CatalogItem>, force: Boolean = false) {
        val shows = saved.filter { it.isShow }.take(60)
        val mark = mark(shows)
        if (session.isOffline || (!force && storage.getString(UPCOMING_FOR, "") == mark)) return
        val app = context.applicationContext
        val before = loading
        loading = viewModelScope.launch {
            before?.cancelAndJoin()
            isLoadingUpcoming = true
            try {
                val result = loadUpcoming(shows) { episodesOf(app, session.installedAddons, it) }
                // With no answers at all the old calendar is better than an empty one.
                upcomingFailed = shows.isNotEmpty() && result.failed == shows.size
                if (upcomingFailed) return@launch
                upcoming.clear()
                upcoming.addAll(result.episodes)
                storage.saveString(UPCOMING, encodeUpcoming(result.episodes))
                if (result.failed == 0) storage.saveString(UPCOMING_FOR, mark)
            } finally {
                isLoadingUpcoming = false
            }
        }
    }

    private companion object {
        const val UPCOMING = "upcoming_json"
        const val UPCOMING_FOR = "upcoming_for"
    }
}
