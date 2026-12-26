package com.pova.ui.data

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.pova.ui.data.db.PovaDatabase
import com.pova.ui.model.AppSession
import com.pova.ui.model.LibraryViewModel
import com.pova.ui.model.ProfilesViewModel
import com.pova.ui.model.SyncViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/** Which profile tells which website what, with websites that are only pretended. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class SyncProfilesTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val storage = PovaStorage(context, Room.inMemoryDatabaseBuilder(context, PovaDatabase::class.java).allowMainThreadQueries().build(), CoroutineScope(Dispatchers.IO)).also { storage ->
        runBlocking { storage.hydrate() }
        storage.saveProfiles(listOf("p1" to ("Asha" to 1L), "p2" to ("Ravi" to 2L)))
    }

    private class Pretend(site: Site, override val savesByComparing: Boolean) : SyncAccount {
        override var isLinked = false
        override val hasKey = true
        override val isKeyBuiltIn = true
        var lists = SiteLists(emptyList(), emptyList())
        var during: () -> Unit = {}
        val told: MutableList<String> = java.util.Collections.synchronizedList(mutableListOf<String>())
        override fun saveKey(id: String, secret: String) = Unit
        override fun forget() { isLinked = false }
        override suspend fun flush() = true
        override suspend fun lists(stamp: String) = lists.also { during() }
        override suspend fun changeList(add: List<CatalogItem>, remove: List<CatalogItem>) { told += "+${add.map { it.id }} -${remove.map { it.id }}" }
        var seen: (CatalogItem) -> Unit = {}
        override suspend fun onSaved(item: CatalogItem, saved: Boolean) { seen(item); told += "saved ${item.id} $saved" }
        override suspend fun onWatched(item: CatalogItem, watched: Boolean) { told += "watched ${item.id} $watched" }
        override suspend fun onPlaying(item: CatalogItem, videoId: String, spot: EpisodeSpot?, percent: Float, playing: Boolean) { seen(item); told += "plays $videoId" }
    }

    private val accounts = mutableMapOf<String, Pretend>()
    private val session = AppSession(storage)
    private val profiles = ProfilesViewModel(storage, session)
    private val library = LibraryViewModel(storage, profiles, session)
    private val sync = SyncViewModel(storage, library, profiles, session) { site, person -> at(site, person) }
    private fun at(site: Site, person: String) = accounts.getOrPut("$site $person") { Pretend(site, site == Site.SIMKL) }
    private fun watchAs(id: String) { profiles.activeProfile = profiles.profiles.first { it.id == id } }
    private val saved get() = library.savedItems.map { it.id }
    /** What is sent leaves on another thread. */
    private fun Pretend.hears(vararg what: String) {
        val end = System.currentTimeMillis() + 5_000
        while (told.size < what.size && System.currentTimeMillis() < end) Thread.sleep(10)
        assertEquals(what.toList(), told.toList())
        told.clear()
    }

    @Test fun everyProfileHasItsOwnAccounts() {
        watchAs("p1")
        val ashas = at(Site.TRAKT, "p1").apply { isLinked = true }
        val ravis = at(Site.TRAKT, "p2")
        assertTrue(sync.of(Site.TRAKT).isLinked)
        sync.onPlaying(title("tt1"), "tt1", null, 95f, false)
        ashas.hears("plays tt1")
        watchAs("p2")
        assertFalse(sync.of(Site.TRAKT).isLinked)
        sync.onPlaying(title("tt2"), "tt2", null, 95f, false)
        ravis.isLinked = true
        sync.onWatched(title("tt3"), true)
        ravis.hears("watched tt3 true")
        ashas.hears()
        // Each profile has its own switches.
        sync.sendsWatched = false
        sync.onWatched(title("tt4"), true)
        watchAs("p1")
        assertTrue(sync.sendsWatched)
        sync.onWatched(title("tt5"), true)
        ashas.hears("watched tt5 true")
        ravis.hears()
    }

    @Test fun savedStaysSafe() {
        watchAs("p1")
        val link = sync.of(Site.TRAKT)
        val there = at(Site.TRAKT, "p1").apply { isLinked = true }
        library.savedItems.addAll(listOf(title("tt1"), title("tt2")))
        there.lists = SiteLists(listOf(title("tt3")), listOf("movie:tt9"))
        link.syncNow(quiet = true)
        there.hears("+[tt1, tt2] -[]")
        assertEquals(listOf("tt3", "tt1", "tt2"), saved)
        assertTrue("movie:tt9" in library.watchedKeys)
        // The website never heard of tt2. It is still saved here.
        there.lists = SiteLists(listOf(title("tt3"), title("tt1")), emptyList())
        repeat(3) { link.syncNow(quiet = true) }
        assertEquals(listOf("tt3", "tt1", "tt2"), saved)
        there.told.clear()
        // Taken off the list there: gone here too.
        there.lists = SiteLists(listOf(title("tt1")), emptyList())
        link.syncNow(quiet = true)
        assertEquals(listOf("tt1", "tt2"), saved)
        there.told.clear()
        // With the switch off nothing is changed on either side.
        sync.sendsSaved = false
        there.lists = SiteLists(listOf(title("tt8")), emptyList())
        link.syncNow(quiet = true)
        assertEquals(listOf("tt1", "tt2"), saved)
        there.hears()
    }

    @Test fun titlesOfEveryAddOnAreSent() {
        watchAs("p1")
        val asked = java.util.Collections.synchronizedList(mutableListOf<String>())
        val sync = SyncViewModel(storage, library, profiles, session, find = { item -> asked += item.id; if (item.id == "gone") throw java.io.IOException() else when (item.id) { "tmdb:5" -> item.copy(imdbKey = "tt5"); "o1" -> item.copy(imdbKey = "tt61", type = "series"); else -> item } }) { site, person -> at(site, person) }
        val there = at(Site.TRAKT, "p1").apply { isLinked = true }
        val ids = java.util.Collections.synchronizedList(mutableListOf<String?>())
        there.seen = { ids += it.imdbId }
        val show = title("tmdb:5").copy(type = "series")
        sync.onSaved(show, true); there.hears("saved tmdb:5 true")
        sync.onPlaying(title("own").copy(type = "series"), "tt7:1:2", EpisodeSpot(1, 2), 95f, false); there.hears("plays tt7:1:2")
        sync.onPlaying(show, "kitsu:9:2", EpisodeSpot(1, 2), 95f, false); there.hears("plays kitsu:9:2")
        sync.onSaved(title("gone"), true); there.hears("saved gone true")
        assertEquals("by its number, by its episode, not at all, no answer", listOf("tt5", "tt7", null, null), ids.toList())
        assertEquals("only where it is needed", listOf("tmdb:5", "gone"), asked.toList())
        // Titles that are saved already get their number too, and keep it.
        library.savedItems.addAll(listOf(show, title("nobody"), title("tt1")))
        there.lists = SiteLists(emptyList(), emptyList())
        sync.of(Site.TRAKT).syncNow(quiet = true)
        there.hears("+[tmdb:5, tt1] -[]")
        assertEquals(listOf("tt5", null, "tt1"), library.savedItems.map { it.imdbId })
        assertEquals("the add-on still knows its title", "tmdb:5", saved.first())
        // Seen on a phone: an add-on that calls everything "other". The number was found, and the title still not sent.
        var type = ""
        there.seen = { type = it.type }
        val other = title("o1").copy(type = "other")
        sync.onSaved(other, true); there.hears("saved o1 true")
        assertEquals("series", type)
        library.savedItems.add(0, other)
        sync.of(Site.TRAKT).syncNow(quiet = true)
        there.hears("+[o1, tmdb:5, tt1] -[]")
        assertEquals("it stays what the add-on calls it", "other" to "tt61", library.savedItems.first().let { it.type to it.imdbId })
        assertEquals("named on the page", listOf("nobody"), sync.unmatched.map { it.id })
    }

    @Test fun aniListGetsWhatWasSavedBeforeItWasConnected() {
        val added = java.util.Collections.synchronizedList(mutableListOf<Int>())
        val server = okhttp3.mockwebserver.MockWebServer()
        server.dispatcher = object : okhttp3.mockwebserver.Dispatcher() {
            override fun dispatch(request: okhttp3.mockwebserver.RecordedRequest): okhttp3.mockwebserver.MockResponse {
                val body = request.body.readUtf8()
                if ("mutation" in body) added += org.json.JSONObject(body).getJSONObject("variables").getInt("media")
                return okhttp3.mockwebserver.MockResponse().setBody(
                    if (request.path!!.startsWith("/numbers")) """[{"anilist":${request.path!!.substringAfter("id=tt").substringBefore('&')},"thetvdb-season":1,"media":"TV"}]"""
                    else """{"data":{"Media":{"episodes":12,"mediaListEntry":null},"SaveMediaListEntry":{"id":1}}}""",
                )
            }
        }
        server.start()
        try {
            watchAs("p1")
            val at = server.url("").toString().trimEnd('/')
            storage.saveString("anilist_access@p1", "L1")
            val real = SyncViewModel(storage, library, profiles, session) { site, person -> if (site == Site.ANILIST) AniListAccount(storage, at, person, AnimeNumbers("$at/numbers")) else at(site, person) }
            val link = real.of(Site.ANILIST)
            fun sync() {
                link.syncNow(quiet = true)
                val end = System.currentTimeMillis() + 5_000
                while (link.isBusy && System.currentTimeMillis() < end) { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(10) }
                assertFalse(link.isBusy)
            }
            fun anime(id: String) = title(id).copy(type = "series", genres = listOf("Animation"))
            library.savedItems.addAll(listOf(anime("tt901"), title("tt902").copy(genres = listOf("Drama")), anime("tt903")))
            sync()
            assertEquals(listOf(901, 903), added.toList())
            assertEquals(AniListAccount.Fate.SENT, link.lastFate!!.first)
            library.savedItems.add(anime("tt904"))
            sync()
            assertEquals("each only once", listOf(901, 903, 904), added.toList())
        } finally { server.shutdown() }
    }

    @Test fun aSwitchOfProfileInTheMiddleChangesNothing() {
        watchAs("p1")
        library.savedItems.add(title("tt1"))
        val there = at(Site.SIMKL, "p1").apply { isLinked = true; lists = SiteLists(listOf(title("tt3")), listOf("movie:tt9")); during = { watchAs("p2") } }
        sync.of(Site.SIMKL).syncNow(quiet = true)
        assertEquals("p2", profiles.activeProfile.id)
        assertTrue(saved.isEmpty() && library.watchedKeys.isEmpty())
        there.hears()
    }

    @Test fun simklComparesHalfAMinuteLater() {
        watchAs("p1")
        val there = at(Site.SIMKL, "p1").apply { isLinked = true }
        for (id in listOf("tt1", "tt2")) { library.toggleSaved(title(id)); sync.onSaved(title(id), true) }
        ShadowLooper.idleMainLooper()
        there.hears()
        ShadowLooper.idleMainLooper(31, java.util.concurrent.TimeUnit.SECONDS)
        there.hears("+[tt2, tt1] -[]")
        // Taken out again before the website was read a second time.
        there.lists = SiteLists(listOf(title("tt1"), title("tt2")), emptyList())
        library.toggleSaved(title("tt2")); sync.onSaved(title("tt2"), false)
        ShadowLooper.idleMainLooper(31, java.util.concurrent.TimeUnit.SECONDS)
        there.hears("+[] -[tt2]")
        assertEquals(listOf("tt1"), saved)
    }

    @Test fun disconnectingKeepsWhatIsSaved() {
        watchAs("p1")
        val link = sync.of(Site.TRAKT)
        at(Site.TRAKT, "p1").apply { isLinked = true; lists = SiteLists(listOf(title("tt1")), emptyList()) }
        link.syncNow()
        assertNotNull(link.lastSync.takeIf { it > 0 })
        link.unlink()
        assertFalse(link.isLinked)
        assertEquals(listOf("tt1"), saved)
    }
}
