package com.pova.ui.model

import com.pova.ui.data.TmdbSelection
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.pova.ui.data.CatalogItem
import com.pova.ui.data.CatalogRow
import com.pova.ui.data.ListRow
import com.pova.ui.data.MdbList
import com.pova.ui.data.PovaStorage
import com.pova.ui.data.ServiceChart
import com.pova.ui.data.StreamingService
import com.pova.ui.data.Tmdb
import com.pova.ui.data.TopTen
import java.time.LocalDate

/** The rows of Home that do not come from add-ons: TMDB's charts and lists from MDBList. They are kept while another page is open. */
class HomeExtras(private val storage: PovaStorage, private val settings: SettingsViewModel) {
    val token: String get() = if (settings.tmdbMasterEnabled) storage.getString("daily_token", "") else ""
    private val listKey: String get() = if (settings.mdblistMasterEnabled && settings.mdblistListsEnabled) settings.mdblistApiKey else ""

    // ---- Daily Top 10

    var daily by mutableStateOf(storage.loadCatalogItems("daily_movies"))
        internal set
    var dailyDate by mutableStateOf(storage.getString("daily_date", ""))
        internal set
    /** The films of the chart as the add-ons have them, by the id in the chart. */
    val dailyMatches = Later<Map<String, CatalogItem>>(emptyMap())
    /** How often other recommendations were asked for. */
    var pickTurn by androidx.compose.runtime.mutableIntStateOf(0)
    val becauseYouWatched = Later<Pair<CatalogItem, List<CatalogItem>>?>(null)

    /** What the chart should be made of, for somebody in [country]. */
    fun chart(country: String) = TopTen(settings.topTenKind, settings.topTenWeek && !settings.topTenHere, if (settings.topTenHere) country else "")
    private fun TopTen.key() = if (this == TopTen()) "" else "$kind $week $country"

    /** False when TMDB did not answer. */
    suspend fun refreshDaily(chart: TopTen = TopTen()): Boolean {
        val today = LocalDate.now()
        if (dailyDate == today.toString() && daily.isNotEmpty() && storage.getString("daily_for", "") == chart.key()) return true
        val fresh = kotlinx.coroutines.withContext(com.pova.ui.data.Online.InBackground) { Tmdb(token).daily(chart) }
        if (fresh.isEmpty()) return false
        daily = fresh
        dailyDate = today.toString()
        storage.saveCatalogItems("daily_movies", fresh)
        storage.saveString("daily_date", dailyDate)
        storage.saveString("daily_for", chart.key())
        return true
    }

    // ---- Popular on streaming

    var streaming by mutableStateOf<List<ServiceChart>>(emptyList())
    private var streamingFor = ""

    /** What one can choose from. Null while nobody asked or answered. */
    var services by mutableStateOf<List<StreamingService>?>(null)
        internal set
    private var servicesFor = ""

    /** False when TMDB did not answer. */
    suspend fun refreshServices(country: String): Boolean {
        if (servicesFor == country && services != null) return true
        if (servicesFor.isNotEmpty() && servicesFor != country) services = null
        val found = Tmdb(token).services(country).ifEmpty { return false }
        services = found
        servicesFor = country
        return true
    }

    private var lastSelection = TmdbSelection.all.filters
    private var lastWatched = emptyList<String>()

    internal fun clearStaleStreaming(watched: List<String>) {
        val filters = settings.tmdbFilters
        if (lastSelection != filters || lastWatched != watched) {
            streaming = emptyList()
            streamingFor = ""
            lastSelection = filters
            lastWatched = watched
        }
    }

    /** False when TMDB did not answer. */
    suspend fun refreshStreaming(country: String, watched: List<String> = emptyList()): Boolean {
        clearStaleStreaming(watched)
        val filters = settings.tmdbFilters
        if (!refreshServices(country)) return false
        val chosen = services.orEmpty().filter(settings::shows)
        val wanted = "$country ${LocalDate.now()} ${chosen.map { it.name }}"
        if (streamingFor == wanted) return true
        if (!streamingFor.startsWith(country)) streaming = emptyList()
        else streaming = streaming.filter { shown -> chosen.any { it.name == shown.name } }
        val fresh = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO + com.pova.ui.data.Online.InBackground) {
            Tmdb(token).streaming(chosen, TmdbSelection(filters, watched))
        }
        if (filters != settings.tmdbFilters || lastWatched != watched) return true
        if (fresh.isEmpty() && chosen.isNotEmpty()) return false
        streaming = fresh
        streamingFor = wanted
        return true
    }

    // ---- Lists from MDBList

    val lists = mutableStateListOf<ListRow>().apply { addAll(MdbList.read(storage.getString("mdblist_rows", ""))) }
    private val titles = mutableStateMapOf<Long, List<CatalogItem>>().apply { lists.forEach { put(it.id, storage.loadCatalogItems(it.key)) } }
    val listRows: List<CatalogRow>
        get() = if (listKey.isBlank()) emptyList()
        else lists.mapNotNull { list -> titles[list.id]?.takeIf { it.isNotEmpty() }?.let { CatalogRow(list.key, list.name, it) } }

    suspend fun search(text: String): List<ListRow>? = MdbList(listKey).find(text)

    /** False when the list has no titles that pova can show, or did not answer. */
    suspend fun add(list: ListRow): Boolean {
        if (lists.any { it.id == list.id }) return true
        if (lists.size >= MdbList.MOST_LISTS) return false
        val found = MdbList(listKey).titles(list)
        if (found.isNullOrEmpty()) return false
        keep(list, found)
        lists.add(list)
        storage.saveString("mdblist_rows", MdbList.write(lists))
        return true
    }

    fun remove(list: ListRow) {
        lists.removeAll { it.id == list.id }
        titles.remove(list.id)
        storage.saveCatalogItems(list.key, emptyList())
        storage.saveString("mdblist_rows", MdbList.write(lists))
        storage.saveString("mdblist_time_${list.id}", "")
    }

    private fun keep(list: ListRow, found: List<CatalogItem>) {
        titles[list.id] = found
        storage.saveCatalogItems(list.key, found)
        storage.saveString("mdblist_time_${list.id}", System.currentTimeMillis().toString())
    }

    /** Each list is asked for again after half a day. False when one did not answer. */
    suspend fun refreshLists(): Boolean {
        if (listKey.isBlank()) return true
        var answered = true
        for (list in lists.toList()) {
            val last = storage.getString("mdblist_time_${list.id}", "").toLongOrNull() ?: 0L
            if (System.currentTimeMillis() - last < HALF_DAY) continue
            val found = MdbList(listKey).titles(list)
            if (found == null) { answered = false; continue }
            if (found.isNotEmpty() && lists.any { it.id == list.id }) keep(list, found)
        }
        return answered
    }

    fun reload() {
        lists.clear()
        lists.addAll(MdbList.read(storage.getString("mdblist_rows", "")))
        titles.clear()
        lists.forEach { titles[it.id] = storage.loadCatalogItems(it.key) }
    }

    private companion object {
        const val HALF_DAY = 12 * 3_600_000L
    }
}
