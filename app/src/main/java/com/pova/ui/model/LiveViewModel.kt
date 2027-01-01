package com.pova.ui.model

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pova.ui.data.LiveChannel
import com.pova.ui.data.LiveTv
import com.pova.ui.data.Playlist
import com.pova.ui.data.PovaStorage
import com.pova.ui.data.Programme
import com.pova.ui.data.Work
import com.pova.ui.data.db.LiveDatabase
import com.pova.ui.data.isWebAddress
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.security.MessageDigest

/** Live TV: the playlists somebody added, their channels, the guide, and moving from channel to channel. */
class LiveViewModel(context: Context, storage: PovaStorage, private val profiles: ProfilesViewModel, private val playback: PlaybackViewModel, private val session: AppSession) : ViewModel() {
    private val tv = LiveTv(context, storage, LiveDatabase.open(context))
    private val work = Mutex()

    var playlists by mutableStateOf(tv.playlists())
        private set
    /** The channels, and what follows from them, worked out together away from the thread that draws: a playlist can have tens of thousands. */
    private class Channels(val all: List<LiveChannel>) {
        val byKey = all.associateBy { it.key }
        val byGroup = all.filter { it.group.isNotBlank() }.groupBy { it.group }
        val groups = byGroup.keys.toList()
    }
    private var known by mutableStateOf(Channels(emptyList()))
    val channels get() = known.all
    internal suspend fun setChannels(all: List<LiveChannel>) { known = withContext(Work.heavy) { Channels(all) } }
    var isLoading by mutableStateOf(false)
        private set
    /** The playlist being fetched, or [NEW] while one is added. */
    var busy by mutableStateOf<String?>(null)
        private set
    var problem by mutableStateOf<String?>(null)

    // What the page shows
    private val chosenGroups = androidx.compose.runtime.mutableStateMapOf<String, String>()
    var group: String
        get() {
            val id = profiles.activeProfile.id
            return (chosenGroups[id] ?: tv.group(id)).takeIf { it in known.byGroup } ?: ALL
        }
        set(value) { val id = profiles.activeProfile.id; chosenGroups[id] = value; tv.saveGroup(id, value); if (query.isNotBlank()) search() }
    var searching by mutableStateOf(false)
    private var typed by mutableStateOf("")
    var query: String
        get() = typed
        set(value) { typed = value; search() }
    var showGuide by mutableStateOf(false)
    /** Days from today. */
    var guideDay by mutableIntStateOf(0)
    val groups get() = known.groups
    private val ofGroup get() = if (group == ALL) channels else known.byGroup[group].orEmpty()
    /** What the last search found. The list before it stays until the next is ready, so nothing blinks while typing. */
    private var found by mutableStateOf<List<LiveChannel>?>(null)
    val shown: List<LiveChannel> get() = found ?: ofGroup
    private var lookup: Job? = null
    private fun search() {
        lookup?.cancel()
        val words = query.trim()
        if (words.isEmpty()) { found = null; return }
        val from = ofGroup
        lookup = viewModelScope.launch { found = withContext(Work.heavy) { from.filter { it.name.contains(words, true) } } }
    }
    private val byKey get() = known.byKey

    // Favourites belong to the person watching
    private var favouriteChange by mutableIntStateOf(0)
    private val favouriteKeys by derivedStateOf { favouriteChange; tv.favourites(profiles.activeProfile.id) }
    private val favouriteSet by derivedStateOf { favouriteKeys.toSet() }
    val favourites by derivedStateOf { favouriteKeys.mapNotNull(byKey::get) }
    fun isFavourite(channel: LiveChannel) = channel.key in favouriteSet
    fun toggleFavourite(channel: LiveChannel) {
        tv.saveFavourites(profiles.activeProfile.id, if (isFavourite(channel)) favouriteKeys - channel.key else favouriteKeys + channel.key)
        favouriteChange++
        session.tap()
    }

    private var lastChange by mutableIntStateOf(0)
    val last by derivedStateOf { lastChange; byKey[tv.last(profiles.activeProfile.id)] }

    /** Channels that were watched for a while, the last one first. Flicking past one does not count. */
    private val recentKeys by derivedStateOf { lastChange; tv.recent(profiles.activeProfile.id) }
    /** Without the one that has the large card. */
    val recent by derivedStateOf { recentKeys.mapNotNull(byKey::get).filter { it.key != last?.key }.take(MOST_RECENT) }
    internal var settleMs = 10_000L
    private var settling: Job? = null
    private fun noteWatched(channel: LiveChannel) {
        val id = profiles.activeProfile.id
        // One more is kept: the one with the large card is not in the row.
        tv.saveRecent(id, (listOf(channel.key) + tv.recent(id).filter { it != channel.key }).take(MOST_RECENT + 1))
        lastChange++
    }

    /** Matches, concerts and other events that are on now. */
    var events by mutableStateOf<List<com.pova.ui.data.LiveEvent>>(emptyList())
        private set
    suspend fun findEvents() { onMain { events = tv.eventsNow(channels, now) } }

    /** The time pages show. It moves twice a minute while one of them is open. */
    var now by mutableLongStateOf(System.currentTimeMillis())
    /** Replaced in tests, where it is always the same evening. */
    internal var time: () -> Long = System::currentTimeMillis

    // ---- Loading

    private var opening: Job? = null

    /** Called when a page needs the channels: reads them from the phone, and fetches what is old. */
    fun open() {
        if (opening?.isActive == true) return
        opening = viewModelScope.launch {
            work.withLock {
                if (channels.isEmpty() && playlists.isNotEmpty()) {
                    isLoading = true
                    readChannels()
                    isLoading = false
                }
            }
            if (session.isOffline) return@launch
            val time = System.currentTimeMillis()
            playlists.forEach { playlist ->
                val isMissing = channels.none { it.playlist == playlist.id }
                if (playlist.url.isNotBlank() && (isMissing || time - playlist.updatedAt > DAY)) update(playlist, quietly = true)
                else if (playlist.guide.isNotBlank() && time - playlist.guideAt > DAY / 2) work.withLock { fetchGuide(playlist) }
            }
        }
    }

    private suspend fun readChannels() {
        val found = tv.channels()
        val playing = playlists.map { it.id }.toSet()
        setChannels(found.filter { it.playlist in playing })
        if (query.isNotBlank()) search()
    }

    fun add(name: String, url: String, guide: String, file: Uri?, added: () -> Unit) {
        val address = url.trim()
        val guideAddress = guide.trim()
        problem = when {
            file == null && !isWebAddress(address) -> "The playlist link must start with http:// or https://"
            guideAddress.isNotEmpty() && !isWebAddress(guideAddress) -> "The guide link must start with http:// or https://"
            else -> null
        }
        if (problem != null || busy != null) return
        // The same link always gets the same id, so favourites are back when somebody adds it again.
        val id = idOf(file?.toString() ?: address)
        if (playlists.any { it.id == id }) { problem = "You already have this playlist"; return }
        busy = NEW
        viewModelScope.launch {
            try {
                work.withLock {
                    val fresh = Playlist(id, name.trim().ifBlank { "My TV" }, if (file == null) address else "", guideAddress)
                    if (file != null) tv.keepFile(id, file)
                    val ready = tv.refresh(fresh)
                    playlists = playlists + ready
                    tv.save(playlists)
                    readChannels()
                    added()
                    session.toastMessage = "${ready.channels} channels added"
                    busy = id
                    fetchGuide(ready)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                problem = wordsFor(e)
            } finally {
                busy = null
            }
        }
    }

    fun refresh(playlist: Playlist) { viewModelScope.launch { update(playlist, quietly = false) } }

    private suspend fun update(playlist: Playlist, quietly: Boolean) = work.withLock {
        if (playlists.none { it.id == playlist.id }) return@withLock
        busy = playlist.id
        try {
            val ready = tv.refresh(playlist)
            keep(ready)
            readChannels()
            fetchGuide(ready)
            if (!quietly) session.toastMessage = "Playlist updated"
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!quietly) session.toastMessage = wordsFor(e)
        } finally {
            busy = null
        }
    }

    /** Channels work without a guide, so a guide that fails is not a failure of the playlist. */
    private suspend fun fetchGuide(playlist: Playlist) {
        if (playlist.guide.isBlank()) return
        try {
            keep(tv.refreshGuide(playlist))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            session.toastMessage = "The TV guide could not be loaded"
            // Not again on every visit to the page.
            keep(playlist.copy(guideAt = System.currentTimeMillis() - DAY / 2 + 60 * 60_000L))
        }
        remembered.clear()
        guideChange++
    }

    private fun keep(playlist: Playlist) {
        playlists = playlists.map { if (it.id == playlist.id) playlist else it }
        tv.save(playlists)
    }

    fun remove(playlist: Playlist) {
        viewModelScope.launch {
            work.withLock {
                playlists = playlists.filterNot { it.id == playlist.id }
                tv.save(playlists)
                tv.remove(playlist)
                readChannels()
            }
        }
    }

    // ---- The guide

    var guideChange by mutableIntStateOf(0)
        private set
    private val remembered = HashMap<String, List<Programme>>()
    /** What was on at the last look, so that a row that scrolls back in is complete at once. */
    fun remembered(channel: LiveChannel): List<Programme> = remembered[channel.key].orEmpty()
    /** What is on now, if known, and what follows. */
    suspend fun upNext(channel: LiveChannel): List<Programme> = onMain { tv.upNext(channel, now).also { remembered[channel.key] = it } }
    suspend fun between(channel: LiveChannel, from: Long, to: Long): List<Programme> = onMain { tv.between(channel, from, to) }
    /** The database answers on threads of its own; what is remembered and what is drawn only ever change on the main one. */
    private suspend fun <T> onMain(ask: suspend () -> T): T = withContext(Dispatchers.Main.immediate) { ask() }

    // ---- Watching

    /** The channels that "previous" and "next" move through: those of the list the channel was chosen from. */
    private var lane: List<String> = emptyList()

    fun channelOf(session: PlayerSession): LiveChannel? = if (session.item.id.startsWith("live:")) byKey[session.item.id.removePrefix("live:")] else null
    fun placeOf(channel: LiveChannel): Pair<Int, Int> = lane.indexOf(channel.key) + 1 to lane.size

    fun play(channel: LiveChannel, from: List<LiveChannel> = channels) {
        lane = from.map { it.key }
        start(channel)
    }

    fun step(from: LiveChannel, by: Int) { beside(from, by)?.let(::start) }

    /** The channel [by] places further. */
    fun beside(from: LiveChannel, by: Int): LiveChannel? {
        val keys = lane.filter { it in byKey }
        return if (keys.size < 2) null else byKey[keys[Math.floorMod(keys.indexOf(from.key) + by, keys.size)]]
    }

    private fun start(channel: LiveChannel) {
        tv.saveLast(profiles.activeProfile.id, channel.key)
        lastChange++
        playback.stopAutoPick()
        playback.activePlayer = PlayerSession(channel.asTitle(), channel.key, channel.name, channel.source())
        settling?.cancel()
        settling = viewModelScope.launch {
            kotlinx.coroutines.delay(settleMs)
            if (playback.activePlayer?.let(::channelOf)?.key == channel.key) noteWatched(channel)
        }
    }

    private fun idOf(text: String) = MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).take(8).joinToString("") { "%02x".format(it) }

    private fun wordsFor(e: Exception): String = when (e) {
        is java.net.UnknownHostException, is java.net.ConnectException -> "This address could not be reached"
        is java.net.SocketTimeoutException, is java.io.InterruptedIOException -> "The server took too long to answer"
        is java.io.FileNotFoundException -> "The file is no longer there. Add it again"
        else -> e.message?.takeIf { it.length < 90 } ?: "The playlist could not be read"
    }

    companion object {
        const val ALL = "All"
        const val NEW = "new"
        private const val MOST_RECENT = 10
        private const val DAY = 24 * 60 * 60_000L
    }
}
