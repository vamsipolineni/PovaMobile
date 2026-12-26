package com.pova.ui.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pova.ui.PovaApp
import com.pova.ui.data.CatalogItem
import com.pova.ui.data.EpisodeSpot
import com.pova.ui.data.PovaStorage
import com.pova.ui.data.TraktAccount
import com.pova.ui.data.TraktAnswer
import com.pova.ui.data.TraktCode
import com.pova.ui.data.imdbId
import com.pova.ui.data.listBody
import com.pova.ui.data.mergeLists
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

/** Keeps Saved, watched films and what is playing in step with a Trakt account. */
class TraktViewModel(
    private val storage: PovaStorage, private val library: LibraryViewModel, private val profiles: ProfilesViewModel, private val session: AppSession,
    private val account: TraktAccount = TraktAccount(storage),
) : ViewModel() {
    var isLinked by mutableStateOf(account.isLinked)
        private set
    var hasKey by mutableStateOf(account.hasKey)
        private set
    val isKeyBuiltIn get() = account.isKeyBuiltIn
    var code by mutableStateOf<TraktCode?>(null)
        private set
    var isBusy by mutableStateOf(false)
        private set
    var problem by mutableStateOf<String?>(null)
        private set
    var lastSync by mutableStateOf(storage.getString(LAST, "0").toLongOrNull() ?: 0L)
        private set
    private var linking: Job? = null

    /** Watching in one profile must not end up in the history of another person. */
    private val isMine get() = account.isLinked && storage.getString(PROFILE, "") == profiles.activeProfile.id
    val linkedName: String? get() = profiles.profiles.firstOrNull { it.id == storage.getString(PROFILE, "") }?.name

    fun saveKey(id: String, secret: String) {
        account.saveKey(id, secret)
        hasKey = account.hasKey
    }

    fun link() {
        linking?.cancel()
        problem = null
        linking = viewModelScope.launch {
            isBusy = true
            try {
                val asked = account.requestCode()
                code = asked
                isBusy = false
                var wait = asked.intervalMs
                var left = asked.lastsMs
                while (left > 0) {
                    delay(wait)
                    left -= wait
                    when (val answer = runCatching { account.check(asked) }.getOrElse { if (it is CancellationException) throw it else TraktAnswer.Waiting }) {
                        TraktAnswer.Waiting -> Unit
                        TraktAnswer.TooFast -> wait += 2_000L
                        is TraktAnswer.Refused -> { problem = answer.why; return@launch }
                        TraktAnswer.Linked -> {
                            storage.saveString(PROFILE, profiles.activeProfile.id)
                            storage.saveString(KNOWN, "")
                            isLinked = true
                            code = null
                            session.toastMessage = "Trakt is connected"
                            sync()
                            return@launch
                        }
                    }
                }
                problem = "The code is no longer valid. Get a new one."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                problem = "Couldn't reach Trakt. Check the key and your connection."
            } finally {
                isBusy = false
                code = null
            }
        }
    }

    fun stopLinking() {
        linking?.cancel()
        code = null
    }

    fun unlink() {
        account.forget()
        storage.saveString(KNOWN, "")
        isLinked = false
        session.toastMessage = "Trakt is disconnected"
    }

    /** At start, and at most once an hour. */
    fun syncIfDue() {
        if (isMine && System.currentTimeMillis() - lastSync > 3_600_000L) syncNow(quiet = true)
    }

    fun syncNow(quiet: Boolean = false) {
        if (isBusy || !account.isLinked) return
        // The profile it belonged to is gone: it goes on with whoever asks.
        if (!isMine && linkedName == null) storage.saveString(PROFILE, profiles.activeProfile.id)
        // One person's watchlist does not belong in the library of another.
        if (!isMine) { if (!quiet) session.toastMessage = "Switch to $linkedName to sync with Trakt"; return }
        viewModelScope.launch {
            isBusy = true
            problem = null
            try {
                sync()
                if (!quiet) session.toastMessage = "Trakt is up to date"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!quiet) problem = "Couldn't sync with Trakt. Try again later."
            } finally {
                isBusy = false
            }
        }
    }

    private suspend fun sync() {
        // Reading before everything was sent would bring back what was just removed.
        check(account.flush())
        val known = storage.getString(KNOWN, "").split(',').filter { it.isNotBlank() }.toSet()
        val there = account.watchlist()
        val watched = account.watchedMovies()
        if (!isMine) return
        val merge = mergeLists(library.savedItems, there, known)
        listBody(merge.addThere)?.let { account.push("sync/watchlist", it) }
        listBody(merge.removeThere)?.let { account.push("sync/watchlist/remove", it) }
        // Somebody else may be watching by now. The next time it is done again.
        if (!isMine) return
        library.mergeSaved(merge.addHere, merge.removeHere)
        library.mergeWatched(watched)
        storage.saveString(KNOWN, library.savedItems.mapNotNull { it.imdbId }.distinct().joinToString(","))
        lastSync = System.currentTimeMillis()
        storage.saveString(LAST, lastSync.toString())
    }

    fun onSaved(item: CatalogItem, saved: Boolean) = push(if (saved) "sync/watchlist" else "sync/watchlist/remove", listBody(listOf(item)))

    fun onWatched(item: CatalogItem, watched: Boolean) = push(if (watched) "sync/history" else "sync/history/remove", listBody(listOf(item)))

    private fun push(path: String, body: JSONObject?) {
        if (body == null || !isMine) return
        PovaApp.scope.launch { runCatching { account.push(path, body) } }
    }

    fun onPlaying(item: CatalogItem, spot: EpisodeSpot?, percent: Float, playing: Boolean) {
        if (!isMine) return
        PovaApp.scope.launch { runCatching { account.scrobble(item, spot, percent, playing) } }
    }

    companion object {
        private const val PROFILE = "trakt_profile"
        private const val KNOWN = "trakt_known"
        private const val LAST = "trakt_last"
    }
}
