package com.pova.ui.data

import kotlinx.coroutines.runBlocking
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
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** TMDB and MDBList, with answers shaped like the real ones. */
@RunWith(org.robolectric.RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class OnlineRowsTest {
    private val server = MockWebServer()
    private val answers = mutableMapOf<String, String>()
    private val asked = java.util.Collections.synchronizedList(mutableListOf<String>())
    private val base get() = server.url("/").toString().removeSuffix("/")
    private val tmdb get() = Tmdb("token", base)
    private val film = CatalogItem("tt1", "movie", "Second Harbour", null, null, description = "", year = "2021", rating = "", genres = emptyList(), addonName = "A", addonBaseUrl = "")

    @Before fun start() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path!!.removePrefix("/")
                asked += path
                val body = answers.entries.firstOrNull { path.startsWith(it.key) }?.value ?: return MockResponse().setResponseCode(404)
                return MockResponse().setBody(body)
            }
        }
        server.start()
    }
    @After fun stop() = server.shutdown()

    private fun movie(id: Int, title: String, date: String = "2020-01-01", popularity: Double = 1.0) =
        """{"id":$id,"title":"$title","poster_path":"/p$id.jpg","backdrop_path":"/b$id.jpg","release_date":"$date","overview":"Story","vote_average":7.5,"genre_ids":[18],"popularity":$popularity}"""
    private fun show(id: Int, name: String, popularity: Double) =
        """{"id":$id,"name":"$name","poster_path":"/p$id.jpg","first_air_date":"2022-02-02","genre_ids":[80],"popularity":$popularity}"""

    @Test fun artHasNoLettersAndLogosComeInOrder() = runBlocking {
        answers["find/tt1"] = """{"movie_results":[{"id":20}],"tv_results":[]}"""
        answers["movie/20?"] = """{"id":20,"original_language":"te","images":{
            "backdrops":[{"file_path":"/named.jpg","iso_639_1":"en","vote_average":9.0},{"file_path":"/plain.jpg","iso_639_1":null,"vote_average":5.0}],
            "logos":[{"file_path":"/fr.png","iso_639_1":"fr","vote_average":9.0},{"file_path":"/te.png","iso_639_1":"te","vote_average":2.0},{"file_path":"/en.svg","iso_639_1":"en","vote_average":9.0},{"file_path":"/en.png","iso_639_1":"en","vote_average":1.0}]}}"""
        val art = tmdb.art(film)
        assertTrue(art.wide!!.endsWith("/plain.jpg"))
        assertEquals(listOf("en.png", "te.png"), art.logos.map { it.substringAfterLast('/') })
        assertEquals("Without a key nothing is asked", TitleArt(), Tmdb("", base).art(film))
        // A new title often has only a drawn logo, and a clean poster but no clean wide picture.
        answers["movie/20?"] = """{"id":20,"original_language":"hi","images":{"backdrops":[{"file_path":"/named.jpg","iso_639_1":"hi"}],
            "posters":[{"file_path":"/printed.jpg","iso_639_1":"hi","vote_average":9.0},{"file_path":"/tall.jpg","iso_639_1":null}],"logos":[{"file_path":"/hi.svg","iso_639_1":"hi"}]}}"""
        val fresh = Tmdb("other", base).art(film)
        assertEquals(TitleArt(null, listOf("https://image.tmdb.org/t/p/w500/hi.png"), "https://image.tmdb.org/t/p/w780/tall.jpg"), fresh)
        assertTrue(fresh.isClean("https://image.tmdb.org/t/p/original/tall.jpg") && !fresh.isClean("https://image.tmdb.org/t/p/w1280/named.jpg"))
        assertEquals("A channel is no film", TitleArt(), tmdb.art(film.copy(type = "tv")))
    }

    @Test fun onePageGivesSimilarTitlesTheSeriesAndWhereToWatch() = runBlocking {
        answers["find/tt1"] = """{"movie_results":[{"id":20}],"tv_results":[]}"""
        answers["movie/20?"] = """{"id":20,"status":"Released","release_date":"2021-05-01","original_language":"de","budget":5000000,"production_companies":[{"name":"Lantern"}],
            "credits":{"cast":[{"name":"Leela","character":"Ada","profile_path":"/l.jpg"}],"crew":[{"name":"Mara Lind","job":"Director"},{"name":"Noor Amin","job":"Writer"},{"name":"Noor Amin","job":"Story"}]},"belongs_to_collection":{"id":7,"name":"Harbour Collection"},"recommendations":{"results":[${movie(31, "Alike")}]},"similar":{"results":[]},
            "watch/providers":{"results":{"IN":{"link":"x","flatrate":[{"provider_name":"Netflix Standard with Ads","display_priority":9},{"provider_name":"Amazon Prime Video","display_priority":1},{"provider_name":"Netflix","display_priority":2}],"buy":[{"provider_name":"Shop","display_priority":3}]}}},
            "release_dates":{"results":[{"iso_3166_1":"US","release_dates":[{"certification":""},{"certification":"PG-13"}]},{"iso_3166_1":"IN","release_dates":[{"certification":"UA 13+"}]}]}}"""
        answers["collection/7"] = """{"name":"Harbour Collection","parts":[${movie(20, "Second Harbour", "2021-05-01")},${movie(19, "First Harbour", "2018-05-01")},${movie(21, "Third Harbour", "")}]}"""
        val found = tmdb.extras(film, similar = true, series = true, country = "IN")
        assertEquals(listOf("Alike"), found.similar.map { it.title })
        assertEquals(listOf("First Harbour", "Second Harbour", "Third Harbour"), found.series!!.films.map { it.title })
        assertEquals("The film whose page is open keeps its own id", "tt1", found.series!!.films[1].id)
        assertEquals(listOf("Prime Video", "Netflix"), found.offers!!.stream)
        assertEquals(listOf("Shop"), found.offers!!.buy)
        assertEquals(
            TitleFacts(
                status = "Released", released = "2021-05-01", language = "German", directors = listOf("Mara Lind"), writers = listOf("Noor Amin"), studios = listOf("Lantern"),
                budget = 5_000_000L, cast = listOf(CastMember("Leela", "Ada", "https://image.tmdb.org/t/p/w185/l.jpg")), age = "UA 13+",
            ),
            found.facts,
        )
        assertNull("Nothing for another country", tmdb.extras(film, true, true, "FR").offers)
        assertEquals("Where a country has no rating, the American one", "PG-13", tmdb.extras(film, true, true, "FR").facts.age)
        assertEquals("Switched off means not asked", 0, asked.size.let { before -> tmdb.extras(film, false, false, null); asked.size - before })
    }

    /** Add-ons call shows many things. TMDB was asked about a film with the number of the show, which is another title or none. */
    @Test fun whereToWatchFindsShowsUnderEveryName() = runBlocking {
        answers["find/tt1"] = """{"movie_results":[],"tv_results":[{"id":60}]}"""
        answers["movie/60?"] = """{"watch/providers":{"results":{"IN":{"flatrate":[{"provider_name":"Wrong"}]}}}}"""
        answers["tv/60?"] = """{"recommendations":{"results":[${show(61, "Alike", 1.0)}]},"watch/providers":{"results":{"IN":{"flatrate":[{"provider_name":"Crunchyroll"}]}}}}"""
        for (type in listOf("series", "anime", "show", "other", "movie")) {
            val found = tmdb.extras(film.copy(type = type), true, true, "IN")
            assertEquals(type, listOf("Crunchyroll"), found.offers?.stream)
            assertEquals(type, listOf("Alike" to "series"), found.similar.map { it.title to it.type })
        }
        val abroad = tmdb.extras(film.copy(type = "anime"), true, true, "FR")
        assertTrue("known, but not there", abroad.isKnown && abroad.isNowhere)
        assertFalse("not found is something else", tmdb.extras(film.copy(id = "x", year = ""), true, true, "IN").run { isKnown || isNowhere })
    }

    @Test fun oneFilmWithoutAnImdbNumberDoesNotEmptyTheDailyChart() = runBlocking {
        answers["trending/movie/day"] = """{"results":[${(1..14).joinToString(",") { movie(it, "Film $it") }}]}"""
        for (i in 1..14) answers["movie/$i/external_ids"] = if (i == 3) """{"imdb_id":null}""" else """{"imdb_id":"tt${100 + i}"}"""
        val top = tmdb.daily()
        assertEquals(10, top.size)
        assertEquals(listOf("Film 1", "Film 2", "Film 4"), top.take(3).map { it.title })
        assertTrue(top.all { it.id.startsWith("tt") })
    }

    @Test fun heroFiltersBeforeExternalIdRequestsAndHidesKnownWatchedTitles() = runBlocking {
        val films = (1..4).joinToString(",") { movie(it, "Film $it", if (it == 1) "2004-06-01" else "2020-06-01") }
        answers["discover/movie"] = """{"results":[$films]}"""
        answers["movie/3/external_ids"] = """{"imdb_id":"tt3"}"""
        answers["movie/4/external_ids"] = """{"imdb_id":"tt4"}"""
        val rules = TmdbFilters(from = 2010, hideWatched = true)
        val result = com.pova.ui.screens.fetchTmdbHeroFeed("token", listOf("popular"),
            selection = TmdbSelection(rules, listOf("movie:tmdb:2", "movie:tt3")), base = base)
        assertEquals(listOf("Film 4"), result.map { it.title })
        assertEquals(3, asked.size)
        assertTrue(asked.first().contains("primary_release_date.gte=2010-01-01"))
        assertEquals(setOf("movie/3/external_ids", "movie/4/external_ids"), asked.drop(1).toSet())
    }

    @Test fun unfilteredHeroUsesOriginalPopularFeed() = runBlocking {
        answers["movie/popular"] = """{"results":[]}"""
        com.pova.ui.screens.fetchTmdbHeroFeed("token", listOf("popular"), base = base)
        assertEquals(listOf("movie/popular?page=1"), asked.toList())
    }

    @Test fun streamingFiltersBeforeRankingWithoutExtraRequests() = runBlocking {
        val films = (1..6).joinToString(",") { movie(it, "Film $it", if (it == 1) "1999-06-01" else "2020-06-01") }
        answers["discover/movie"] = """{"results":[$films]}"""
        answers["discover/tv"] = """{"results":[]}"""
        val filters = TmdbFilters(from = 2010, hideWatched = true)
        val charts = tmdb.streaming(listOf(StreamingService(8, "Netflix", "IN")), TmdbSelection(filters, listOf("movie:tmdb:2")))
        assertEquals(listOf("Film 3", "Film 4", "Film 5", "Film 6"), charts.single().titles.map { it.title })
        assertEquals(2, asked.size)
        assertTrue(asked.all { it.contains("with_watch_providers=8") && it.contains("2010-01-01") })
    }

    @Test fun servicesShowFilmsAndSeriesByHowPopularTheyAre() = runBlocking {
        answers["watch/providers/movie"] = """{"results":[{"provider_id":8,"provider_name":"Netflix","display_priorities":{"IN":4}},{"provider_id":119,"provider_name":"Amazon Prime Video","display_priorities":{"IN":1}},
            {"provider_id":2,"provider_name":"Apple TV Store","display_priorities":{"IN":0}},{"provider_id":77,"provider_name":"MUBI Amazon Channel","display_priorities":{"IN":2}}]}"""
        answers["discover/movie?with_watch_providers=8"] = """{"results":[${movie(1, "Calm", popularity = 5.0)},${movie(2, "Quiet", popularity = 1.0)}]}"""
        answers["discover/tv?with_watch_providers=8"] = """{"results":[${show(3, "Loud", 9.0)}]}"""
        answers["discover/movie?with_watch_providers=119"] = """{"results":[${movie(4, "Alone")}]}"""
        val charts = tmdb.streaming(tmdb.services("IN"))
        assertEquals("One with too few titles is left out", listOf("Netflix"), charts.map { it.name })
        assertEquals(listOf("Loud", "Calm", "Quiet"), charts[0].titles.map { it.title })
        assertEquals("series", charts[0].titles[0].type)
        assertTrue(asked.any { "watch_region=IN" in it && "discover" in it })
    }

    @Test fun servicesFromElsewhereCanBeChosenToo() = runBlocking {
        answers["watch/providers/movie?watch_region=IN"] = """{"results":[{"provider_id":8,"provider_name":"Netflix","display_priorities":{"IN":1}},{"provider_id":2,"provider_name":"Apple TV","display_priorities":{"IN":2}},
            {"provider_id":350,"provider_name":"Apple TV+","display_priorities":{"IN":3}},{"provider_id":232,"provider_name":"Zee5","display_priorities":{"IN":4}}]}"""
        answers["watch/providers/movie?watch_region=US"] = """{"results":[{"provider_id":8,"provider_name":"Netflix","display_priorities":{"US":1}},{"provider_id":15,"provider_name":"Hulu","display_priorities":{"US":2}},
            {"provider_id":1899,"provider_name":"HBO Max","display_priorities":{"US":3}},{"provider_id":1825,"provider_name":"HBO Max Amazon Channel","display_priorities":{"US":0}},{"provider_id":386,"provider_name":"Peacock Premium","display_priorities":{"US":5}}]}"""
        val all = tmdb.services("IN")
        assertEquals(listOf("Netflix" to "IN", "Apple TV" to "IN", "ZEE5" to "IN", "HBO Max" to "US", "Hulu" to "US", "Peacock" to "US"), all.map { it.name to it.country })
        assertEquals("the service, not the shop or a channel", listOf(350, 1899), all.filter { it.name == "Apple TV" || it.name == "HBO Max" }.map { it.id })
        assertEquals("only Peacock waits to be chosen", listOf("Peacock"), all.filterNot { it.isUsual }.map { it.name })
        assertTrue("nothing from elsewhere there", tmdb.services("US").all { it.country == "US" })
        answers["discover/movie?with_watch_providers=1899&watch_region=US"] = """{"results":[${movie(1, "One")},${movie(2, "Two")},${movie(3, "Three")}]}"""
        assertEquals(listOf("HBO Max" to "US"), tmdb.streaming(all.filter { it.name == "HBO Max" }).map { it.name to it.country })
    }

    @Test fun theTopTenShowsWhatWasChosen() = runBlocking {
        answers["trending/movie/day"] = """{"results":[${movie(1, "Film", popularity = 5.0)}]}"""
        answers["trending/tv/day"] = """{"results":[${show(2, "Show", 9.0)}]}"""
        answers["trending/tv/week"] = """{"results":[${show(3, "Weekly", 9.0)}]}"""
        answers["discover/movie?with_origin_country=IN"] = """{"results":[${movie(4, "Local")}]}"""
        for (i in listOf("movie/1", "tv/2", "tv/3", "movie/4")) answers["$i/external_ids"] = """{"imdb_id":"tt9${i.substringAfter('/')}"}"""
        assertEquals(listOf("Film"), tmdb.daily().map { it.title })
        assertEquals("the most popular first", listOf("Show" to "series", "Film" to "movie"), tmdb.daily(TopTen(TopTen.Kind.BOTH)).map { it.title to it.type })
        assertEquals(listOf("Weekly"), tmdb.daily(TopTen(TopTen.Kind.SERIES, week = true)).map { it.title })
        assertEquals(listOf("Local"), tmdb.daily(TopTen(country = "IN")).map { it.title })
    }

    @Test fun aTitleFromTmdbGetsTheNumberThatAddonsKnow() = runBlocking {
        answers["tv/55/external_ids"] = """{"imdb_id":"tt555"}"""
        val opened = tmdb.withImdb(film.copy(id = "tmdb:55", type = "series"))
        assertEquals("tt555", opened.id)
        assertEquals("tt1", tmdb.withImdb(film).id)
        assertEquals("Unknown stays as it is", "tmdb:9", tmdb.withImdb(film.copy(id = "tmdb:9")).id)
    }

    @Test fun episodesGetPicturesAndStories() = runBlocking {
        answers["find/tt1"] = """{"tv_results":[{"id":60}]}"""
        answers["tv/60/season/2"] = """{"episodes":[{"episode_number":1,"still_path":"/s1.jpg","overview":"It begins"},{"episode_number":2,"still_path":null,"overview":""}]}"""
        val season = tmdb.season(film.copy(type = "series"), 2)
        assertEquals("https://image.tmdb.org/t/p/w300/s1.jpg", season[1]!!.picture)
        assertEquals("It begins", season[1]!!.story)
        assertNull(season[2]!!.picture)
    }

    @Test fun episodesGetScoresOnlyFromVotes() = runBlocking {
        answers["find/tt1"] = """{"tv_results":[{"id":60}]}"""
        answers["tv/60/season/3"] = """{"episodes":[{"episode_number":1,"vote_average":8.64,"vote_count":120},{"episode_number":2,"vote_average":0.0,"vote_count":0},{"episode_number":3}]}"""
        assertEquals(mapOf(1 to 8.64, 2 to 0.0, 3 to 0.0), tmdb.season(film.copy(type = "series"), 3).mapValues { it.value.score })
    }

    @Test fun theOpenCatalogWritesScoresAsWords() {
        fun score(json: String) = org.json.JSONObject(json).episodeScore()
        assertEquals(listOf(7.7, 8.1, 0.0, 0.0, 0.0, 0.0), listOf("""{"rating":"7.7"}""", """{"rating":8.1}""", """{"rating":"0"}""", """{"rating":"N/A"}""", """{"rating":"77"}""", "{}").map(::score))
    }

    @Test fun mdbListListsByWordsAndByAddress() = runBlocking {
        val mdb = MdbList("key", base)
        answers["lists/search?query=sea"] = """[{"id":5,"name":"Sea films","user_name":"ann","items":40},{"id":6,"name":"Hidden","private":true}]"""
        answers["lists/ann/sea-films"] = """[{"id":5,"name":"Sea films","slug":"sea-films","items":40}]"""
        answers["lists/5/items"] = """{"movies":[{"id":1,"rank":2,"title":"Two","imdb_id":"tt2","mediatype":"movie","release_year":2001},{"id":9,"rank":3,"title":"No number"}],
            "shows":[{"id":3,"rank":1,"title":"One","imdb_id":"tt3","mediatype":"show","release_year":2010}]}"""
        assertEquals(listOf(ListRow(5, "Sea films", "ann", 40)), mdb.find("sea"))
        assertEquals("ann", mdb.find("https://mdblist.com/lists/ann/sea-films?x=1")!!.single().by)
        val titles = mdb.titles(ListRow(5, "Sea films", "ann"))!!
        assertEquals(listOf("One" to "series", "Two" to "movie"), titles.map { it.title to it.type })
        assertNull("No answer is not an empty list", mdb.titles(ListRow(99, "x", "y")))
        val rows = listOf(ListRow(5, "Sea films", "ann", 40))
        assertEquals(rows, MdbList.read(MdbList.write(rows)))
    }

    @Test fun scoresFromMdbList() = runBlocking {
        answers["imdb/movie/tt1"] = """{"score_average":71,"released_digital":"2024-03-05","ratings":[{"source":"imdb","value":7.4},{"source":"tomatoes","value":88},{"source":"popcorn","value":null}]}"""
        val scores = MdbList("key", base).ratings("tt1", false)!!
        assertEquals(listOf("7.4", "88%", null, "71", "2024-03"), listOf(scores.imdb, scores.tomatoes, scores.popcorn, scores.avgScore, scores.releasedDigital))
    }
}
