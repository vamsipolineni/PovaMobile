package com.pova.ui.data

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import coil3.asImage
import com.pova.ui.components.Connection
import com.pova.ui.components.PatientPictures
import com.pova.ui.components.RealPosterImage
import com.pova.ui.data.db.PovaDatabase
import com.pova.ui.model.AppSession
import com.pova.ui.model.SearchViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Posters, titles and facts when servers stumble, leave things out or have nothing. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class LoadingTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val server = MockWebServer()
    private val answers = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val asked = java.util.Collections.synchronizedList(mutableListOf<String>())
    @Volatile private var failures = 0
    private lateinit var url: String

    @Before fun start() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                asked.add(request.path!!)
                if (failures-- > 0) return MockResponse().setResponseCode(503)
                return answers.entries.firstOrNull { request.path!!.startsWith("/" + it.key) }?.let { MockResponse().setBody(it.value) } ?: MockResponse().setResponseCode(404)
            }
        }
        server.start()
        url = server.url("/").toString().removeSuffix("/")
    }
    @After fun stop() = server.shutdown()

    private fun addon(base: String = url) = InstalledAddon(
        "a", "A", "", "$base/manifest.json", base, "1", listOf("movie"), listOf("catalog", "meta"), listOf(AddonCatalog("movie", "top", "Top", supportsSearch = true)),
    )
    private fun row() = runBlocking { AddonRepository.fetchCatalog(addon(), AddonCatalog("movie", "top", "Top")) }

    @Test fun whatIsMissingIsNeverReadAsNull() {
        answers["catalog"] = """{"metas":[{"id":"x1","type":null,"name":null,"title":"Rain","poster":null,"description":null,"releaseInfo":"","year":2024,"runtime":null,
            "country":null,"genres":[null,"Drama",""],"imdbRating":null},{"id":"x2","name":"Sun","poster":"//p.test/sun.jpg","description":"undefined"}]}"""
        val (rain, sun) = row()
        assertEquals(listOf("movie", "Rain", "", "2024", "", "", ""), rain.run { listOf(type, title, description, year, runtime, country, rating) })
        assertEquals(listOf("Drama"), rain.genres)
        assertNull(rain.posterUrl)
        assertEquals("https://p.test/sun.jpg", sun.posterUrl)
        assertEquals("", sun.description)
    }

    @Test fun aNumberAlwaysHasAPoster() {
        answers["catalog"] = """{"metas":[{"id":"tt0903747","name":"Breaking Bad"}]}"""
        assertEquals("https://images.metahub.space/poster/medium/tt0903747/img", row().single().posterUrl)
    }

    @Test fun aPageThatLeavesThingsOutTakesNothingAway() {
        answers["catalog"] = """{"metas":[{"id":"x1","name":"Rain","poster":"https://p.test/rain.jpg","imdb_id":"tt42"}]}"""
        answers["meta"] = """{"meta":{"id":"x1","poster":null,"description":"It rains.","videos":[{"id":"v1","title":"","name":"First","season":1,"episode":1,"overview":null}]}}"""
        val page = runBlocking { AddonRepository.fetchMeta(listOf(addon()), row().single()) }
        assertEquals(listOf("Rain", "https://p.test/rain.jpg", "tt42", "It rains."), page.item.run { listOf(title, posterUrl, imdbKey, description) })
        assertEquals("First" to "", page.episodes.single().run { title to overview })
    }

    /** The open catalog has only films and series, but add-ons also say "anime" or "other". */
    @Test fun theOpenCatalogIsAskedForAKindItKnows() {
        answers["v3-cinemeta.strem.io/meta/series/tt42"] = """{"meta":{"id":"tt42","type":"series","name":"Rain","description":"It rains."}}"""
        answers["v3-cinemeta.strem.io/meta/movie/tt43"] = """{"meta":{"id":"tt43","type":"movie","name":"Sun","description":"It shines."}}"""
        val item = CatalogItem("tt42", "anime", "Rain", null, null, description = "", year = "", rating = "", genres = emptyList(), addonName = "B", addonBaseUrl = "https://b.test")
        assertEquals("It shines.", runBlocking { AddonRepository.fetchMeta(listOf(addon("$url/v3-cinemeta.strem.io")), item.copy(id = "tt43")) }.item.description)
        assertEquals("It rains.", runBlocking { AddonRepository.fetchMeta(listOf(addon("$url/v3-cinemeta.strem.io")), item) }.item.description)
    }

    @Test fun aBusyServerIsAskedOnceMore() {
        answers["facts"] = """{"name":"Rain"}"""
        failures = 1
        assertEquals("Rain", runBlocking { Online.json("$url/facts") }?.optString("name"))
        failures = 2
        val http = OkHttpClient.Builder().addInterceptor(PatientPictures(listOf(5L, 5L))).build()
        assertEquals(200, http.newCall(Request.Builder().url("$url/facts").build()).execute().use { it.code })
        asked.clear()
        assertEquals("what is not there is asked for once", 404, http.newCall(Request.Builder().url("$url/gone").build()).execute().use { it.code })
        assertEquals(1, asked.size)
    }

    @Test fun searchTellsNoAnswerFromNothingFound() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val storage = PovaStorage(context, Room.inMemoryDatabaseBuilder(context, PovaDatabase::class.java).allowMainThreadQueries().build(), CoroutineScope(Dispatchers.IO)).also { runBlocking { it.hydrate() } }
        val session = AppSession(storage).apply { installedAddons.clear(); installedAddons.add(addon()) }
        val search = SearchViewModel(session)
        failures = 100
        runBlocking { search.runSearch("rain") }
        assertTrue(search.noAnswer)
        failures = 0
        answers["catalog"] = """{"metas":[]}"""
        runBlocking { search.runSearch("rain") }
        assertFalse(search.noAnswer)
        answers["catalog"] = """{"metas":[{"id":"x1","name":"Rain"}]}"""
        failures = 1
        runBlocking { search.runSearch("rain") }
        assertEquals("a stumble is not seen", 1, search.searchResults.size)
    }

    private val wanted = java.util.Collections.synchronizedList(mutableListOf<String>())
    private fun pictures(answer: (String) -> Throwable?) = coil3.SingletonImageLoader.setUnsafe(
        coil3.ImageLoader.Builder(ApplicationProvider.getApplicationContext<Context>()).components {
            add(coil3.intercept.Interceptor { chain ->
                val url = chain.request.data.toString().also(wanted::add)
                answer(url)?.let { coil3.request.ErrorResult(null, chain.request, it) }
                    ?: coil3.request.SuccessResult(android.graphics.Bitmap.createBitmap(4, 4, android.graphics.Bitmap.Config.ARGB_8888).asImage(), chain.request, coil3.decode.DataSource.NETWORK)
            })
        }.build(),
    )
    private fun pass(ms: Long) = repeat((ms / 100).toInt()) { rule.mainClock.advanceTimeBy(100); shadowOf(Looper.getMainLooper()).idle(); if (it < 10) Thread.sleep(10) }
    private fun names() = rule.onAllNodesWithText("Rain").fetchSemanticsNodes().size
    private val missing get() = coil3.network.HttpException(coil3.network.NetworkResponse(code = 404))

    @Test fun aFailedPosterShowsItsNameAndComesBack() {
        var works = false
        pictures { if (works) null else java.io.IOException("no way through") }
        rule.mainClock.autoAdvance = false
        rule.setContent { RealPosterImage("https://p.test/rain.jpg", "Rain", nameMatters = true) }
        pass(1_000)
        assertEquals("the name instead of an empty box", 1, names())
        works = true
        pass(3_000)
        assertEquals("the picture by itself", 0, names())
    }

    @Test fun aPosterComesBackWithTheConnection() {
        var works = false
        pictures { if (works) null else java.io.IOException("offline") }
        rule.mainClock.autoAdvance = false
        rule.setContent { RealPosterImage("https://p.test/rain.jpg", "Rain", nameMatters = true) }
        pass(60_000)
        val before = wanted.size
        assertTrue("not asked for without end: $before", before in 2..5)
        pass(60_000)
        assertEquals(before, wanted.size)
        works = true
        rule.runOnUiThread { Connection.cameBack() }
        pass(1_000)
        assertEquals(0, names())
    }

    @Test fun aPosterThatIsGoneIsReplaced() {
        pictures { if ("p.test" in it) missing else null }
        rule.mainClock.autoAdvance = false
        rule.setContent { RealPosterImage("https://p.test/rain.jpg", "Rain", nameMatters = true, spareUrl = "https://spare.test/rain.jpg") }
        pass(2_000)
        assertEquals(0, names())
        assertEquals(listOf("https://p.test/rain.jpg", "https://spare.test/rain.jpg"), wanted.distinct())
        assertEquals("what is gone is not asked for again", 2, wanted.size)
    }
}
