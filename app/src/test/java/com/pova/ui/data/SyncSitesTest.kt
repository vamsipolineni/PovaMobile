package com.pova.ui.data

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.pova.ui.data.db.PovaDatabase
import kotlinx.coroutines.CoroutineScope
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

/** SIMKL and AniList, against a local server that answers as theirs do. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class SyncSitesTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val storage = PovaStorage(context, Room.inMemoryDatabaseBuilder(context, PovaDatabase::class.java).build(), CoroutineScope(Dispatchers.IO))
    private val server = MockWebServer()
    private class Asked(val method: String, val path: String, val body: String, val login: String?, val key: String?)
    private val asked = java.util.Collections.synchronizedList(mutableListOf<Asked>())
    @Volatile private var answer: (String, String) -> MockResponse = { _, _ -> ok("{}") }
    private lateinit var simkl: SimklAccount
    private lateinit var aniList: AniListAccount

    @Before fun start() {
        runBlocking { storage.hydrate() }
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val body = request.body.readUtf8()
                asked += Asked(request.method!!, request.path!!, body, request.getHeader("Authorization"), request.getHeader("simkl-api-key"))
                return answer(request.path!!, body)
            }
        }
        server.start()
        val at = server.url("").toString().trimEnd('/')
        simkl = SimklAccount(storage, at, "p1").apply { saveKey(" key ", "") }
        aniList = AniListAccount(storage, "$at/graph", "p1", AnimeNumbers("$at/numbers")).apply { saveKey("12 345", "") }
    }
    @After fun stop() = server.shutdown()

    private fun ok(body: String) = MockResponse().setBody(body)
    private fun no(code: Int, body: String = "{}") = MockResponse().setResponseCode(code).setBody(body)
    private fun linkSimkl() = storage.saveString("simkl_access@p1", "S1")
    private fun linkAniList() = storage.saveString("anilist_access@p1", "L1")
    private val film = title("tt1")
    private val show = title("tt7").copy(type = "series")
    private val anime = title("tt5").copy(type = "series", genres = listOf("Animation"))
    private fun paths() = asked.map { it.path.substringBefore('?') }

    private val newCode = """{"device_code":"D1","user_code":"ABCD-EFGH","verification_uri":"https://simkl.com/pin","verification_uri_complete":"https://simkl.com/pin?user_code=ABCD-EFGH","expires_in":900,"interval":5}"""
    private fun logins() = listOf("simkl_access@p1", "simkl_refresh@p1").map { storage.getString(it, "") }
    private fun linkNewSimkl(lasts: Long = 604_800_000L) {
        storage.saveString("simkl_access@p1", "A1"); storage.saveString("simkl_refresh@p1", "R1")
        storage.saveString("simkl_until@p1", (System.currentTimeMillis() + lasts).toString())
    }

    @Test fun simklLinksTheNewWay() = runBlocking {
        answer = { _, _ -> ok(newCode) }
        val code = simkl.requestCode()
        assertEquals(LinkCode("D1", "ABCD-EFGH", "https://simkl.com/pin", 5_000, 900_000, "https://simkl.com/pin?user_code=ABCD-EFGH"), code)
        asked.single().let {
            assertTrue(it.path, it.method == "POST" && it.path.startsWith("/oauth2/device?client_id=key&app-name=pova&app-version="))
            assertEquals("client_id=key&scope=media%3Aread%20media%3Awrite", it.body)
        }
        fun says(status: Int, error: String) { answer = { _, _ -> no(status, """{"error":"$error"}""") } }
        says(400, "authorization_pending"); assertEquals(LinkAnswer.Waiting, simkl.check(code))
        says(400, "slow_down"); assertEquals(LinkAnswer.TooFast, simkl.check(code))
        for (end in listOf("expired_token", "access_denied", "invalid_client")) { says(400, end); assertTrue(end, simkl.check(code) is LinkAnswer.Refused) }
        assertFalse(simkl.isLinked)
        answer = { _, _ -> ok("""{"access_token":"A1","refresh_token":"R1","token_type":"Bearer","expires_in":604800,"scope":"media:read media:write"}""") }
        asked.clear()
        assertEquals(LinkAnswer.Linked, simkl.check(code))
        assertEquals("/oauth2/token" to "client_id=key&grant_type=urn%3Aietf%3Aparams%3Aoauth%3Agrant-type%3Adevice_code&device_code=D1", paths().single() to asked.single().body)
        assertEquals(listOf("A1", "R1"), logins())
        assertTrue(simkl.isLinked)
    }

    @Test fun simklRenewsALoginThatIsOver() = runBlocking {
        for (lasts in listOf(-1_000L, 604_800_000L)) {
            linkNewSimkl(lasts); asked.clear()
            answer = { path, body -> when {
                path.startsWith("/oauth2/token") -> if ("refresh_token=R1" in body) ok("""{"access_token":"A2","expires_in":604800}""") else no(400)
                asked.last().login == "Bearer A2" -> ok("{}")
                else -> no(401)
            } }
            simkl.onWatched(film, true)
            assertEquals(if (lasts < 0) listOf("/oauth2/token", "/sync/history") else listOf("/sync/history", "/oauth2/token", "/sync/history"), paths())
            assertEquals("the renewing one stays", listOf("A2", "R1"), logins())
            assertTrue(simkl.flush())
        }
    }

    @Test fun simklKeepsTheLoginWhenRenewingFailsForAMoment() = runBlocking {
        linkNewSimkl(-1_000L)
        answer = { _, _ -> no(503) }
        simkl.onWatched(film, true)
        assertEquals(listOf("A1", "R1"), logins())
        assertTrue(simkl.isLinked)
        answer = { _, _ -> no(400, """{"error":"invalid_grant"}""") }
        assertFalse(simkl.flush())
        assertFalse("now they said no", simkl.isLinked)
        // The film is still sent after the next login.
        linkNewSimkl(); asked.clear(); answer = { _, _ -> ok("{}") }
        assertTrue(simkl.flush())
        assertEquals(listOf("/sync/history"), paths())
    }

    @Test fun simklTakesNoAnswerForABadKeyAsOneForTheConnection() = runBlocking {
        answer = { path, _ -> if (path.startsWith("/oauth2")) no(401, """{"error":"invalid_client"}""") else no(412) }
        assertEquals(412, runCatching { simkl.requestCode() }.exceptionOrNull().let { (it as SiteError).code })
        asked.clear(); answer = { _, _ -> no(503) }
        assertEquals(503, runCatching { simkl.requestCode() }.exceptionOrNull().let { (it as SiteError).code })
        assertEquals("busy is no reason to try the old way", listOf("/oauth2/device"), paths())
    }

    @Test fun simklIsToldWhenSomebodyDisconnects() = runBlocking {
        linkNewSimkl()
        simkl.forget()
        assertEquals(listOf("", ""), logins())
        for (n in 1..100) if (asked.isEmpty()) kotlinx.coroutines.delay(20)
        assertEquals("/oauth2/revoke" to "client_id=key&token=R1", paths().single() to asked.single().body)
    }

    @Test fun simklStillLinksTheOldWay() = runBlocking {
        val old = """{"result":"OK","device_code":"DEVICE_CODE","user_code":"ABCDE","verification_uri":"https://simkl.com/pin","expires_in":900,"interval":5}"""
        answer = { path, _ -> if (path.startsWith("/oauth2")) no(401, """{"error":"invalid_client"}""") else ok(old) }
        val code = simkl.requestCode()
        assertEquals(LinkCode("", "ABCDE", "https://simkl.com/pin", 5_000, 900_000), code)
        assertTrue(asked.last().path, asked.last().path.startsWith("/oauth/pin?client_id=key&app-name=pova&app-version="))
        answer = { _, _ -> ok("""{"result":"KO","message":"Authorization pending"}""") }
        assertEquals(LinkAnswer.Waiting, simkl.check(code))
        answer = { _, _ -> no(429) }
        assertEquals(LinkAnswer.TooFast, simkl.check(code))
        answer = { _, _ -> no(412) }
        assertTrue(simkl.check(code) is LinkAnswer.Refused)
        assertFalse(simkl.isLinked)
        answer = { path, _ -> if (path.startsWith("/oauth/pin/ABCDE?")) ok("""{"result":"OK","access_token":"S1"}""") else no(404) }
        assertEquals(LinkAnswer.Linked, simkl.check(code))
        assertTrue(simkl.isLinked)
        assertFalse("another profile is not connected by it", SimklAccount(storage, "", "p2").isLinked)
    }

    @Test fun simklIsToldWhatPlays() = runBlocking {
        linkSimkl()
        simkl.onPlaying(show, "tt7:1:2", EpisodeSpot(1, 2), 12.34f, true)
        simkl.onPlaying(film, "tt1", null, 97f, false)
        simkl.onPlaying(title("kitsu:11").copy(type = "series"), "kitsu:11:4", null, 90f, false)
        simkl.onPlaying(title("other"), "other", null, 90f, false)
        assertEquals(listOf("/scrobble/start", "/scrobble/stop", "/scrobble/stop"), paths())
        assertEquals("Bearer S1" to "key", asked[0].login to asked[0].key)
        JSONObject(asked[0].body).let {
            assertEquals("tt7", it.getJSONObject("show").getJSONObject("ids").getString("imdb"))
            assertEquals("1 2", it.getJSONObject("episode").run { "${getInt("season")} ${getInt("number")}" })
            assertEquals(12.3, it.getDouble("progress"), 0.001)
        }
        assertEquals("""{"anime":{"ids":{"kitsu":"11"}},"episode":{"number":4},"progress":90}""", JSONObject(asked[2].body).toString())
    }

    @Test fun simklHearsLaterWhatWasFinishedOffline() = runBlocking {
        linkSimkl()
        answer = { _, _ -> no(503) }
        simkl.onPlaying(show, "tt7:1:2", EpisodeSpot(1, 2), 95f, false)
        simkl.onPlaying(show, "tt7:1:3", EpisodeSpot(1, 3), 40f, false)
        assertFalse(simkl.flush())
        asked.clear()
        answer = { _, _ -> ok("{}") }
        assertTrue(simkl.flush())
        assertEquals("only the finished one", listOf("/sync/history"), paths())
        assertTrue(asked.single().body, "\"episodes\":[{\"number\":2,\"watched_at\":\"20" in asked.single().body)
        asked.clear()
        answer = { _, _ -> no(409) }
        simkl.onPlaying(film, "tt1", null, 95f, false)
        assertEquals("it was already counted", listOf("/scrobble/stop"), paths())
    }

    @Test fun simklListsAreSortedAndReadOnlyAfterAChange() = runBlocking {
        linkSimkl()
        val library = """{"movies":[{"status":"plantowatch","movie":{"title":"Plan","year":2020,"ids":{"simkl":1,"imdb":"tt1"}}},{"status":"completed","movie":{"title":"Done","ids":{"imdb":"tt2"}}}],
            "shows":[{"status":"watching","show":{"title":"Now","ids":{"imdb":"tt3"}}},{"status":"plantowatch","show":{"title":"No number","ids":{"simkl":9}}}],
            "anime":[{"status":"plantowatch","anime_type":"movie","show":{"title":"Film","ids":{"imdb":"tt4"}}},{"status":"plantowatch","show":{"title":"S2","ids":{"imdb":"tt5"}}},{"status":"completed","anime_type":"tv","show":{"title":"S1","ids":{"imdb":"tt5"}}}]}"""
        answer = { path, _ -> ok(if (path.startsWith("/sync/activities")) """{"all":"T1"}""" else library) }
        val lists = simkl.lists("T0")!!
        assertEquals(listOf("movie:tt1", "movie:tt4"), lists.saved.map { "${it.type}:${it.id}" })
        assertEquals(setOf("tt2", "tt3", "tt5"), lists.elsewhere)
        assertEquals(listOf("movie:tt2"), lists.watchedMovies)
        assertEquals("T1", lists.stamp)
        asked.clear()
        assertNull(simkl.lists("T1"))
        assertEquals(listOf("/sync/activities"), paths())
        assertTrue("an empty library", simklLists("null", "x").saved.isEmpty())
    }

    @Test fun simklListChanges() = runBlocking {
        linkSimkl()
        simkl.changeList(listOf(film, show, title("other")), listOf(film))
        assertEquals(listOf("/sync/add-to-list", "/sync/history/remove"), paths())
        assertEquals("""{"movies":[{"ids":{"imdb":"tt1"},"to":"plantowatch"}],"shows":[{"ids":{"imdb":"tt7"},"to":"plantowatch"}]}""", JSONObject(asked[0].body).toString())
        assertEquals("""{"movies":[{"ids":{"imdb":"tt1"}}]}""", JSONObject(asked[1].body).toString())
    }

    @Test fun anEndedLoginKeepsWhatWaits() = runBlocking {
        linkSimkl()
        answer = { _, _ -> no(401) }
        simkl.onWatched(film, true)
        assertFalse(simkl.isLinked)
        linkSimkl()
        answer = { _, _ -> ok("{}") }
        asked.clear()
        assertTrue(simkl.flush())
        assertEquals(listOf("/sync/history"), paths())
    }

    // ---- AniList

    /** Answers for one anime: what the list there says, and which numbers belong to the title. */
    private fun anime(episodes: String, entry: String, numbers: String = """[{"anilist":77,"thetvdb-season":1},{"anilist":78,"thetvdb-season":2}]""") {
        asked.clear()
        answer = { path, body ->
            when {
                path.startsWith("/numbers/ids") -> ok("""{"anilist":55}""")
                path.startsWith("/numbers/") -> ok(numbers)
                "mutation" in body -> ok("""{"data":{"SaveMediaListEntry":{"id":1}}}""")
                else -> ok("""{"data":{"Media":{"episodes":$episodes,"mediaListEntry":$entry}}}""")
            }
        }
    }
    private fun changes() = asked.filter { "mutation" in it.body }.map { JSONObject(it.body).getJSONObject("variables").run { keys().asSequence().sorted().joinToString { k -> "$k=${get(k)}" } } }
    private fun finish(episode: Int, season: Int = 2) = runBlocking { aniList.onPlaying(anime, "tt5:$season:$episode", EpisodeSpot(season, episode), 95f, false) }

    @Test fun aniListTakesTheCodeOrTheWholeAddress() = runBlocking {
        val code = "abcdefghijklmnopqrstuvwxyz.123-_4"
        assertTrue("nothing is asked for nonsense", aniList.logIn("hello") is LinkAnswer.Refused && asked.isEmpty())
        answer = { _, _ -> no(400, """{"errors":[{"message":"Invalid token","status":400}],"data":null}""") }
        assertTrue(aniList.logIn(code) is LinkAnswer.Refused)
        answer = { _, _ -> ok("""{"data":{"Viewer":{"id":3}}}""") }
        assertEquals(LinkAnswer.Linked, aniList.logIn("https://anilist.co/api/v2/oauth/pin#access_token=$code&token_type=Bearer"))
        assertEquals("Bearer $code", asked.last().login)
        assertEquals("https://anilist.co/api/v2/oauth/authorize?client_id=12345&response_type=token", aniList.loginPage)
    }

    @Test fun aniListProgressOnlyGoesForward() {
        linkAniList()
        anime("12", "null"); finish(3)
        assertEquals(listOf("media=78, progress=3, status=CURRENT"), changes())
        anime("12", """{"id":9,"status":"CURRENT","progress":5}"""); finish(3)
        assertEquals("already further", emptyList<String>(), changes())
        finish(12)
        assertEquals(listOf("media=78, progress=12, status=COMPLETED"), changes())
        anime("12", """{"id":9,"status":"COMPLETED","progress":12}"""); finish(4)
        assertEquals("finished stays finished", emptyList<String>(), changes())
        anime("12", """{"id":9,"status":"REPEATING","progress":2}"""); finish(4)
        assertEquals(listOf("media=78, progress=4, status=REPEATING"), changes())
        anime("null", "null"); finish(900)
        assertEquals("still running", listOf("media=78, progress=900, status=CURRENT"), changes())
        anime("12", "null"); finish(13)
        assertEquals("they count differently", emptyList<String>(), changes())
        assertTrue(runBlocking { aniList.flush() })
    }

    @Test fun aniListIsOnlyToldWhatIsSure() = runBlocking {
        linkAniList()
        anime("12", "null", """[{"anilist":78,"thetvdb-season":2},{"anilist":79,"thetvdb-season":2}]"""); finish(3)
        assertEquals("one season, two entries", emptyList<String>(), changes())
        anime("12", "null"); finish(1, season = 0)
        assertEquals("extras", 0, asked.size)
        aniList.onPlaying(show, "tt7:1:1", EpisodeSpot(1, 1), 95f, false)
        aniList.onPlaying(anime, "tt5:1:1", EpisodeSpot(1, 1), 60f, false)
        aniList.onWatched(anime, false)
        assertEquals("a drama, half an episode, a mark taken away", 0, asked.size)
        aniList.onPlaying(title("kitsu:11").copy(type = "series"), "kitsu:11:4", null, 95f, false)
        assertEquals(listOf("media=55, progress=4, status=CURRENT"), changes())
    }

    @Test fun aniListPlanning() = runBlocking {
        linkAniList()
        val one = """[{"anilist":77,"thetvdb-season":1}]"""
        anime("12", "null", one); aniList.onSaved(anime, true)
        assertEquals(listOf("media=77, status=PLANNING"), changes())
        anime("12", """{"id":9,"status":"PLANNING","progress":0}""", one); aniList.onSaved(anime, false)
        assertEquals(listOf("id=9"), changes())
        anime("12", """{"id":9,"status":"CURRENT","progress":2}""", one); aniList.onSaved(anime, false); aniList.onSaved(anime, true)
        assertEquals("what was started stays", emptyList<String>(), changes())
        anime("12", "null", one); aniList.onWatched(anime, true)
        assertEquals(listOf("media=77, progress=12, status=COMPLETED"), changes())
    }

    @Test fun aniListAddsTheFirstSeasonOfALongSeries() = runBlocking {
        linkAniList()
        val many = """[{"anilist":90,"thetvdb-season":0,"media":"OVA"},{"anilist":78,"thetvdb-season":2,"media":"TV"},{"anilist":70,"thetvdb-season":1,"media":"SPECIAL"},{"anilist":77,"thetvdb-season":1,"media":"TV"},{"anilist":79,"thetvdb-season":1,"media":"TV"}]"""
        anime("12", "null", many); aniList.onSaved(anime, true)
        assertEquals(listOf("media=77, status=PLANNING"), changes())
        assertEquals(AniListAccount.Fate.SENT to anime.title, aniList.lastFate)
        anime("12", """{"id":9,"status":"PLANNING","progress":0}""", many); aniList.onSaved(anime, false)
        assertEquals("the same one goes again", listOf("id=9"), changes())
        aniList.onWatched(anime, true)
        assertEquals("which season was watched is not known", AniListAccount.Fate.UNSURE, aniList.lastFate!!.first)
    }

    @Test fun aniListIsToldAboutWhatWasSavedBefore() = runBlocking {
        linkAniList()
        anime("12", "null")
        aniList.plan(listOf(anime, film.copy(genres = listOf("Drama"))))
        assertEquals("nothing leaves before the rest is ready", 0, asked.size)
        assertTrue(aniList.flush())
        assertEquals(listOf("media=77, status=PLANNING"), changes())
    }

    @Test fun aniListAsksWhenAnAddOnDoesNotSayTheKind() = runBlocking {
        linkAniList()
        anime("12", "null"); aniList.onSaved(anime.copy(genres = emptyList()), true)
        assertEquals(listOf("media=77, status=PLANNING"), changes())
        val before = aniList.lastFate
        anime("12", "null", "[]"); aniList.onSaved(film.copy(title = "A film", genres = emptyList()), true)
        assertEquals(emptyList<String>(), changes())
        assertEquals("a film is nothing to talk about", before, aniList.lastFate)
        aniList.onSaved(anime.copy(title = "Unknown"), true)
        assertEquals(AniListAccount.Fate.NOT_ANIME to "Unknown", aniList.lastFate)
        answer = { _, _ -> no(500) }
        aniList.onSaved(anime.copy(id = "tt55", title = "Later"), true)
        assertEquals(AniListAccount.Fate.WAITS to "Later", aniList.lastFate)
    }

    @Test fun aniListWaitsWhenItIsBusy() = runBlocking {
        linkAniList()
        answer = { path, _ -> if (path.startsWith("/numbers")) ok("""[{"anilist":78,"thetvdb-season":2}]""") else no(429) }
        finish(3)
        assertFalse(aniList.flush())
        answer = { _, _ -> no(500) }
        assertFalse("the list of numbers is away", aniList.flush())
        anime("12", "null")
        assertTrue(aniList.flush())
        assertEquals(listOf("media=78, progress=3, status=CURRENT"), changes())
    }

    // ---- Kept on the phone

    @Test fun loginsStayOutOfBackupsAndGoWithTheProfile() = runBlocking {
        linkSimkl(); linkAniList(); storage.saveString("trakt_access@p1", "T1"); storage.saveString("simkl_access@p2", "S2")
        val backup = storage.exportBackupJson()
        listOf("S1", "L1", "T1", "S2", "key", "12345").forEach { assertFalse(it, "\"$it\"" in backup) }
        SyncKeys.forget(storage, "p1")
        assertFalse(simkl.isLinked || aniList.isLinked || TraktAccount(storage, profile = "p1").isLinked)
        assertTrue(SimklAccount(storage, profile = "p2").isLinked)
    }

    /** Free Trakt lists have room for only so many titles. The refusal once held up everything that was waiting behind it. */
    @Test fun aFullTraktListHoldsNothingUp() = runBlocking {
        val trakt = TraktAccount(storage, server.url("").toString().trimEnd('/'), profile = "p1").apply { saveKey("key", "") }
        storage.saveString("trakt_access@p1", "T1"); storage.saveString("trakt_until@p1", (System.currentTimeMillis() + 604_800_000L).toString())
        answer = { path, _ -> if (path.startsWith("/sync/watchlist")) no(420) else ok("{}") }
        trakt.onSaved(film, true)
        assertTrue(trakt.isFull)
        trakt.onWatched(film, true)
        assertEquals(listOf("/sync/watchlist", "/sync/history"), paths())
        answer = { _, _ -> ok("{}") }
        trakt.onSaved(show, true)
        assertFalse("there is room again", trakt.isFull)
    }

    @Test fun theOldTraktLoginStaysWithItsProfile() {
        storage.saveString("trakt_access", "A"); storage.saveString("trakt_refresh", "R"); storage.saveString("trakt_profile", "p2"); storage.saveString("trakt_known", "tt1")
        SyncKeys.moveOldTrakt(storage, listOf("p1", "p2"), "p1")
        assertTrue(TraktAccount(storage, profile = "p2").isLinked)
        assertFalse(TraktAccount(storage, profile = "p1").isLinked || TraktAccount(storage).isLinked)
        assertEquals("tt1", storage.getString("trakt_known@p2", ""))
    }

    @Test fun listsWithTitlesInOtherPlaces() {
        val (planned, started, unknown, gone, added) = (1..5).map { title("tt$it") }
        // Saved here: planned, started (now "watching" there) and one the website does not know. "gone" was just taken out of Saved.
        val merge = mergeLists(listOf(planned, started, unknown), listOf(planned, gone, added), known = setOf("tt1", "tt2"), hadHere = setOf("tt1", "tt2", "tt3", "tt4"), elsewhere = setOf("tt2"))
        assertEquals(ListMerge(addHere = listOf(added), removeHere = emptyList(), addThere = listOf(unknown), removeThere = listOf(gone)), merge)
    }
}
