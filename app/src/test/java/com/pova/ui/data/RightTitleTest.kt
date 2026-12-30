package com.pova.ui.data

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Films and shows with one name must never get each other's picture or facts. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class RightTitleTest {
    private val server = MockWebServer()
    private val answers = mutableMapOf<String, String>()
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val before = CinemetaEnricher.base to CinemetaEnricher.tmdbBase

    @Before fun start() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                answers.entries.firstOrNull { request.path!!.startsWith("/" + it.key) }?.let { MockResponse().setBody(it.value) } ?: MockResponse().setResponseCode(404)
        }
        server.start()
        server.url("/").toString().removeSuffix("/").let { CinemetaEnricher.base = it; CinemetaEnricher.tmdbBase = it }
    }
    @After fun stop() { CinemetaEnricher.base = before.first; CinemetaEnricher.tmdbBase = before.second; server.shutdown() }

    private fun title(id: String, type: String, name: String, year: String) =
        CatalogItem(id, type, name, null, null, description = "", year = year, rating = "", genres = emptyList(), addonName = "A", addonBaseUrl = "")
    private fun found(id: String, name: String, year: String) = """{"id":"$id","name":"$name","releaseInfo":"$year","background":"https://p.test/$id.jpg","logo":"https://p.test/$id.png"}"""
    private fun picture(item: CatalogItem, token: String = "") = runBlocking { CinemetaEnricher.enrichHero(context, item, token) }.backgroundUrl

    @Test fun yearAndTypeDecide() {
        answers["catalog/movie/top/search=Shogun"] = """{"metas":[${found("tt100", "Shogun", "1980")},${found("tt101", "Shogun", "2015")}]}"""
        answers["catalog/series/top/search=Shogun"] = """{"metas":[${found("tt102", "Shogun", "2024-")}]}"""
        assertEquals("https://p.test/tt100.jpg", picture(title("a", "movie", "Shogun", "1980")))
        assertEquals("https://p.test/tt101.jpg", picture(title("b", "movie", "Shogun", "2015")))
        assertEquals("https://p.test/tt102.jpg", picture(title("c", "series", "Shogun", "2024")))
        assertNull("nobody knows which", picture(title("d", "movie", "Shogun", "")))
        assertNull("another film", picture(title("e", "movie", "Shogun", "1999")))
        assertNull("a channel is no film", picture(title("f", "tv", "Shogun", "1980")))
    }

    /** Prizes are only in Cinemeta. A page from another add-on gets them from there, and keeps its own. */
    @Test fun prizesReachAPageThatHasNone() {
        answers["meta/movie/tt900"] = """{"meta":{"id":"tt900","name":"Rain","releaseInfo":"2024","awards":"4 wins & 9 nominations"}}"""
        val page = title("tt900", "movie", "Rain", "2024")
        val quick = runBlocking { CinemetaEnricher.enrichHero(context, page, "") }
        assertEquals("4 wins & 9 nominations", quick.awards)
        assertEquals("4 wins & 9 nominations", page.filledFrom(quick).awards)
        assertEquals("1 win", page.copy(awards = "1 win").filledFrom(quick).awards)
    }

    /** Add-ons that call everything "other" and give no year. */
    @Test fun anUnclearTitleIsNotGuessed() {
        answers["catalog/movie/top/search=King"] = """{"metas":[${found("tt500", "King", "2005")},${found("tt501", "King", "2026")}]}"""
        answers["catalog/series/top/search=King"] = """{"metas":[${found("tt502", "King", "2011-")}]}"""
        assertNull("several films, so not the one series", picture(title("k", "other", "King", "")))
        assertEquals("https://p.test/tt501.jpg", picture(title("k", "other", "King", "2026")))
        answers["catalog/movie/top/search=Solo"] = """{"metas":[]}"""
        answers["catalog/series/top/search=Solo"] = """{"metas":[${found("tt503", "Solo", "2011-")}]}"""
        assertNull("one word is too little to be sure", picture(title("s", "other", "Solo", "")))
        answers["catalog/movie/top/search=Ghost%20Soldier"] = """{"metas":[${found("tt504", "Ghost Soldier", "2026")}]}"""
        answers["catalog/series/top/search=Ghost%20Soldier"] = """{"metas":[]}"""
        assertEquals("https://p.test/tt504.jpg", picture(title("g", "other", "Ghost Soldier", "")))
        answers["catalog/series/top/search=Harry%20Potter"] = """{"metas":[${found("tt505", "Harry Potter", "2026-")}]}"""
        assertEquals("https://p.test/tt505.jpg", picture(title("h", "other", "Harry Potter • S1", "")))
    }

    /** The name of an add-on may be one that TMDB only lists as another name of the film. */
    @Test fun anotherNameOfTheFilmIsFound() {
        answers["search/multi"] = """{"results":[{"id":7,"media_type":"movie","title":"Epic: Part One","release_date":"2026-11-01","backdrop_path":"/epic.jpg"},
            {"id":8,"media_type":"movie","title":"Epic Songs","release_date":"2020-11-01","backdrop_path":"/songs.jpg"}]}"""
        answers["movie/7/alternative_titles"] = """{"titles":[{"title":"Epic: Rise of a Legend"}]}"""
        answers["movie/8/alternative_titles"] = """{"titles":[{"title":"Songs"}]}"""
        assertEquals("https://image.tmdb.org/t/p/w1280/epic.jpg", picture(title("e1", "other", "Epic: Rise of a Legend", ""), "token"))
        assertNull("not listed", picture(title("e2", "other", "Epic: Another Legend", ""), "token"))
    }

    @Test fun tmdbKnowsShortNames() {
        fun row(id: Int, name: String, year: Int) = """{"id":$id,"media_type":"movie","title":"$name","release_date":"$year-05-01","backdrop_path":"/$id.jpg","poster_path":"/poster$id.jpg"}"""
        answers["search/multi?query=Eetha"] = """{"results":[${row(21, "Eetha", 2026)}]}"""
        assertEquals("the only one", "movie" to 21L, runBlocking { CinemetaEnricher.atTmdb(title("n1", "other", "Eetha", ""), "token") })
        answers["search/multi?query=King"] = """{"results":[${row(22, "King", 2005)},${row(23, "King", 2026)}]}"""
        assertNull("several", runBlocking { CinemetaEnricher.atTmdb(title("n2", "other", "King", ""), "token") })
        assertEquals("the year decides", 23L, runBlocking { CinemetaEnricher.atTmdb(title("n2", "other", "King", "2026"), "token") }?.second)
        answers["search/multi?query=Battle"] = """{"results":[${row(24, "Battle", 1999)},${row(25, "Battle", 2026)}]}"""
        assertEquals("the poster decides", 25L, runBlocking { CinemetaEnricher.atTmdb(title("n3", "other", "Battle", "").copy(posterUrl = "https://image.tmdb.org/t/p/w500/poster25.jpg"), "token") }?.second)
        answers["search/multi?query=Mother"] = """{"results":[${row(26, "Mother: Rest in Peace", 2026)}]}"""
        assertEquals("the short form", 26L, runBlocking { CinemetaEnricher.atTmdb(title("n4", "other", "Mother", "2026"), "token") }?.second)
    }

    @Test fun aSlowAddonDoesNotHoldUpThePage() {
        val slow = MockWebServer().apply { dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = MockResponse().setBody("{}").setHeadersDelay(6, java.util.concurrent.TimeUnit.SECONDS)
        }; start() }
        answers["meta/other/k"] = """{"meta":{"id":"k","name":"King","description":"The right one"}}"""
        fun addon(name: String, url: String) = InstalledAddon(id = name, name = name, description = "", manifestUrl = "$url/manifest.json", baseUrl = url, version = "1", types = listOf("other"), resources = listOf("meta"), catalogs = emptyList(), enabled = true)
        val own = server.url("/").toString().removeSuffix("/")
        val start = System.nanoTime()
        val meta = runBlocking { AddonRepository.fetchMeta(listOf(addon("slow", slow.url("/").toString().removeSuffix("/")), addon("own", own)), title("k", "other", "King", "").copy(addonBaseUrl = own)) }
        val took = (System.nanoTime() - start) / 1_000_000
        assertEquals("The right one", meta.item.description)
        org.junit.Assert.assertTrue("took $took ms", took < 3_500)
        slow.shutdown()
    }

    @Test fun aNumberIsAlwaysRight() {
        answers["catalog/movie/top/search=Twins"] = """{"metas":[${found("tt200", "Twins", "2020")}]}"""
        answers["meta/movie/tt201"] = """{"meta":${found("tt201", "Twins", "2020")}}"""
        assertEquals("https://p.test/tt201.jpg", picture(title("tt201", "movie", "Twins", "2020")))
        assertEquals("https://p.test/tt200.jpg", picture(title("x", "movie", "Twins", "2020")))
    }

    @Test fun namesInOtherScriptsStayApart() {
        val pushpa = "పుష్ప 2"; val bahubali = "బాహుబలి 2"
        fun ask(name: String) = "catalog/movie/top/search=" + java.net.URLEncoder.encode(name, "UTF-8").replace("+", "%20")
        answers[ask(pushpa)] = """{"metas":[${found("tt300", pushpa, "2024")}]}"""
        answers[ask(bahubali)] = """{"metas":[${found("tt301", bahubali, "2024")}]}"""
        assertEquals("https://p.test/tt300.jpg", picture(title("p", "movie", pushpa, "2024")))
        assertEquals("https://p.test/tt301.jpg", picture(title("q", "movie", bahubali, "2024")))
    }

    @Test fun tmdbIsAskedForTheRightOneToo() {
        answers["search/multi"] = """{"results":[{"id":1,"media_type":"tv","name":"Fargo","first_air_date":"2014-04-15","backdrop_path":"/tv.jpg"},
            {"id":2,"media_type":"movie","title":"Fargo","release_date":"1996-03-08","backdrop_path":"/film.jpg"}]}"""
        assertEquals("https://image.tmdb.org/t/p/w1280/film.jpg", picture(title("f1", "movie", "Fargo", "1996"), "token"))
        assertEquals("https://image.tmdb.org/t/p/w1280/tv.jpg", picture(title("f2", "series", "Fargo", "2014"), "token"))
    }
}
