package com.pova.ui.data

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.pova.ui.data.db.PovaDatabase
import com.pova.ui.model.AppSession
import com.pova.ui.model.DetailsViewModel
import com.pova.ui.model.SettingsViewModel
import com.pova.ui.screens.pageLogos
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.withPermit
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Seen on a phone: "Criminal Justice" without year, rating and logo, and "Good Wife" without its logo, with TMDB on. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SameNameTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val server = MockWebServer()
    private val answers = java.util.concurrent.ConcurrentHashMap<String, String>()
    private lateinit var url: String
    private lateinit var storage: PovaStorage
    private lateinit var model: DetailsViewModel
    private val before = CinemetaEnricher.base to CinemetaEnricher.tmdbBase

    @Before fun start() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                answers.entries.filter { request.path!!.startsWith("/" + it.key) }.maxByOrNull { it.key.length }?.let { MockResponse().setBody(it.value) } ?: MockResponse().setResponseCode(404)
        }
        server.start()
        url = server.url("/").toString().removeSuffix("/")
        CinemetaEnricher.base = "$url/open"; CinemetaEnricher.tmdbBase = "$url/tmdb"
        CinemetaEnricher.clear(context)
        storage = PovaStorage(context, Room.inMemoryDatabaseBuilder(context, PovaDatabase::class.java).allowMainThreadQueries().build(), CoroutineScope(Dispatchers.IO)).also { runBlocking { it.hydrate() } }
        val session = AppSession(storage)
        session.installedAddons.clear()
        session.installedAddons.add(InstalledAddon(id = "a", name = "A", description = "", manifestUrl = "$url/manifest.json", baseUrl = url, version = "1", types = listOf("other"), resources = listOf("meta"), catalogs = emptyList()))
        model = DetailsViewModel(storage, SettingsViewModel(storage, session), session)
        model.forgetPages()
    }
    @After fun stop() { CinemetaEnricher.base = before.first; CinemetaEnricher.tmdbBase = before.second; server.shutdown() }

    private fun title(name: String, type: String = "other") = CatalogItem("a", type, name, "https://p.test/a.jpg", null, description = "", year = "", rating = "", genres = emptyList(), addonName = "A", addonBaseUrl = url)
    private fun videos(vararg names: String) = names.withIndex().joinToString(",", "[", "]") { (i, name) -> """{"id":"v${name.hashCode()}$i","season":1,"episode":${i + 1},"name":"$name","title":"$name"}""" }
    private fun open(item: CatalogItem): CatalogItem { model.openDetails(item); runBlocking { model.loadDetails(item, context) }; return model.detailsMeta!!.item }
    private fun page(more: String, name: String = "Criminal Justice") { answers["meta/other/a.json"] = """{"meta":{"id":"a","type":"other","name":"$name","description":"The story.","genres":["Crime"]$more}}""" }

    /** The two shows as the open catalog has them. */
    private fun twoShows() {
        answers["open/catalog/series/top/search=Criminal%20Justice"] = """{"metas":[{"id":"tt9095260","name":"Criminal Justice","releaseInfo":"2019-"},{"id":"tt1188927","name":"Criminal Justice","releaseInfo":"2008-2009"}]}"""
        answers["open/catalog/movie/top/search=Criminal%20Justice"] = """{"metas":[{"id":"tt0099321","name":"Criminal Justice","releaseInfo":"1990"}]}"""
        answers["open/meta/series/tt9095260"] = """{"meta":{"id":"tt9095260","type":"series","name":"Criminal Justice","releaseInfo":"2019-","imdbRating":"7.8","cast":["Pankaj Tripathi","Kalyanee Mulay"],"videos":${videos("Once Upon a Night", "Under Arrest", "The Price of Life")}}}"""
        answers["open/meta/series/tt1188927"] = """{"meta":{"id":"tt1188927","type":"series","name":"Criminal Justice","releaseInfo":"2008-2009","imdbRating":"7.6","cast":["Ben Whishaw","Maxine Peake"],"videos":${videos("Episode 1", "Episode 2", "Episode 3")}}}"""
        answers["open/meta/movie/tt0099321"] = """{"meta":{"id":"tt0099321","type":"movie","name":"Criminal Justice","releaseInfo":"1990","cast":["Forest Whitaker"]}}"""
    }

    @Test fun theEpisodesTellWhichShowItIs() {
        twoShows()
        page(""","videos":${videos("1. Once Upon a Night", "2. Under Arrest", "3. The Price of Life")}""")
        val shown = open(title("Criminal Justice"))
        assertEquals("7.8", shown.rating)
        assertEquals("2019", shown.year.take(4))
        assertEquals("tt9095260", shown.imdbKey)
        assertTrue(shown.logoUrl.orEmpty(), "tt9095260" in shown.logoUrl.orEmpty())
        assertEquals("the title still belongs to its add-on", "a" to "other", shown.id to shown.type)
        assertEquals("the add-on's own episodes stay", 3, model.detailsMeta!!.episodes.size)
    }

    @Test fun theCastTellsWhichShowItIs() {
        twoShows()
        page(""","cast":["Ben Whishaw","Maxine Peake"],"videos":${videos("Episode 1", "Episode 2", "Episode 3")}""")
        assertEquals("7.6" to "2008", open(title("Criminal Justice")).let { it.rating to it.year.take(4) })
    }

    /** No picture or rating is better than that of another title. */
    @Test fun withoutAClueNothingIsGuessed() {
        twoShows()
        for (more in listOf("", ""","videos":${videos("Episode 1", "Episode 2", "Episode 3")}""", ""","videos":${videos("Pilot", "The Trial", "The End")}""", ""","cast":["Ben Whishaw","Pankaj Tripathi"]""")) {
            page(more)
            model.forgetPages()
            val shown = open(title("Criminal Justice"))
            assertEquals(more, "" to "", shown.rating to shown.year)
            assertNull(more, shown.imdbKey)
        }
    }

    /** The open catalog does not have it, TMDB does. */
    @Test fun tmdbTellsThemApartToo() {
        storage.saveString("daily_token", "secret")
        answers["open/catalog/"] = """{"metas":[]}"""
        fun row(id: Int, date: String, vote: Double) = """{"id":$id,"media_type":"tv","name":"Criminal Justice","first_air_date":"$date","vote_average":$vote}"""
        val all = """{"results":[${row(1, "2008-06-30", 7.1)},${row(2, "2019-04-05", 7.5)}]}"""
        answers["tmdb/search/multi"] = all
        fun episodes(vararg names: String) = names.withIndex().joinToString(",") { (i, name) -> """{"episode_number":${i + 1},"name":"$name"}""" }
        answers["tmdb/tv/1?"] = """{"id":1,"season/1":{"episodes":[${episodes("Episode 1", "Episode 2")}]},"credits":{"cast":[{"name":"Ben Whishaw"}]},"external_ids":{}}"""
        answers["tmdb/tv/2?"] = """{"id":2,"original_language":"hi","season/1":{"episodes":[${episodes("Once Upon a Night", "Under Arrest")}]},"external_ids":{},"images":{"logos":[{"file_path":"/right.png","iso_639_1":"en"}]}}"""
        page(""","videos":${videos("Once Upon a Night", "Under Arrest")}""")
        val shown = open(title("Criminal Justice"))
        assertEquals("7.5" to "2019", shown.rating to shown.year.take(4))
        assertEquals(listOf("https://image.tmdb.org/t/p/w500/right.png"), model.art?.logos)
        // And without the token nothing of it is asked.
        storage.saveString("daily_token", "")
        model.forgetPages(); CinemetaEnricher.clear(context)
        assertEquals("" to "", open(title("Criminal Justice")).let { it.rating to it.year })
    }

    /** By name a background was found, and the logo is there only for the title with the right year. */
    @Test fun theLogoIsLookedForAgain() {
        storage.saveString("daily_token", "secret")
        answers["open/catalog/"] = """{"metas":[]}"""
        answers["tmdb/search/multi"] = """{"results":[{"id":5,"media_type":"tv","name":"Good Wife","first_air_date":"2025-07-04","vote_average":5.0}]}"""
        answers["tmdb/tv/5?"] = """{"id":5,"original_language":"ta","images":{"backdrops":[{"file_path":"/wide.jpg","iso_639_1":null}],"logos":[]}}"""
        answers["open/catalog/series/top/search=Good%20Wife"] = """{"metas":[{"id":"tt33702419","name":"Good Wife","releaseInfo":"2025"}]}"""
        answers["open/meta/series/tt33702419"] = """{"meta":{"id":"tt33702419","type":"series","name":"Good Wife","releaseInfo":"2025"}}"""
        answers["tmdb/find/tt33702419"] = """{"tv_results":[{"id":6}],"movie_results":[]}"""
        answers["tmdb/tv/6?"] = """{"id":6,"original_language":"ta","images":{"backdrops":[],"logos":[{"file_path":"/wife.png","iso_639_1":"ta"}]}}"""
        page(""","releaseInfo":"2025","videos":${videos("The Betrayal", "The Return")}""", "Good Wife")
        val shown = open(title("Good Wife"))
        assertEquals("2025", shown.year.take(4))
        assertEquals("https://image.tmdb.org/t/p/w500/wife.png", shown.pageLogos(model.art).first { "metahub" !in it })
        assertEquals("the picture that was there stays", "https://image.tmdb.org/t/p/w1280/wide.jpg", model.art?.wide)
    }

    /** Whatever the add-on leaves out, the page has a name, story, year, genres, rating and logo when they can be known. */
    @Test fun thePageIsWholeWhateverTheAddonLeavesOut() {
        answers["open/catalog/movie/top/search=Quiet%20Harbour"] = """{"metas":[{"id":"tt77","name":"Quiet Harbour","releaseInfo":"2024"}]}"""
        answers["open/catalog/series/top/search=Quiet%20Harbour"] = """{"metas":[]}"""
        answers["open/meta/movie/tt77"] = """{"meta":{"id":"tt77","type":"movie","name":"Quiet Harbour","releaseInfo":"2024","imdbRating":"7.1","genres":["Drama"],"description":"From the catalog.","cast":["Ada Reed"],"logo":"https://p.test/logo.png"}}"""
        val parts = listOf(""""name":"Quiet Harbour"""", """"description":"From the add-on."""", """"releaseInfo":"2024"""", """"genres":["Drama"]""", """"imdbRating":"6.9"""", """"cast":["Ada Reed"]""")
        for (left in listOf(-1) + parts.indices) for (type in listOf("other", "movie")) {
            answers["meta/$type/a.json"] = """{"meta":{"id":"a","type":"$type",${parts.filterIndexed { i, _ -> i != left }.joinToString(",")}}}"""
            model.forgetPages()
            val shown = open(title("Quiet Harbour", type))
            val case = "$type without ${parts.getOrNull(left)}"
            assertEquals(case, listOf("Quiet Harbour", "2024", listOf("Drama"), if (left == 4) "7.1" else "6.9"), listOf(shown.title, shown.year.take(4), shown.genres, shown.rating))
            assertEquals(case, if (left == 1) "From the catalog." else "From the add-on.", shown.description)
            assertTrue(case, shown.logoUrl != null && model.detailsMeta!!.castMembers.isNotEmpty())
            assertTrue(case, !model.isLoadingDetails && !model.isAskingAgain && !model.isLookingForArt)
        }
    }

    /**
     * Only with POVA_LIVE=1: the real catalog. Real titles that share their name are opened as an add-on would give them, without a
     * year. Each must get its own number or none, and never that of another.
     */
    @Test fun realTitlesOfOneNameStayApart() {
        org.junit.Assume.assumeTrue(System.getenv("POVA_LIVE") == "1")
        CinemetaEnricher.base = before.first
        val names = listOf("Criminal Justice", "The Office", "Shameless", "House of Cards", "Ghosts", "Skins", "Being Human", "Battlestar Galactica", "Charmed", "Dynasty", "MacGyver", "Queer as Folk", "The Bridge",
            "The Killing", "Utopia", "Life on Mars", "Shogun", "The Tomorrow People", "Hawaii Five-0", "Dark Shadows", "Drishyam", "Don", "King", "Vikram", "Devdas", "Agneepath", "Oldboy", "Carrie", "Psycho", "Dune")
        val lines = java.util.Collections.synchronizedList(mutableListOf<String>())
        runBlocking {
            val turns = kotlinx.coroutines.sync.Semaphore(6)
            names.forEach { name -> launch(Dispatchers.IO) { turns.withPermit {
                val encoded = java.net.URLEncoder.encode(name, "UTF-8").replace("+", "%20")
                val same = listOf("series", "movie").flatMap { type ->
                    Online.json("${CinemetaEnricher.base}/catalog/$type/top/search=$encoded.json")?.optJSONArray("metas").objects().filter { it.optString("name").equals(name, true) }.map { type to it.getString("id") }
                }
                if (same.size >= 2) for ((type, id) in same.take(4)) {
                    val meta = Online.json("${CinemetaEnricher.base}/meta/$type/$id.json")?.optJSONObject("meta") ?: continue
                    val episodes = meta.optJSONArray("videos").objects().filter { it.optInt("season") > 0 }.take(60)
                        .map { EpisodeItem(it.optString("id"), it.optString("name", it.optString("title")), it.optInt("season"), it.optInt("episode", it.optInt("number")), thumbnail = null, overview = "", released = "") }
                    val cast = meta.optJSONArray("cast").let { all -> List(all?.length() ?: 0) { all!!.getString(it) } }
                    val opened = FullMeta(title(name), cast, episodes)
                    val got = CinemetaEnricher.identified(opened, "").item.imdbKey
                    lines += "${if (got == id) "right" else if (got == null) "unsure" else "WRONG"} $name $type $id got=$got same=${same.size}"
                }
            } } }
        }
        java.io.File(System.getProperty("java.io.tmpdir"), "pova_live.txt").writeText(lines.sorted().joinToString("\n"))
        assertTrue(lines.filter { it.startsWith("WRONG") }.toString(), lines.none { it.startsWith("WRONG") })
        assertTrue("the catalog did not answer", lines.count { it.startsWith("right") } >= 10)
    }
}
