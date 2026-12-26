package com.pova.ui.data

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.pova.ui.data.db.PovaDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.async
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Trakt and TMDB, against a local server that answers as their documentation says. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class OnlineAccountsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val server = MockWebServer()
    private val storage = PovaStorage(context, Room.inMemoryDatabaseBuilder(context, PovaDatabase::class.java).build(), CoroutineScope(Dispatchers.IO))
    private lateinit var trakt: TraktAccount

    @Before fun start() {
        runBlocking { storage.hydrate() }
        server.start()
        trakt = TraktAccount(storage, server.url("").toString().trimEnd('/')).apply { saveKey(" key ", "hidden") }
    }
    @After fun stop() = server.shutdown()

    private fun reply(code: Int, body: String = "{}") = server.enqueue(MockResponse().setResponseCode(code).setBody(body))
    private val tokens = """{"access_token":"A1","refresh_token":"R1","expires_in":604800}"""
    private suspend fun link() {
        reply(200, tokens)
        assertEquals(LinkAnswer.Linked, trakt.check(LinkCode("D", "U", "", 5_000, 600_000)))
        server.takeRequest()
    }
    private val film = title("tt1")

    @Test fun linksWithACodeAndKeepsSecretsOutOfBackups() = runBlocking {
        reply(200, """{"device_code":"D","user_code":"5055CC52","verification_url":"https://trakt.tv/activate","expires_in":600,"interval":5}""")
        val code = trakt.requestCode()
        assertEquals("5055CC52", code.userCode)
        server.takeRequest().let {
            assertEquals("/oauth/device/code", it.path)
            assertEquals("key" to "2", it.getHeader("trakt-api-key") to it.getHeader("trakt-api-version"))
        }
        reply(400); reply(429); reply(410); reply(200, tokens)
        assertEquals(LinkAnswer.Waiting, trakt.check(code))
        assertEquals(LinkAnswer.TooFast, trakt.check(code))
        assertTrue(trakt.check(code) is LinkAnswer.Refused)
        assertEquals(LinkAnswer.Linked, trakt.check(code))
        assertTrue(trakt.isLinked)
        val backup = storage.exportBackupJson()
        listOf("hidden", "A1", "R1").forEach { assertFalse(it, "\"$it\"" in backup) }
    }

    @Test fun renewsTheLoginWhenItIsRefused() = runBlocking {
        link()
        reply(401); reply(200, """{"access_token":"A2","refresh_token":"R2","expires_in":604800}"""); reply(200, "[]")
        assertEquals(emptyList<CatalogItem>(), trakt.watchlist())
        assertEquals("Bearer A1", server.takeRequest().getHeader("Authorization"))
        assertEquals("R1", JSONObject(server.takeRequest().body.readUtf8()).getString("refresh_token"))
        assertEquals("Bearer A2", server.takeRequest().getHeader("Authorization"))
    }

    @Test fun worksWithAnAppThatHasNoSecret() = runBlocking {
        trakt.saveKey(" new ", "")
        assertTrue(trakt.hasKey)
        reply(503); reply(200, tokens)
        val code = LinkCode("D", "U", "", 5_000, 600_000)
        assertEquals("busy for a moment", LinkAnswer.Waiting, trakt.check(code))
        assertEquals(LinkAnswer.Linked, trakt.check(code))
        server.takeRequest()
        assertEquals("""{"client_id":"new","code":"D"}""", JSONObject(server.takeRequest().body.readUtf8()).toString())
        // Their app has another redirect address than ours.
        reply(401); reply(400, """{"error":"invalid_request"}"""); reply(200, """{"access_token":"A2","refresh_token":"R2","expires_in":604800}"""); reply(200, "[]")
        assertEquals(emptyList<CatalogItem>(), trakt.watchlist())
        server.takeRequest()
        val (first, second) = List(2) { server.takeRequest().let { r -> r.path to JSONObject(r.body.readUtf8()) } }
        assertEquals("/oauth/token" to "/oauth/token", first.first to second.first)
        assertTrue(first.second.has("redirect_uri") && !second.second.has("redirect_uri"))
        assertFalse(first.second.has("client_secret") || second.second.has("client_secret"))
        assertEquals("Bearer A2", server.takeRequest().getHeader("Authorization"))
    }

    @Test fun keepsWhatWasNotSentWhenTheLoginEnds() = runBlocking {
        link()
        reply(401); reply(400, """{"error":"invalid_grant"}""")
        assertFalse(trakt.push("sync/history", listBody(listOf(film))!!))
        assertFalse(trakt.isLinked)
        repeat(2) { server.takeRequest() }
        link()
        reply(201)
        assertTrue(trakt.flush())
        assertEquals("/sync/history", server.takeRequest().path)
    }

    @Test fun oneRenewalIsEnoughForAll() = runBlocking {
        link()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = when {
                request.path == "/oauth/token" -> MockResponse().setBody("""{"access_token":"A2","refresh_token":"R2","expires_in":604800}""")
                request.getHeader("Authorization") == "Bearer A2" -> MockResponse().setBody("[]")
                else -> MockResponse().setResponseCode(401)
            }
        }
        val before = server.requestCount
        List(4) { async(Dispatchers.IO) { trakt.watchlist() } }.awaitAll()
        assertEquals("the renewing code works only once", 1, List(server.requestCount - before) { server.takeRequest().path }.count { it == "/oauth/token" })
    }

    @Test fun changesWaitUntilLinkAnswers() = runBlocking {
        link()
        reply(503)
        assertFalse(trakt.push("sync/watchlist", listBody(listOf(film))!!))
        reply(201); reply(201)
        assertTrue(trakt.push("sync/watchlist/remove", listBody(listOf(film))!!))
        assertEquals(listOf("/sync/watchlist", "/sync/watchlist", "/sync/watchlist/remove"), List(3) { server.takeRequest().path })
        reply(422)
        assertTrue("what is never accepted does not block the rest", trakt.push("sync/history", listBody(listOf(film))!!))
    }

    @Test fun saysWhatIsPlaying() = runBlocking {
        link()
        reply(201); reply(201)
        trakt.scrobble(title("tt7").copy(type = "series"), EpisodeSpot(1, 2), 12.34f, true)
        trakt.scrobble(film, null, 97f, false)
        trakt.scrobble(title("kitsu:1"), null, 97f, false)
        val start = server.takeRequest()
        val sent = JSONObject(start.body.readUtf8())
        assertEquals("/scrobble/start", start.path)
        assertEquals("tt7", sent.getJSONObject("show").getJSONObject("ids").getString("imdb"))
        assertEquals(2, sent.getJSONObject("episode").getInt("number"))
        assertEquals(12.3, sent.getDouble("progress"), 0.001)
        assertEquals("/scrobble/stop", server.takeRequest().path)
        assertEquals("a title without an IMDb number is not sent", 3, server.requestCount)
        assertEquals(EpisodeSpot(1, 2), episodeSpot("tt1:1:2"))
        assertNull(episodeSpot("kitsu:1:2"))
    }

    @Test fun readsTheWatchlist() {
        val item = traktItem(JSONObject("""{"type":"show","show":{"title":"S","year":2020,"ids":{"imdb":"tt9"},"genres":["science-fiction"],"rating":8.04}}"""))!!
        assertEquals(listOf("tt9", "series", "2020", "8.0"), listOf(item.id, item.type, item.year, item.rating))
        assertEquals(listOf("Science fiction"), item.genres)
        assertNull(traktItem(JSONObject("""{"type":"person","person":{}}""")))
    }

    @Test fun removingOnOneSideRemovesOnTheOther() {
        val (both, here, there, goneHere, goneThere) = (1..5).map { title("tt$it") }
        val merge = mergeLists(listOf(both, here, goneThere, title("other")), listOf(both, there, goneHere), setOf("tt1", "tt4", "tt5"))
        assertEquals(ListMerge(listOf(there), listOf(goneThere), listOf(here), listOf(goneHere)), merge)
        assertTrue("the first time nothing is removed", mergeLists(listOf(here), listOf(there), emptySet()).run { removeHere.isEmpty() && removeThere.isEmpty() })
    }

    @Test fun findsWhatElseAnActorIsIn() = runBlocking {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path!!
                return MockResponse().setBody(
                    when {
                        path.startsWith("/search/person") -> """{"results":[{"id":1,"name":"Someone Else"},{"id":2,"name":"Ada Reed"}]}"""
                        path.startsWith("/person/2") -> """{"name":"Ada Reed","biography":"Bio","profile_path":"/p.jpg","combined_credits":{"cast":[
                            {"id":10,"media_type":"movie","title":"One","poster_path":"/1.jpg","release_date":"2020-01-02","genre_ids":[18],"popularity":5,"vote_count":10,"vote_average":7.25},
                            {"id":11,"media_type":"tv","name":"Talk","poster_path":"/2.jpg","genre_ids":[10767],"popularity":99},
                            {"id":12,"media_type":"tv","name":"Two","poster_path":"/3.jpg","genre_ids":[],"popularity":9}]}}"""
                        path.startsWith("/movie/10/") -> """{"imdb_id":"tt10"}"""
                        path.startsWith("/tv/12/") -> """{"imdb_id":"tt12"}"""
                        else -> "{}"
                    },
                )
            }
        }
        val page = People("T", server.url("").toString().trimEnd('/')).find("Ada Reed")!!
        assertEquals("Bio", page.about)
        assertEquals(listOf("series:tt12", "movie:tt10"), page.titles.map { "${it.type}:${it.id}" })
        assertEquals("2020", page.titles.last().year)
        assertEquals("Bearer T", server.takeRequest().getHeader("Authorization"))
    }
}
