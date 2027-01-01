package com.pova.ui.model

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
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
import com.pova.ui.data.Shelf
import com.pova.ui.data.Shelves
import com.pova.ui.data.TimeLeft
import com.pova.ui.data.Work
import com.pova.ui.data.decodeUpcoming
import com.pova.ui.data.encodeUpcoming
import com.pova.ui.data.episodesOf
import com.pova.ui.data.hasName
import com.pova.ui.data.isShow
import com.pova.ui.data.loadUpcoming
import com.pova.ui.data.pickOne
import com.pova.ui.data.runtimeMinutes
import com.pova.ui.data.tellsShow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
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
    private val lengths = java.util.concurrent.ConcurrentHashMap<String, Int>()
    /** Genres by "type:id", for add-ons that give none; empty when nobody knows. */
    private val genres = java.util.concurrent.ConcurrentHashMap<String, List<String>>()
    /** Goes up when new lengths or genres are in. Once for several of them: each change sorts and draws the page again. */
    private var lengthsRead by mutableIntStateOf(0)
    private var lengthsLoaded = false
    /** The films on the page, worked out beside the drawing. Null before the first time. */
    private val fitting = Later<List<Fitting>?>(null)
    var isMeasuring by mutableStateOf(false)
        private set
    private var measuring: Job? = null

    private fun key(item: CatalogItem) = item.type + ":" + item.id
    fun lengthOf(item: CatalogItem): Int? = runtimeMinutes(item.runtime) ?: lengths[key(item)]?.takeIf { it > 0 }

    /** A film for tonight and its minutes. */
    data class Fitting(val item: CatalogItem, val minutes: Int?)

    /** Films nobody finished yet. Many add-ons call theirs "other", so the label alone does not decide. A film that several add-ons have is there once. */
    private fun films(candidates: List<CatalogItem>, watched: Set<String>): List<CatalogItem> {
        val all = candidates.distinctBy(::key)
        val shelves = Shelves(all, session.kinds::isShow)
        return com.pova.ui.data.mergeTitles(all.filter { shelves.of(it) in setOf(Shelf.MOVIE, Shelf.UNSURE) }).filter { film -> (listOf(film) + film.alternatives).none { key(it) in watched } }
    }
    private fun withGenres(item: CatalogItem) = if (item.genres.isNotEmpty()) item else item.copy(genres = genres[key(item)].orEmpty())

    internal fun matches(candidates: List<CatalogItem>, watched: Set<String>, mood: Mood?, time: TimeLeft): List<Fitting> = films(candidates, watched).asSequence()
        .filter { mood?.fits(withGenres(it)) != false }.map { Fitting(it, lengthOf(it)) }.filter { time == TimeLeft.ANY || it.minutes?.let { m -> m in time.minutes } == true }
        .sortedByDescending { it.item.rating.toFloatOrNull() ?: 0f }.toList()

    @Composable
    fun fitting(candidates: List<CatalogItem>, watched: Set<String>): List<Fitting>? {
        val mood = mood
        val time = time
        return fitting.of(candidates, watched, mood, time, lengthsRead) { loadLengths(); matches(candidates, watched, mood, time) }
    }

    /** The films are ready when Movie night opens, instead of being counted while somebody looks at an empty page. */
    suspend fun prepareMovieNight(candidates: List<CatalogItem>, watched: Set<String>) {
        val mood = mood
        val time = time
        fitting.prepare(candidates, watched, mood, time, lengthsRead) { loadLengths(); matches(candidates, watched, mood, time) }
    }

    /** Lengths found on other evenings. A film does not get longer. */
    @Synchronized private fun loadLengths() {
        if (lengthsLoaded) return
        lengthsLoaded = true
        runCatching { org.json.JSONObject(storage.getString(LENGTHS, "{}")).let { kept -> kept.keys().forEach { lengths.putIfAbsent(it, kept.getInt(it)) } } }
        runCatching { org.json.JSONObject(storage.getString(GENRES, "{}")).let { kept -> kept.keys().forEach { genres.putIfAbsent(it, kept.getString(it).split('|')) } } }
    }
    private fun keepLengths() {
        if (!lengthsLoaded) return
        storage.saveString(GENRES, org.json.JSONObject(genres.filterValues { it.isNotEmpty() }.entries.take(2_000).associate { it.key to it.value.joinToString("|") }).toString())
        storage.saveString(LENGTHS, org.json.JSONObject(lengths.filterValues { it > 0 }.entries.take(2_000).associate { it.key to it.value }).toString())
    }

    /** Catalogs rarely say how long a film is, and some give no genre, so the best candidates are looked up when one of them matters. */
    fun measure(context: Context, candidates: List<CatalogItem>, watched: Set<String>) {
        measuring?.cancel()
        measuring = null
        isMeasuring = false
        val timed = time != TimeLeft.ANY
        if ((!timed && mood == null) || session.isOffline) return
        val app = context.applicationContext
        val mood = mood
        isMeasuring = true
        val job = viewModelScope.launch {
            val before = lengths.size + genres.size
            withContext(Work.heavy) {
                loadLengths()
                val unknown = films(candidates, watched).filter { film ->
                    val noGenre = mood != null && withGenres(film).genres.isEmpty()
                    if (noGenre) !genres.containsKey(key(film))
                    else mood?.fits(withGenres(film)) != false && timed && lengthOf(film) == null && !lengths.containsKey(key(film))
                }.sortedByDescending { it.rating.toFloatOrNull() ?: 0f }.take(40)
                if (unknown.isEmpty()) return@withContext
                val permits = Semaphore(4)
                coroutineScope {
                    val telling = launch {
                        var told = lengths.size + genres.size
                        while (true) {
                            kotlinx.coroutines.delay(BATCH_MS)
                            val now = lengths.size + genres.size
                            if (now != told) { told = now; lengthsRead++ }
                        }
                    }
                    coroutineScope {
                        unknown.forEach { item ->
                            launch {
                                permits.withPermit {
                                    val facts = try {
                                        withTimeoutOrNull(9_000L) {
                                            val meta = AddonRepository.fetchMeta(session.installedAddons, item)
                                            val length = meta.runtime.ifBlank { meta.item.runtime }
                                            if ((!timed || length.isNotBlank()) && (mood == null || meta.item.genres.isNotEmpty())) length to meta.item.genres
                                            else CinemetaEnricher.enrichFullMeta(app, meta).let { full -> length.ifBlank { full.runtime.ifBlank { full.item.runtime } } to meta.item.genres.ifEmpty { full.item.genres } }
                                        }
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        null
                                    }
                                    // No answer is not kept as "nobody knows".
                                    if (facts == null) return@withPermit
                                    val minutes = facts.first.let(::runtimeMinutes)
                                    if (timed || minutes != null) lengths[key(item)] = minutes ?: 0
                                    genres[key(item)] = facts.second
                                }
                            }
                        }
                    }
                    telling.cancel()
                }
            }
            if (lengths.size + genres.size != before) lengthsRead++
        }
        measuring = job
        job.invokeOnCompletion {
            keepLengths()
            // A newer search for lengths may be running already.
            if (measuring === job) isMeasuring = false
        }
    }

    // Films or shows
    var isSorting by mutableStateOf(false)
        private set

    /** Asks about titles whose add-on says neither film nor show: first the add-on's own page, then the name. Ends when the caller does. */
    suspend fun sortOut(unsure: List<CatalogItem>) {
        val open = unsure.filterNot(session.kinds::wasAsked).take(MOST_SORTED)
        if (open.isEmpty() || session.isOffline) return
        val token = if (storage.getBool("tmdb_master_on", true)) storage.getString("daily_token", "") else ""
        val fresh = java.util.concurrent.atomic.AtomicInteger()
        isSorting = true
        try {
            withContext(Work.heavy + com.pova.ui.data.Online.InBackground) {
                coroutineScope {
                    val telling = launch { while (true) { kotlinx.coroutines.delay(SORTED_MS); if (fresh.getAndSet(0) > 0) session.kinds.tell() } }
                    // Few at a time: a page that somebody opens needs the same add-on.
                    val permits = Semaphore(2)
                    val silent = java.util.concurrent.ConcurrentHashMap<String, Int>()
                    coroutineScope {
                        open.forEach { item -> launch { permits.withPermit {
                            val show = try { withTimeoutOrNull(9_000L) { kindOf(item, token, silent) } } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
                            session.kinds.learn(item, show)
                            fresh.incrementAndGet()
                        } } }
                    }
                    telling.cancel()
                }
            }
        } finally {
            if (fresh.get() > 0) session.kinds.tell()
            isSorting = false
        }
    }

    /** An add-on that did not answer [MOST_SILENT] times in a row is left alone. Its titles are still told apart by their names. */
    private suspend fun kindOf(item: CatalogItem, token: String, silent: java.util.concurrent.ConcurrentHashMap<String, Int>): Boolean? {
        val own = session.installedAddons.filter { it.enabled && it.baseUrl == item.addonBaseUrl && it.supportsResource("meta") }
        val page = if (own.isEmpty() || (silent[item.addonBaseUrl] ?: 0) >= MOST_SILENT) null else {
            var answered = true
            AddonRepository.fetchMeta(own, item, onSilent = { answered = false }).also {
                silent.compute(item.addonBaseUrl) { _, failures -> if (answered) 0 else (failures ?: 0) + 1 }
            }
        }
        page?.tellsShow()?.let { return it }
        val told = page?.item?.let { item.copy(title = it.title, year = it.year.ifBlank { item.year }, imdbKey = it.imdbKey ?: item.imdbKey) } ?: item
        if (told.hasName) CinemetaEnricher.isShowByName(told, token)?.let { return it }
        // The add-on knows the title and has no episodes for it.
        return if (page != null && page.item.description.isNotBlank() && page.episodes.size <= 1) false else null
    }

    /** What there is for each mood. */
    val moods = Later<List<Pair<com.pova.ui.data.Mood, List<CatalogItem>>>>(emptyList())

    // Coming soon
    val upcoming = mutableStateListOf<ComingUp>().apply { addAll(decodeUpcoming(storage.getString(UPCOMING, ""))) }
    var isLoadingUpcoming by mutableStateOf(false)
        private set
    var upcomingFailed by mutableStateOf(false)
        private set
    private var loading: Job? = null

    /** Shows that were saved when the calendar was last made, so a change is noticed. */
    private fun mark(shows: List<CatalogItem>) = java.time.LocalDate.now().toString() + (if (airs) "|broadcasts" else "") + "|" + shows.map(::key).sorted().joinToString(",")

    /** Whether AniList is asked for the times of anime. Without that, nothing is asked there. */
    private val airs get() = storage.getBool("anime_airing", false)

    fun refreshUpcoming(context: Context, saved: List<CatalogItem>, force: Boolean = false) {
        val shows = saved.filter { it.isShow }.take(60)
        val mark = mark(shows)
        val asks = airs
        if (session.isOffline || (!force && storage.getString(UPCOMING_FOR, "") == mark)) return
        val app = context.applicationContext
        val before = loading
        loading = viewModelScope.launch {
            before?.cancelAndJoin()
            isLoadingUpcoming = true
            try {
                val result = loadUpcoming(shows, { if (asks) com.pova.ui.data.OptionalMedia.airing(it) else null }) { episodesOf(app, session.installedAddons, it) }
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
        const val BATCH_MS = 700L
        const val SORTED_MS = 1_500L
        const val MOST_SORTED = 200
        const val MOST_SILENT = 5
        const val LENGTHS = "film_lengths"
        const val GENRES = "film_genres"
        const val UPCOMING = "upcoming_json"
        const val UPCOMING_FOR = "upcoming_for"
    }
}
