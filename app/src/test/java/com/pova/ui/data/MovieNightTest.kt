package com.pova.ui.data

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.pova.ui.data.db.PovaDatabase
import com.pova.ui.model.AppSession
import com.pova.ui.model.DiscoverViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class MovieNightTest {
    /** Add-ons that call every title "other" and say nothing about genre or length in their lists. */
    @Test fun filmsCalledOtherAreFound() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val server = MockWebServer().apply { dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val id = request.path!!.substringAfterLast('/').removeSuffix(".json")
                val genre = if (id == "funny") "Comedy" else "Horror"
                return if ("/meta/" !in request.path!!) MockResponse().setResponseCode(404)
                else MockResponse().setBody("""{"meta":{"id":"$id","name":"The $id one","description":"x","runtime":"100 min","genres":["$genre"]}}""")
            }
        }; start() }
        val url = server.url("/").toString().removeSuffix("/")
        val before = CinemetaEnricher.base; CinemetaEnricher.base = url
        try {
            val storage = PovaStorage(context, Room.inMemoryDatabaseBuilder(context, PovaDatabase::class.java).allowMainThreadQueries().build(), CoroutineScope(Dispatchers.IO)).also { runBlocking { it.hydrate() } }
            val session = AppSession(storage)
            session.installedAddons.add(InstalledAddon(id = "a", name = "A", description = "", manifestUrl = "$url/manifest.json", baseUrl = url, version = "1", types = listOf("other"), resources = listOf("meta"), catalogs = emptyList(), enabled = true))
            fun other(id: String, name: String = "The $id one", from: String = url) = CatalogItem(id, "other", name, null, null, description = "", year = "", rating = "", genres = emptyList(), addonName = "A", addonBaseUrl = from)
            val all = listOf(other("funny"), other("scary"), other("show", "Dark Season 2"), other("seen"))
            val watched = setOf("other:seen")
            val model = DiscoverViewModel(storage, session)
            assertEquals("any mood", listOf("funny", "scary"), model.matches(all, watched, null, TimeLeft.ANY).map { it.item.id })
            fun look(mood: Mood?, time: TimeLeft): List<String> {
                model.mood = mood; model.time = time
                model.measure(context, all, watched)
                val until = System.currentTimeMillis() + 15_000
                do { Shadows.shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(20) } while (model.isMeasuring && System.currentTimeMillis() < until)
                return model.matches(all, watched, mood, time).map { it.item.id }
            }
            assertEquals(listOf("funny"), look(Mood.LAUGH, TimeLeft.ANY))
            assertEquals(listOf("scary"), look(Mood.SCARE, TimeLeft.MEDIUM))
            assertEquals(emptyList<String>(), look(Mood.SCARE, TimeLeft.LONG))
        } finally { CinemetaEnricher.base = before; server.shutdown() }
    }

    /** The add-on's own page tells films from shows, then the name. What nobody knows stays unsure. */
    @Test fun showsAreToldFromFilms() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val asked = java.util.concurrent.atomic.AtomicInteger()
        val server = MockWebServer().apply { dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = request.path!!.let { path -> asked.incrementAndGet(); when {
                "/meta/other/show" in path -> MockResponse().setBody("""{"meta":{"id":"show","name":"A show","videos":[{"id":"a","season":1,"episode":1},{"id":"b","season":1,"episode":2}]}}""")
                "/meta/other/film" in path -> MockResponse().setBody("""{"meta":{"id":"film","name":"A film","description":"x"}}""")
                "/catalog/series/" in path && "Young" in path -> MockResponse().setBody("""{"metas":[{"id":"tt1","name":"Young Sheldon","releaseInfo":"2017-2024"}]}""")
                "/catalog/" in path -> MockResponse().setBody("""{"metas":[]}""")
                else -> MockResponse().setResponseCode(404)
            } }
        }; start() }
        val url = server.url("/").toString().removeSuffix("/")
        val before = CinemetaEnricher.base; CinemetaEnricher.base = url
        try {
            val storage = PovaStorage(context, Room.inMemoryDatabaseBuilder(context, PovaDatabase::class.java).allowMainThreadQueries().build(), CoroutineScope(Dispatchers.IO)).also { runBlocking { it.hydrate() } }
            val session = AppSession(storage)
            session.installedAddons.clear()
            session.installedAddons.add(InstalledAddon(id = "a", name = "A", description = "", manifestUrl = "$url/manifest.json", baseUrl = url, version = "1", types = listOf("other"), resources = listOf("meta"), catalogs = emptyList(), enabled = true))
            fun other(id: String, name: String) = CatalogItem(id, "other", name, null, null, description = "", year = "", rating = "", genres = emptyList(), addonName = "A", addonBaseUrl = url)
            val all = listOf(other("show", "A show"), other("film", "A film"), other("named", "Young Sheldon"), other("nobody", "Nobody Knows This"))
            val settings = com.pova.ui.model.SettingsViewModel(storage, session)
            val picked = runBlocking { com.pova.ui.model.CatalogViewModel(storage, settings, com.pova.ui.model.SearchViewModel(session), session).about(context, all[1]) }
            assertEquals("Pick for me has the story of the add-on's page, and the same title", listOf("x", "film", "other", "A film", url), listOf(picked.description, picked.id, picked.type, picked.title, picked.addonBaseUrl))
            asked.set(0)
            val model = DiscoverViewModel(storage, session)
            runBlocking { model.sortOut(all) }
            assertEquals(listOf(true, false, true, null), all.map(session.kinds::isShow))
            val first = asked.get()
            runBlocking { model.sortOut(all) }
            assertEquals("asked once", first, asked.get())
            assertEquals("kept for the next start", listOf(true, false, true, null), all.map(Kinds(storage)::isShow))
        } finally { CinemetaEnricher.base = before; server.shutdown() }
    }

    /** What Trakt, SIMKL and AniList need to know, for an add-on that calls everything "other" and gives no number. */
    @Test fun aTitleCalledOtherGetsItsNumberAndKind() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val server = MockWebServer().apply { dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = request.path!!.let { path -> when {
                "/meta/other/show" in path -> MockResponse().setBody("""{"meta":{"id":"show","name":"Village Office","videos":[{"id":"a","season":1,"episode":1},{"id":"b","season":1,"episode":2}]}}""")
                "/meta/other/king" in path -> MockResponse().setBody("""{"meta":{"id":"king","name":"King","description":"x","releaseInfo":"2026"}}""")
                "/meta/other/hidden" in path -> MockResponse().setBody("""{"meta":{"id":"hidden","name":"Paper Blades","releaseInfo":"2020"}}""")
                "/catalog/series/" in path && "Village" in path -> MockResponse().setBody("""{"metas":[{"id":"tt71","name":"Village Office","releaseInfo":"2020-"}]}""")
                "/catalog/movie/" in path && "King" in path -> MockResponse().setBody("""{"metas":[{"id":"tt72","name":"King","releaseInfo":"2005"},{"id":"tt73","name":"King","releaseInfo":"2026"}]}""")
                "/catalog/series/" in path && "Paper" in path -> MockResponse().setBody("""{"metas":[{"id":"tt74","name":"Paper Blades","releaseInfo":"2020"}]}""")
                "/catalog/movie/" in path && "Two" in path -> MockResponse().setBody("""{"metas":[{"id":"tt75","name":"Two Alike","releaseInfo":"2001"},{"id":"tt76","name":"Two Alike","releaseInfo":"2011"}]}""")
                "/catalog/" in path -> MockResponse().setBody("""{"metas":[]}""")
                "/meta/series/tt71" in path -> MockResponse().setBody("""{"meta":{"id":"tt71","type":"series","name":"Village Office","genres":["Comedy"]}}""")
                "/meta/movie/tt73" in path -> MockResponse().setBody("""{"meta":{"id":"tt73","type":"movie","name":"King","genres":["Action"]}}""")
                "/meta/series/tt74" in path -> MockResponse().setBody("""{"meta":{"id":"tt74","type":"series","name":"Paper Blades","genres":["Animation"]}}""")
                else -> MockResponse().setResponseCode(404)
            } }
        }; start() }
        val url = server.url("/").toString().removeSuffix("/")
        val before = CinemetaEnricher.base; CinemetaEnricher.base = url
        try {
            val addon = InstalledAddon(id = "a", name = "A", description = "", manifestUrl = "$url/manifest.json", baseUrl = url, version = "1", types = listOf("other"), resources = listOf("meta"), catalogs = emptyList(), enabled = true)
            fun found(id: String, name: String) = runBlocking {
                TitleFinder(context, listOf(addon), "").find(CatalogItem(id, "other", name, null, null, description = "", year = "", rating = "", genres = emptyList(), addonName = "A", addonBaseUrl = url))
            }.let { it.imdbId to it.type }
            assertEquals("a show, by its episodes", "tt71" to "series", found("show", "Village Office"))
            assertEquals("the year is only on the page", "tt73" to "movie", found("king", "King"))
            assertEquals("the name is only on the page", "tt74" to "series", found("hidden", "\u200b"))
            assertEquals("two films: nothing is guessed", null to "other", found("two", "Two Alike"))
            assertEquals("the number is there", "tt73" to "movie", found("tt73", "King"))
        } finally { CinemetaEnricher.base = before; server.shutdown() }
    }

    /** A page that was open before is there at once, with today's place in the film. */
    @Test fun detailsAreRemembered() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val asked = java.util.concurrent.atomic.AtomicInteger()
        val server = MockWebServer().apply { dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                if ("/meta/other/" !in request.path!!) MockResponse().setResponseCode(404)
                else MockResponse().setBody("""{"meta":{"id":"a","name":"The one","description":"The story","runtime":"100 min"}}""").also { asked.incrementAndGet() }
        }; start() }
        val url = server.url("/").toString().removeSuffix("/")
        val before = CinemetaEnricher.base; CinemetaEnricher.base = url
        try {
            val storage = PovaStorage(context, Room.inMemoryDatabaseBuilder(context, PovaDatabase::class.java).allowMainThreadQueries().build(), CoroutineScope(Dispatchers.IO)).also { runBlocking { it.hydrate() } }
            val session = AppSession(storage)
            session.installedAddons.add(InstalledAddon(id = "a", name = "A", description = "", manifestUrl = "$url/manifest.json", baseUrl = url, version = "1", types = listOf("other"), resources = listOf("meta"), catalogs = emptyList(), enabled = true))
            val item = CatalogItem("a", "other", "The one", null, null, description = "", year = "", rating = "", genres = emptyList(), addonName = "A", addonBaseUrl = url)
            val model = com.pova.ui.model.DetailsViewModel(storage, com.pova.ui.model.SettingsViewModel(storage, session), session)
            model.openDetails(item)
            assertEquals(true, model.isLoadingDetails)
            runBlocking { model.loadDetails(item, context) }
            assertEquals("The story", model.detailsMeta?.item?.description)
            val first = asked.get()
            val later = item.copy(positionMs = 5_000)
            model.openDetails(later)
            assertEquals("The story", model.detailsMeta?.item?.description)
            assertEquals(5_000L, model.detailsMeta?.item?.positionMs)
            assertEquals(false, model.isLoadingDetails)
            runBlocking { model.loadDetails(later, context) }
            assertEquals("not asked again", first, asked.get())
        } finally { CinemetaEnricher.base = before; server.shutdown() }
    }

    /** The add-on gives the year only on the page itself. The pictures are looked for again then, and do not keep the page loading. */
    @Test fun picturesAreFoundOnceTheYearIsKnown() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val server = MockWebServer().apply { dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = request.path!!.let { path -> when {
                "/meta/other/" in path -> MockResponse().setBody("""{"meta":{"id":"k","name":"King","description":"The story","releaseInfo":"2026","genres":["Action"]}}""")
                "/search/multi" in path -> MockResponse().setBody("""{"results":[{"id":1,"media_type":"movie","title":"King","release_date":"2005-01-01"},{"id":2,"media_type":"movie","title":"King","release_date":"2026-01-01"}]}""")
                "/movie/2?append_to_response=recommendations" in path -> MockResponse().setBody("""{"watch/providers":{"results":{"IN":{"flatrate":[{"provider_name":"Netflix"}]}}}}""")
                "append_to_response=images" in path -> MockResponse().setHeadersDelay(1500, java.util.concurrent.TimeUnit.MILLISECONDS).setBody("""{"original_language":"hi","images":{"backdrops":[{"file_path":"/wide.jpg","iso_639_1":null}],"logos":[{"file_path":"/logo.png","iso_639_1":"en"}]}}""")
                else -> MockResponse().setResponseCode(404)
            } }
        }; start() }
        val url = server.url("/").toString().removeSuffix("/")
        val before = CinemetaEnricher.base to CinemetaEnricher.tmdbBase; CinemetaEnricher.base = url; CinemetaEnricher.tmdbBase = url
        try {
            val storage = PovaStorage(context, Room.inMemoryDatabaseBuilder(context, PovaDatabase::class.java).allowMainThreadQueries().build(), CoroutineScope(Dispatchers.IO)).also { runBlocking { it.hydrate() } }
            storage.saveString("daily_token", "token")
            val session = AppSession(storage)
            session.installedAddons.add(InstalledAddon(id = "a", name = "A", description = "", manifestUrl = "$url/manifest.json", baseUrl = url, version = "1", types = listOf("other"), resources = listOf("meta"), catalogs = emptyList(), enabled = true))
            val settings = com.pova.ui.model.SettingsViewModel(storage, session).apply { tmdbMasterEnabled = true; tmdbArtworkEnabled = true }
            val model = com.pova.ui.model.DetailsViewModel(storage, settings, session)
            val item = CatalogItem("k", "other", "King", null, null, description = "", year = "", rating = "", genres = emptyList(), addonName = "A", addonBaseUrl = url)
            model.openDetails(item)
            var readyFirst = false
            runBlocking {
                val extras = async { model.loadExtras(item, "IN") }
                val load = async { model.loadDetails(item, context) }
                while (!load.isCompleted || !extras.isCompleted) {
                    androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
                    if (!model.isLoadingDetails && model.art?.wide == null) readyFirst = true
                    kotlinx.coroutines.delay(20)
                }
                load.await()
            }
            assertEquals("where to watch waits for the year too", listOf("Netflix"), model.extras.offers?.stream)
            assertEquals("The story", model.detailsMeta?.item?.description)
            assertEquals("https://image.tmdb.org/t/p/w1280/wide.jpg", model.art?.wide)
            assertEquals(listOf("https://image.tmdb.org/t/p/w500/logo.png"), model.art?.logos)
            assertEquals("the page did not wait for pictures", true, readyFirst)
        } finally { CinemetaEnricher.base = before.first; CinemetaEnricher.tmdbBase = before.second; server.shutdown() }
    }

    /** Seen on a phone: the list has a year, but only the page has the full name. The logo was looked for once, too early, and never again. */
    @Test fun picturesAreLookedForAgainWithTheFullName() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val server = MockWebServer().apply { dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = request.path!!.let { path -> when {
                "/meta/other/" in path -> MockResponse().setBody("""{"meta":{"id":"k","name":"Vimal Khanna","releaseInfo":"2026","genres":["Action"]}}""")
                "/search/multi" in path && "Vimal%20Khanna" in path -> MockResponse().setBody("""{"results":[{"id":2,"media_type":"tv","name":"Vimal Khanna","first_air_date":"2026-01-01","overview":"An accountant flees."}]}""")
                "/search/" in path -> MockResponse().setBody("""{"results":[]}""")
                "append_to_response=images" in path && "/tv/2" in path -> MockResponse().setBody("""{"original_language":"hi","images":{"backdrops":[{"file_path":"/wide.jpg","iso_639_1":null}],"logos":[{"file_path":"/logo.png","iso_639_1":"hi"}]}}""")
                else -> MockResponse().setResponseCode(404)
            } }
        }; start() }
        val url = server.url("/").toString().removeSuffix("/")
        val before = CinemetaEnricher.base to CinemetaEnricher.tmdbBase; CinemetaEnricher.base = url; CinemetaEnricher.tmdbBase = url
        try {
            val storage = PovaStorage(context, Room.inMemoryDatabaseBuilder(context, PovaDatabase::class.java).allowMainThreadQueries().build(), CoroutineScope(Dispatchers.IO)).also { runBlocking { it.hydrate() } }
            storage.saveString("daily_token", "token")
            val session = AppSession(storage)
            session.installedAddons.add(InstalledAddon(id = "a", name = "A", description = "", manifestUrl = "$url/manifest.json", baseUrl = url, version = "1", types = listOf("other"), resources = listOf("meta"), catalogs = emptyList(), enabled = true))
            val settings = com.pova.ui.model.SettingsViewModel(storage, session).apply { tmdbMasterEnabled = true; tmdbArtworkEnabled = true }
            val model = com.pova.ui.model.DetailsViewModel(storage, settings, session)
            val item = CatalogItem("k", "other", "Khanna Prime", null, null, description = "", year = "2026", rating = "", genres = emptyList(), addonName = "A", addonBaseUrl = url)
            model.openDetails(item)
            runBlocking { model.loadDetails(item, context) }
            assertEquals("https://image.tmdb.org/t/p/w1280/wide.jpg", model.art?.wide)
            assertEquals(listOf("https://image.tmdb.org/t/p/w500/logo.png"), model.art?.logos)
            assertEquals("An accountant flees.", model.detailsMeta?.item?.description)
            assertEquals("nothing more is on its way", false, model.isLookingForArt)
            // The next page of this title has the logo at once, also after a restart.
            val restarted = com.pova.ui.model.DetailsViewModel(storage, settings, AppSession(storage))
            restarted.openDetails(item)
            assertEquals(listOf("https://image.tmdb.org/t/p/w500/logo.png"), restarted.art?.logos)
            restarted.forgetPages()
            restarted.openDetails(item)
            assertEquals("not after the cache was cleared", null, restarted.art)
            // The same when the page is opened again and already known.
            model.openDetails(item)
            runBlocking { model.loadDetails(item, context) }
            assertEquals("https://image.tmdb.org/t/p/w1280/wide.jpg", model.art?.wide)
        } finally { CinemetaEnricher.base = before.first; CinemetaEnricher.tmdbBase = before.second; server.shutdown() }
    }

    /** The list has only the name, which two films have. The add-on's own page has the year, and with it the hero finds the right one. */
    @Test fun theHeroAsksTheAddonForTheYear() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val asked = java.util.concurrent.atomic.AtomicInteger()
        val server = MockWebServer().apply { dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = request.path!!.let { path -> when {
                "/meta/other/" in path -> { asked.incrementAndGet(); MockResponse().setBody("""{"meta":{"id":"k","name":"Crown","description":"The story","releaseInfo":"2026","genres":["Action"]}}""") }
                "/search/multi" in path -> MockResponse().setBody("""{"results":[{"id":1,"media_type":"movie","title":"Crown","release_date":"2005-01-01","backdrop_path":"/old.jpg"},{"id":2,"media_type":"movie","title":"Crown","release_date":"2026-01-01","backdrop_path":"/new.jpg"}]}""")
                "/movie/2" in path -> MockResponse().setBody("""{"id":2,"original_language":"hi","images":{"backdrops":[{"file_path":"/wide.jpg","iso_639_1":null}],"logos":[{"file_path":"/logo.png","iso_639_1":"en"}]},"logos":[{"file_path":"/logo.png","iso_639_1":"en"}],"backdrops":[{"file_path":"/wide.jpg","iso_639_1":null}]}""")
                else -> MockResponse().setResponseCode(404)
            } }
        }; start() }
        val url = server.url("/").toString().removeSuffix("/")
        val before = CinemetaEnricher.base to CinemetaEnricher.tmdbBase; CinemetaEnricher.base = url; CinemetaEnricher.tmdbBase = url
        try {
            val storage = PovaStorage(context, Room.inMemoryDatabaseBuilder(context, PovaDatabase::class.java).allowMainThreadQueries().build(), CoroutineScope(Dispatchers.IO)).also { runBlocking { it.hydrate() } }
            storage.saveString("daily_token", "token")
            val session = AppSession(storage)
            session.installedAddons.clear()
            session.installedAddons.add(InstalledAddon(id = "a", name = "A", description = "", manifestUrl = "$url/manifest.json", baseUrl = url, version = "1", types = listOf("other"), resources = listOf("meta"), catalogs = emptyList(), enabled = true))
            val settings = com.pova.ui.model.SettingsViewModel(storage, session).apply { tmdbMasterEnabled = true; tmdbArtworkEnabled = true }
            val model = com.pova.ui.model.CatalogViewModel(storage, settings, com.pova.ui.model.SearchViewModel(session), session)
            val poster = "https://pictures.test/crown.jpg"
            model.heroItems.add(CatalogItem("k", "other", "Crown", poster, poster, description = "", year = "", rating = "", genres = emptyList(), addonName = "A", addonBaseUrl = url))
            runBlocking { model.enrichHeroItems(context); model.enrichHeroItems(context) }
            val shown = model.heroItems.single()
            assertEquals("still the add-on's title", listOf("k", "other", "Crown", url, poster), listOf(shown.id, shown.type, shown.title, shown.addonBaseUrl, shown.posterUrl))
            assertEquals("2026", shown.year)
            assertEquals("https://image.tmdb.org/t/p/w500/logo.png", shown.logoUrl)
            assertEquals("a picture of the right film", true, shown.backgroundUrl.orEmpty().let { "/new.jpg" in it || "/wide.jpg" in it })
            assertEquals("asked once", 1, asked.get())
        } finally { CinemetaEnricher.base = before.first; CinemetaEnricher.tmdbBase = before.second; server.shutdown() }
    }
}
