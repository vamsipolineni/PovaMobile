package com.pova.ui.data

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.pova.ui.data.db.PovaDatabase
import com.pova.ui.model.AppSession
import com.pova.ui.model.CatalogViewModel
import com.pova.ui.model.SearchViewModel
import com.pova.ui.model.SettingsViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/** Switching an add-on off and on again brings everything back, without starting pova again. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class AddonSwitchTest {
    private val server = MockWebServer()
    private val asked = java.util.Collections.synchronizedList(mutableListOf<String>())
    @Volatile private var failures = 0
    private val tmdb = mutableMapOf<String, String>()
    private val before = CinemetaEnricher.base to CinemetaEnricher.tmdbBase
    private lateinit var storage: PovaStorage
    private lateinit var session: AppSession
    private lateinit var catalog: CatalogViewModel
    private lateinit var settings: SettingsViewModel

    @Before fun start() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val name = request.path!!.split('/')[1]
                tmdb.entries.firstOrNull { request.path!!.startsWith("/tmdb/" + it.key) }?.let { return MockResponse().setBody(it.value) }
                if (name == "meta" && "tt77" in request.path!!) return MockResponse().setBody(
                    """{"meta":{"id":"tt77","name":"Rain","releaseInfo":"2024","imdbRating":"7.1","runtime":"100 min","status":"Released","genres":["Drama"],"description":"Rain.","logo":"https://images.metahub.space/logo/medium/tt77/img","background":"https://images.metahub.space/background/medium/tt77/img"}}""")
                if (name == "tmdb" || name == "meta") return MockResponse().setResponseCode(404)
                asked.add(name)
                if (name == "b" && failures-- > 0) return MockResponse().setResponseCode(503)
                return MockResponse().setBody("""{"metas":[{"id":"tt${name}1","type":"movie","name":"Film $name 1"},{"id":"tt${name}2","type":"movie","name":"Film $name 2"}]}""")
            }
        }
        server.start()
        server.url("/").toString().removeSuffix("/").let { CinemetaEnricher.base = it; CinemetaEnricher.tmdbBase = "$it/tmdb" }
    }
    @After fun stop() { CinemetaEnricher.base = before.first; CinemetaEnricher.tmdbBase = before.second; server.shutdown() }

    private fun addon(name: String, on: Boolean) = server.url("/$name").toString().let {
        InstalledAddon(name, name.uppercase(), "", "$it/manifest.json", it, "1", listOf("movie"), listOf("catalog"), listOf(AddonCatalog("movie", "top", "Top")), on)
    }
    private fun app(vararg addons: InstalledAddon, prepare: (PovaStorage) -> Unit = {}) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, PovaDatabase::class.java).allowMainThreadQueries().build()
        storage = PovaStorage(context, db, CoroutineScope(Dispatchers.IO)).also { runBlocking { it.hydrate() } }
        storage.saveAddons(addons.toList())
        prepare(storage)
        session = AppSession(storage)
        settings = SettingsViewModel(storage, session)
        catalog = CatalogViewModel(storage, settings, SearchViewModel(session), session)
        catalog.syncCatalogs()
        settle()
    }
    private fun settle() {
        val end = System.currentTimeMillis() + 10_000
        do { Thread.sleep(20); ShadowLooper.idleMainLooper(100, java.util.concurrent.TimeUnit.MILLISECONDS) } while (catalog.isLoadingHome && System.currentTimeMillis() < end)
        assertTrue("still loading", !catalog.isLoadingHome)
    }
    private fun switch(name: String) {
        runBlocking { catalog.toggleAddonEnabled(session.installedAddons.first { it.id == name }) }
        settle()
    }
    private val rows get() = catalog.catalogRows.map { it.items.first().title }
    private val hero get() = catalog.heroItems.map { it.title }

    @Test fun oneThatWasOffAtTheStartComesOn() {
        app(addon("a", true), addon("b", false))
        assertEquals(listOf("Film a 1"), rows)
        switch("b")
        assertEquals(listOf("Film a 1", "Film b 1"), rows)
        switch("a")
        assertEquals(listOf("Film b 1"), rows)
        assertEquals(listOf("Film b 1", "Film b 2"), hero)
        switch("a")
        assertEquals(listOf("Film a 1", "Film b 1"), rows)
        assertEquals("Film a 1", hero.first())
    }

    @Test fun theOnlyOneComesBack() {
        app(addon("b", false))
        assertEquals(emptyList<String>(), rows)
        repeat(2) {
            switch("b")
            assertEquals(listOf("Film b 1"), rows)
            assertEquals("Film b 1", hero.first())
            switch("b")
            assertEquals(emptyList<String>(), rows + hero)
        }
    }

    @Test fun oneThatStumblesIsAskedAgain() {
        app(addon("a", true), addon("b", false))
        failures = 1
        switch("b")
        assertEquals(listOf("Film a 1", "Film b 1"), rows)
    }

    @Test fun itsRowsAreThereAtOnceWhileItDoesNotAnswer() {
        app(addon("a", true), addon("b", true))
        switch("b")
        failures = 9
        switch("b")
        assertEquals("what it showed before", listOf("Film a 1", "Film b 1"), rows)
    }

    @Test fun theOthersAreLeftAlone() {
        app(addon("a", true), addon("b", false))
        asked.clear()
        switch("b")
        assertEquals(listOf("b"), asked.toList())
    }

    @Test fun switchingTwoQuicklyLoadsBoth() {
        app(addon("a", false), addon("b", false))
        runBlocking { listOf("a", "b").forEach { name -> catalog.toggleAddonEnabled(session.installedAddons.first { it.id == name }) } }
        settle()
        assertEquals(listOf("Film a 1", "Film b 1"), rows)
    }

    /** MetaHub has an address for every number. TMDB knows the logo when there is nothing behind it. */
    @Test fun theLargeFilmsGetTheLogoOfTmdbToo() {
        tmdb["find/tt77"] = """{"movie_results":[{"id":20,"title":"Rain"}],"tv_results":[]}"""
        tmdb["movie/20?"] = """{"id":20,"original_language":"te","images":{"backdrops":[],"logos":[{"file_path":"/te.png","iso_639_1":"te","vote_average":2.0}]}}"""
        app(addon("a", false), prepare = { it.saveString("daily_token", "k"); it.saveBool("tmdb_master", true) })
        assertTrue("TMDB is on", settings.tmdbMasterEnabled && settings.tmdbArtworkEnabled)
        val film = title("tt77", "Rain").copy(addonBaseUrl = "x")
        catalog.heroItems.add(film)
        runBlocking { catalog.enrichHeroItems(ApplicationProvider.getApplicationContext()) }
        val logos = catalog.logosOf(catalog.heroItems.single())
        assertEquals(listOf("https://image.tmdb.org/t/p/w500/te.png", "https://images.metahub.space/logo/large/tt77/img"), logos)
    }
}
