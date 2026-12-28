package com.pova.ui.data

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.pova.ui.data.db.PovaDatabase
import com.pova.ui.model.AppSession
import com.pova.ui.model.DetailsViewModel
import com.pova.ui.model.DiscoverViewModel
import com.pova.ui.model.SettingsViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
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
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** Seen on a phone: an add-on whose list has only pictures. The name is on the page of the title, and that one does not always answer. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class NamelessTitleTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val server = MockWebServer()
    private val asked = AtomicInteger()
    private val page = """{"meta":{"id":"a","name":"The Man with the Bag","description":"The story"}}"""
    @Volatile private var answer: (Int) -> MockResponse = { MockResponse().setResponseCode(404) }
    @Volatile private var catalog: (String) -> MockResponse = { MockResponse().setResponseCode(404) }
    private lateinit var url: String
    private lateinit var storage: PovaStorage
    private lateinit var session: AppSession
    private lateinit var model: DetailsViewModel
    private val before = CinemetaEnricher.base

    @Before fun start() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) =
                if ("/meta/other/" in request.path!!) answer(asked.incrementAndGet()) else catalog(request.path!!)
        }
        server.start()
        url = server.url("/").toString().removeSuffix("/")
        CinemetaEnricher.base = url
        CinemetaEnricher.clear(context)
        storage = PovaStorage(context, Room.inMemoryDatabaseBuilder(context, PovaDatabase::class.java).allowMainThreadQueries().build(), CoroutineScope(Dispatchers.IO)).also { runBlocking { it.hydrate() } }
        session = AppSession(storage)
        session.installedAddons.clear()
        session.installedAddons.add(InstalledAddon(id = "a", name = "A", description = "", manifestUrl = "$url/manifest.json", baseUrl = url, version = "1", types = listOf("other"), resources = listOf("meta"), catalogs = emptyList(), enabled = true))
        model = DetailsViewModel(storage, SettingsViewModel(storage, session), session)
    }

    @After fun stop() { CinemetaEnricher.base = before; server.shutdown() }

    private fun title(name: String, id: String = "a") = CatalogItem(id, "other", name, "https://p.test/$id.jpg", null, description = "", year = "", rating = "", genres = emptyList(), addonName = "A", addonBaseUrl = url)

    private fun open(item: CatalogItem) { model.openDetails(item); runBlocking { model.loadDetails(item, context) } }

    @Test fun thePageAsksAgainByItself() {
        answer = { if (it <= 2) MockResponse().setResponseCode(502) else MockResponse().setBody(page) }
        val item = title(".")
        model.openDetails(item)
        var gaveUp = false
        runBlocking {
            val load = async { model.loadDetails(item, context) }
            while (!load.isCompleted) {
                if (!model.isLoadingDetails && !model.isAskingAgain && model.detailsMeta?.item?.hasName != true) gaveUp = true
                delay(5)
            }
        }
        assertEquals("The Man with the Bag" to "The story", model.detailsMeta?.item?.let { it.title to it.description })
        assertEquals("never says in between that there is no name", false, gaveUp)
        assertEquals(false, model.isAskingAgain)
        assertEquals(3, asked.get())
    }

    @Test fun aSlowAddonIsWaitedFor() {
        answer = { MockResponse().setBody(page).setHeadersDelay(10, TimeUnit.SECONDS) }
        open(title("."))
        assertEquals("The Man with the Bag", model.detailsMeta?.item?.title)
        assertEquals(1, asked.get())
    }

    @Test fun anEmptyAnswerIsAskedAgain() {
        answer = { MockResponse().setBody(if (it == 1) """{"meta":null}""" else page) }
        open(title("A name"))
        assertEquals("The story", model.detailsMeta?.item?.description)
    }

    @Test fun aStoryWithoutANameIsKept() {
        answer = { MockResponse().setBody("""{"meta":{"id":"a","name":null,"description":"The story"}}""") }
        open(title("From the list"))
        assertEquals("From the list" to "The story", model.detailsMeta?.item?.let { it.title to it.description })
        assertEquals(1, asked.get())
    }

    /** The add-on gives nothing but the name, and there is no TMDB key. The open catalog knows the rest. */
    @Test fun theFactsComeWithoutTmdb() {
        val down = java.util.concurrent.atomic.AtomicBoolean(true)
        answer = { MockResponse().setBody("""{"meta":{"id":"a","name":"The Man with the Bag","releaseInfo":"2026"}}""") }
        catalog = { path -> when {
            down.get() -> MockResponse().setResponseCode(502)
            "/catalog/movie/" in path -> MockResponse().setBody("""{"metas":[{"id":"tt9","name":"The Man with the Bag","releaseInfo":"2026"}]}""")
            "/catalog/" in path -> MockResponse().setBody("""{"metas":[]}""")
            "/meta/movie/tt9" in path -> MockResponse().setBody("""{"meta":{"id":"tt9","type":"movie","name":"The Man with the Bag","description":"Santa needs help.","imdbRating":"6.5","runtime":"100 min","genres":["Comedy"],"cast":["Somebody"]}}""")
            else -> MockResponse().setResponseCode(404)
        } }
        open(title("."))
        assertEquals("the name is there without the catalog", "The Man with the Bag" to "", model.detailsMeta?.item?.let { it.title to it.description })
        down.set(false)
        // One failure is not remembered as "this title is not there".
        open(title("."))
        val page = model.detailsMeta!!
        assertEquals(listOf("The Man with the Bag", "Santa needs help.", "6.5", "100 min", "Comedy", "Somebody"), listOf(page.item.title, page.item.description, page.item.rating, page.item.runtime, page.item.genres.joinToString(), page.cast.joinToString()))
        assertEquals(false, model.usesArt)
    }

    /** "More like this" without a key: by genre, the most alike first, and never the title itself. */
    @Test fun alikeTitlesComeWithoutTmdb() {
        answer = { MockResponse().setBody("""{"meta":{"id":"a","name":"The Man with the Bag","description":"x","genres":["Comedy","Family"]}}""") }
        fun one(id: String, name: String, genres: String) = """{"id":"$id","name":"$name","poster":"https://p.test/$id.jpg","genres":[$genres]}"""
        catalog = { path -> when {
            "/catalog/movie/top/genre=Comedy" in path -> MockResponse().setBody("""{"metas":[${one("tt1", "Only Funny", "\"Comedy\"")},${one("tt2", "Both", "\"Comedy\",\"Family\"")}]}""")
            "/catalog/movie/top/genre=Family" in path -> MockResponse().setBody("""{"metas":[${one("tt2", "Both", "\"Comedy\",\"Family\"")},${one("tt9", "The Man With The Bag", "\"Family\"")}]}""")
            "/catalog/" in path -> MockResponse().setBody("""{"metas":[]}""")
            else -> MockResponse().setResponseCode(404)
        } }
        val item = title(".")
        model.openDetails(item)
        runBlocking {
            val extras = async { model.loadExtras(item, "IN") }
            val load = async { model.loadDetails(item, context) }
            while (!extras.isCompleted || !load.isCompleted) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); delay(20) }
        }
        assertEquals(listOf("tt2", "tt1"), model.sameGenres.map { it.id })
    }

    /** The large card has rating and genres without TMDB, also when the first try failed. */
    @Test fun theHeroAsksAgainForItsFacts() {
        val tries = AtomicInteger()
        catalog = { path -> when {
            "/catalog/movie/" in path -> if (tries.incrementAndGet() == 1) MockResponse().setResponseCode(502) else MockResponse().setBody("""{"metas":[{"id":"tt9","name":"A Quiet Harbour","releaseInfo":"2024"}]}""")
            "/catalog/" in path -> MockResponse().setBody("""{"metas":[]}""")
            "/meta/movie/tt9" in path -> MockResponse().setBody("""{"meta":{"id":"tt9","type":"movie","name":"A Quiet Harbour","imdbRating":"7.4","genres":["Drama"]}}""")
            else -> MockResponse().setResponseCode(404)
        } }
        val home = com.pova.ui.model.CatalogViewModel(storage, SettingsViewModel(storage, session), com.pova.ui.model.SearchViewModel(session), session)
        home.heroItems.add(title("A Quiet Harbour").copy(year = "2024"))
        runBlocking { home.enrichHeroItems(context) }
        assertEquals("7.4" to listOf("Drama"), home.heroItems.single().let { it.rating to it.genres })
    }

    /** Seen on a phone: a page with everything but the rating. The film and the show have the same name and year. */
    @Test fun onlyTheRatingIsMissing() {
        answer = { MockResponse().setBody("""{"meta":{"id":"a","type":"other","name":"The Clone Wars","releaseInfo":"2008","runtime":"1h 37m","description":"A rescue.","genres":["Animation"],"cast":["Somebody"],"logo":"https://p.test/l.png","trailers":[{"source":"x"}]}}""") }
        catalog = twins
        open(title("The Clone Wars").copy(year = "2008"))
        assertEquals("6.0" to "A rescue.", model.detailsMeta?.item?.let { it.rating to it.description })
        assertEquals("other", model.detailsMeta?.item?.type)
    }

    /** The logo comes from the number, so it needs the right one of the two as well. */
    @Test fun theLogoIsOfTheRightTitle() {
        fun page(id: String, more: String) = """{"meta":{"id":"$id","type":"other","name":"The Clone Wars","releaseInfo":"2008","description":"A rescue.",$more}}"""
        catalog = twins
        answer = { MockResponse().setBody(page("a", """"runtime":"1h 37m"""")) }
        open(title("The Clone Wars").copy(year = "2008"))
        assertEquals("https://images.metahub.space/logo/medium/tt1/img", model.detailsMeta?.item?.logoUrl)
        answer = { MockResponse().setBody(page("b", """"videos":[{"id":"b:1:1","season":1,"episode":1},{"id":"b:2:1","season":2,"episode":1}]""")) }
        open(title("The Clone Wars", "b").copy(year = "2008"))
        assertEquals("https://images.metahub.space/logo/medium/tt2/img" to "8.5", model.detailsMeta?.item?.let { it.logoUrl to it.rating })
    }

    private val twins = { path: String -> when {
        "/catalog/movie/" in path -> MockResponse().setBody("""{"metas":[{"id":"tt1","name":"The Clone Wars","releaseInfo":"2008"}]}""")
        "/catalog/series/" in path -> MockResponse().setBody("""{"metas":[{"id":"tt2","name":"The Clone Wars","releaseInfo":"2008"}]}""")
        "/meta/movie/tt1" in path -> MockResponse().setBody("""{"meta":{"id":"tt1","type":"movie","name":"The Clone Wars","imdbRating":"6.0"}}""")
        "/meta/series/tt2" in path -> MockResponse().setBody("""{"meta":{"id":"tt2","type":"series","name":"The Clone Wars","imdbRating":"8.5"}}""")
        else -> MockResponse().setResponseCode(404)
    } }

    /** An add-on can say one rating in its list and another on its page. The page says what stands on the poster. */
    @Test fun thePageHasTheRatingOfThePoster() {
        answer = { MockResponse().setBody("""{"meta":{"id":"a","type":"other","name":"Eetha","description":"A dancer.","imdbRating":"8.2"}}""") }
        open(title("Eetha").copy(rating = "7.0"))
        assertEquals("7.0", model.detailsMeta?.item?.rating)
    }

    @Test fun itGoesOnWhenTheConnectionComesBack() {
        answer = { if (it == 1) MockResponse().setResponseCode(502) else MockResponse().setBody(page) }
        val item = title(".")
        session.isOffline = true
        model.openDetails(item)
        runBlocking {
            val load = async { model.loadDetails(item, context) }
            delay(3_500)
            assertEquals("nothing turns while there is no connection", false, model.isAskingAgain || model.isLoadingDetails)
            session.isOffline = false
            androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
            load.await()
        }
        assertEquals("The Man with the Bag", model.detailsMeta?.item?.title)
    }

    @Test fun aSilentAddonIsLeftAloneInDiscover() {
        answer = { MockResponse().setResponseCode(502) }
        runBlocking { DiscoverViewModel(storage, session).sortOut((1..60).map { title(".", "t$it") }) }
        assertTrue("asked ${asked.get()} times", asked.get() in 5..6)
    }
}
