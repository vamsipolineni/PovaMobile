package com.pova.ui.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pova.ui.PovaApp
import com.pova.ui.data.AniListAccount
import com.pova.ui.data.CatalogItem
import com.pova.ui.data.AnimeNumbers
import com.pova.ui.data.CodeAccount
import com.pova.ui.data.hasName
import com.pova.ui.data.isShow
import com.pova.ui.data.mayBeAnime
import com.pova.ui.data.saysKind
import com.pova.ui.data.SiteError
import com.pova.ui.data.EpisodeSpot
import com.pova.ui.data.LinkAnswer
import com.pova.ui.data.LinkCode
import com.pova.ui.data.LoginEnded
import com.pova.ui.data.PovaStorage
import com.pova.ui.data.SimklAccount
import com.pova.ui.data.Site
import com.pova.ui.data.SyncAccount
import com.pova.ui.data.SyncKeys
import com.pova.ui.data.TraktAccount
import com.pova.ui.data.imdbId
import com.pova.ui.data.mergeLists
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull

/** Keeps Saved, watched titles and what is playing in step with Trakt, SIMKL and AniList. Every profile has its own accounts. */
class SyncViewModel(
    private val storage: PovaStorage, private val library: LibraryViewModel, private val profiles: ProfilesViewModel, private val session: AppSession,
    /** Adds the IMDb number, and film or show, to a title whose add-on does not say. */
    private val find: suspend (CatalogItem) -> CatalogItem = { it },
    private val make: (Site, String) -> SyncAccount = { site, profile ->
        when (site) {
            Site.TRAKT -> TraktAccount(storage, profile = profile)
            Site.SIMKL -> SimklAccount(storage, profile = profile)
            Site.ANILIST -> AniListAccount(storage, profile = profile)
        }
    },
) : ViewModel() {
    private val who get() = profiles.activeProfile.id
    private var switches by mutableIntStateOf(0)

    init { SyncKeys.moveOldTrakt(storage, profiles.profiles.map { it.id }, who) }

    val links = Site.entries.map(::SiteLink)
    fun of(site: Site) = links.first { it.site == site }

    var sendsWatched: Boolean
        get() { switches; return storage.getBool(SyncKeys.watched(who), true) }
        set(value) { storage.saveBool(SyncKeys.watched(who), value); lookAgain() }
    var sendsSaved: Boolean
        get() { switches; return storage.getBool(SyncKeys.saved(who), true) }
        set(value) { storage.saveBool(SyncKeys.saved(who), value); lookAgain() }

    private fun lookAgain() {
        switches++
        links.forEach { it.forgetStamp() }
    }

    private val answers = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, CatalogItem>>()
    private val asking = java.util.concurrent.ConcurrentHashMap<String, Mutex>()
    private val permits = Semaphore(4)

    /** Asked once for all three websites. What nobody knew is asked again after a while. */
    private suspend fun lookUp(item: CatalogItem): CatalogItem {
        val key = "${item.type}:${item.id}"
        return asking.getOrPut(key) { Mutex() }.withLock {
            answers[key]?.let { (at, answer) -> if (answer.isSure || System.currentTimeMillis() - at < ASK_AGAIN_MS) return@withLock answer }
            val answer = permits.withPermit {
                withTimeoutOrNull(30_000L) { try { find(item) } catch (e: CancellationException) { throw e } catch (_: Exception) { null } } ?: item
            }
            answers[key] = System.currentTimeMillis() to answer
            if (answer.saysKind && !item.saysKind) session.kinds.learn(item, answer.isShow)
            answer
        }
    }

    private val CatalogItem.isSure get() = imdbId != null && saysKind

    /** As a film or a show, when that was found out. */
    private fun typed(item: CatalogItem) =
        if (item.saysKind || item.isLive) item else session.kinds.isShow(item)?.let { item.copy(type = if (it) "series" else "movie") } ?: item

    /**
     * The websites know titles by their IMDb number, and keep films and shows apart. Many add-ons have numbers of their own and
     * call everything "other". [forAnime]: the genres matter too, and some add-ons leave out "Animation".
     */
    private suspend fun numbered(item: CatalogItem, videoId: String = "", forAnime: Boolean = false): CatalogItem {
        if (item.isLive) return item
        // An anime episode with a number of its own is counted in another way than on IMDb.
        if (AnimeNumbers.own.matches(videoId)) return item
        val named = videoId.substringBefore(':').takeIf { it.matches(Regex("tt[0-9]+")) && (':' in videoId || !item.isShow) }
        val told = typed(item).let { if (named == null) it else it.copy(imdbKey = named, type = if (it.saysKind) it.type else if (':' in videoId) "series" else "movie") }
        if (told.isSure && !(forAnime && told.genres.isNotEmpty() && !told.mayBeAnime)) return told
        val answer = lookUp(item)
        return item.copy(
            imdbKey = told.imdbId ?: answer.imdbId ?: item.imdbKey, type = if (told.saysKind) told.type else answer.type,
            title = if (item.hasName) item.title else answer.title, genres = answer.genres.ifEmpty { item.genres },
        )
    }

    private suspend fun numbered(items: List<CatalogItem>, forAnime: Boolean = false): List<CatalogItem> =
        coroutineScope { items.map { async { numbered(it, forAnime = forAnime) } }.awaitAll() }

    /** Saved titles that no website is told about, because nobody knows for sure which ones they are. */
    val unmatched: List<CatalogItem> get() { session.kinds.version; return library.savedItems.filter { !it.isLive && !typed(it).isSure } }

    fun syncIfDue() = links.forEach { it.syncIfDue() }

    fun onSaved(item: CatalogItem, saved: Boolean) {
        if (!sendsSaved) return
        links.forEach { if (it.account.savesByComparing) it.syncSoon() else it.tell { account -> account.onSaved(numbered(item, forAnime = it.site == Site.ANILIST), saved) } }
    }

    fun onWatched(item: CatalogItem, watched: Boolean) {
        if (!sendsWatched) return
        links.forEach { link ->
            if (!watched) link.forgetKnown(item)
            link.tell {
                val known = numbered(item, forAnime = link.site == Site.ANILIST)
                if (!watched && item.imdbId == null) link.forgetKnown(known)
                it.onWatched(known, watched)
            }
        }
    }

    fun onEpisodes(item: CatalogItem, episodes: List<com.pova.ui.data.EpisodeItem>, watched: Boolean) {
        val spots = episodes.filter { it.season > 0 }.map { it.id to EpisodeSpot(it.season, it.episode) }
        if (!sendsWatched || spots.isEmpty()) return
        links.forEach { link -> link.tell { it.onEpisodes(numbered(item, spots.first().first, forAnime = link.site == Site.ANILIST), spots, watched) } }
    }

    fun onPlaying(item: CatalogItem, videoId: String, spot: EpisodeSpot?, percent: Float, playing: Boolean) {
        if (sendsWatched) links.forEach { link -> link.tell { it.onPlaying(numbered(item, videoId, forAnime = link.site == Site.ANILIST), videoId, spot, percent, playing) } }
    }

    /** One website, always for whoever is watching now. */
    inner class SiteLink(val site: Site) {
        private val accounts = mutableMapOf<String, SyncAccount>()
        internal val account: SyncAccount get() = accounts.getOrPut(who) { make(site, who) }
        /** The login is kept in the storage, which does not tell the screen when it changes. */
        private var changes by mutableIntStateOf(0)

        val isLinked: Boolean get() { changes; return account.isLinked }
        val hasKey: Boolean get() { changes; return account.hasKey }
        val isKeyBuiltIn get() = account.isKeyBuiltIn
        val lastSync: Long get() { changes; return read(LAST).toLongOrNull() ?: 0L }
        /** It was connected, but the website wants a new login. */
        val hasEnded: Boolean get() { changes; return !account.isLinked && read(ENDED).isNotEmpty() }
        val loginPage: String? get() = (account as? AniListAccount)?.loginPage
        /** What became of the last title that AniList was told about. */
        val isFull: Boolean get() { changes; return (account as? TraktAccount)?.isFull == true }
        val lastFate: Pair<AniListAccount.Fate, String>? get() { changes; return (account as? AniListAccount)?.lastFate }
        var code by mutableStateOf<LinkCode?>(null)
            private set
        var isBusy by mutableStateOf(false)
            private set
        var problem by mutableStateOf<String?>(null)
            private set
        private var linking: Job? = null
        private var later: Job? = null

        private fun read(name: String, person: String = who) = storage.getString(SyncKeys.of("${site.key}_$name", person), "")
        private fun write(name: String, value: String, person: String = who) = storage.saveString(SyncKeys.of("${site.key}_$name", person), value)
        private fun words(raw: String) = raw.split(',').filter { it.isNotBlank() }.toSet()

        fun saveKey(id: String, secret: String) {
            account.saveKey(id, secret)
            problem = null
            changes++
        }

        private fun startAfresh() = listOf(KNOWN, HERE, TOLD, LAST, STAMP, ENDED).forEach { write(it, "") }
        internal fun forgetStamp() = write(STAMP, "")

        /** Taking a watched mark away also takes the title off some lists there. That must not count as "removed from Saved". */
        internal fun forgetKnown(item: CatalogItem) {
            val known = words(read(KNOWN))
            if (item.imdbId in known) write(KNOWN, (known - item.imdbId!!).joinToString(","))
            forgetStamp()
        }

        fun link() {
            val asked = account as? CodeAccount ?: return
            start {
                val given = asked.requestCode()
                code = given
                isBusy = false
                var wait = given.intervalMs
                var left = given.lastsMs
                while (left > 0) {
                    delay(wait)
                    left -= wait
                    when (val answer = runCatching { asked.check(given) }.getOrElse { if (it is CancellationException) throw it else LinkAnswer.Waiting }) {
                        LinkAnswer.Waiting -> Unit
                        LinkAnswer.TooFast -> wait += 5_000L
                        is LinkAnswer.Refused -> return@start answer.why
                        LinkAnswer.Linked -> return@start null
                    }
                }
                "The code is no longer valid. Get a new one."
            }
        }

        fun linkWith(pasted: String) {
            val asked = account as? AniListAccount ?: return
            start { (asked.logIn(pasted) as? LinkAnswer.Refused)?.why }
        }

        /** [connect] gives what went wrong, or null. */
        private fun start(connect: suspend () -> String?) {
            linking?.cancel()
            problem = null
            val person = who
            linking = viewModelScope.launch {
                isBusy = true
                try {
                    problem = connect()
                    if (problem != null || person != who) return@launch
                    startAfresh()
                    changes++
                    code = null
                    session.toastMessage = "${site.label} is connected"
                    sync()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    problem = when {
                        account.isLinked -> "Couldn't sync with ${site.label}. Try again later."
                        // It did answer, so it is not the connection.
                        e is SiteError && (e.code == 429 || e.code >= 500) -> "${site.label} is busy right now. Try again later."
                        e is SiteError -> "${site.label} did not accept the key. Check that you copied the right one."
                        else -> "Couldn't reach ${site.label}. Check your connection."
                    }
                } finally {
                    isBusy = false
                    code = null
                    changes++
                }
            }
        }

        fun stopLinking() {
            if (!isLinked) linking?.cancel()
            code = null
            problem = null
        }

        fun unlink() {
            linking?.cancel()
            later?.cancel()
            account.forget()
            startAfresh()
            problem = null
            changes++
            session.toastMessage = "${site.label} is disconnected"
        }

        /** At most once an hour. */
        fun syncIfDue() {
            if (isLinked && System.currentTimeMillis() - lastSync > 3_600_000L) syncNow(quiet = true)
        }

        /** Somebody who saves one title often saves more: wait until it is quiet. */
        internal fun syncSoon() {
            if (!isLinked) return
            later?.cancel()
            later = viewModelScope.launch {
                delay(30_000L)
                syncNow(quiet = true)
            }
        }

        fun syncNow(quiet: Boolean = false) {
            if (isBusy || !account.isLinked) return
            viewModelScope.launch {
                isBusy = true
                problem = null
                try {
                    sync()
                    if (!quiet) session.toastMessage = "${site.label} is up to date"
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    noteEnd(e, who)
                    if (!quiet && account.isLinked) problem = "Couldn't sync with ${site.label}. Try again later."
                } finally {
                    isBusy = false
                    changes++
                }
            }
        }

        private fun idOf(item: CatalogItem) = (item.imdbId ?: item.id).replace(',', ' ')
        private fun savedIds() = library.savedItems.mapNotNull { it.imdbId }.distinct()

        private suspend fun sync() {
            val person = who
            val mine = account
            if (sendsSaved) {
                val before = library.savedItems.filter { !it.isLive && !typed(it).isSure }
                val after = numbered(before)
                if (person != who) return
                val found = before.zip(after).filter { (old, new) -> old.imdbId == null && new.imdbId != null }.associate { (old, new) -> (old.type to old.id) to new.imdbId!! }
                if (before.any { typed(it).saysKind && !it.saysKind }) session.kinds.tell()
                library.learnNumbers(found)
            }
            if (mine is AniListAccount && sendsSaved) {
                val had = words(read(HERE, person))
                val here = library.savedItems.toList()
                mine.plan(numbered(here.filter { idOf(it) !in had }, forAnime = true))
                write(HERE, here.joinToString(",", transform = ::idOf), person)
            }
            // Reading before everything was sent would bring back what was just removed.
            if (!mine.flush()) { if (!mine.isLinked) throw LoginEnded(site) else error("not everything is sent") }
            val hadHere = words(read(HERE, person))
            // "Nothing changed" does not count while there are titles that could not be sent before.
            val sendable = library.savedItems.map(::typed).filter { it.isSure }.mapNotNull { it.imdbId }.toSet()
            val isSame = savedIds().toSet() == hadHere && words(read(TOLD, person)).containsAll(sendable)
            val lists = mine.lists(if (isSame) read(STAMP, person) else "")
            // Somebody else may be watching by now. The next time it is done again.
            if (person != who) return
            if (lists != null) {
                if (sendsSaved) {
                    val merge = mergeLists(library.savedItems.map(::typed), lists.saved, words(read(KNOWN)), hadHere, lists.elsewhere)
                    if (merge.addThere.isNotEmpty() || merge.removeThere.isNotEmpty()) mine.changeList(merge.addThere, merge.removeThere)
                    if (person != who) return
                    val gone = merge.removeHere.map { it.id to it.imdbId }.toSet()
                    library.mergeSaved(merge.addHere, library.savedItems.filter { (it.id to it.imdbId) in gone })
                    // Only what the website really showed. A title it does not know must not look like one that was removed there.
                    val shown = lists.saved.mapNotNull { it.imdbId }.toSet() + lists.elsewhere
                    write(KNOWN, savedIds().filter { it in shown }.joinToString(","))
                    write(HERE, savedIds().joinToString(","))
                    write(TOLD, sendable.joinToString(","))
                }
                if (sendsWatched) library.mergeWatched(lists.watchedMovies)
                write(STAMP, lists.stamp)
            }
            write(LAST, System.currentTimeMillis().toString())
            changes++
        }

        private fun noteEnd(e: Throwable, person: String) {
            if (e is LoginEnded) write(ENDED, "yes", person)
        }

        /** Goes on when the page or the player is closed. */
        internal fun tell(change: suspend (SyncAccount) -> Unit) {
            val mine = account
            if (!mine.isLinked) return
            val person = who
            PovaApp.scope.launch {
                runCatching { change(mine) }
                if (!mine.isLinked) write(ENDED, "yes", person)
                changes++
            }
        }
    }

    private companion object {
        const val KNOWN = "known"
        const val HERE = "here"
        const val TOLD = "told"
        const val LAST = "last"
        const val ASK_AGAIN_MS = 10 * 60_000L
        const val STAMP = "stamp"
        const val ENDED = "ended"
    }
}
