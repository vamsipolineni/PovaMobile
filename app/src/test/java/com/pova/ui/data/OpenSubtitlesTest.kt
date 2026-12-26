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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** OpenSubtitles, against a local server that answers as the real one is known to. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class OpenSubtitlesTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val server = MockWebServer()
    private val asked = java.util.Collections.synchronizedList(mutableListOf<RecordedRequest>())
    private var rows = ""
    private var token = "T1"
    private var download: (RecordedRequest) -> MockResponse = { MockResponse().setBody("""{"link":"https://dl.test/a.srt","remaining":4}""") }
    private lateinit var storage: PovaStorage
    private lateinit var service: OpenSubtitles

    @Before fun start() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                asked += request
                val path = request.path!!
                return when {
                    request.getHeader("Api-Key") != "good" -> MockResponse().setResponseCode(403).setBody("""{"message":"You cannot consume this service"}""")
                    path.startsWith("/login") -> if ("\"right\"" in request.body.readUtf8()) MockResponse().setBody("""{"token":"$token","base_url":"evil.test","status":200}""") else MockResponse().setResponseCode(401).setBody("{}")
                    path.startsWith("/subtitles") -> MockResponse().setBody("""{"total_count":1,"data":[$rows]}""")
                    path.startsWith("/download") -> download(request)
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        server.start()
        storage = PovaStorage(context, Room.inMemoryDatabaseBuilder(context, PovaDatabase::class.java).build(), CoroutineScope(Dispatchers.IO))
        service = OpenSubtitles(storage, server.url("").toString().trimEnd('/')).also { it.saveKey(" good ") }
    }
    @After fun stop() = server.shutdown()

    private fun row(file: Int, language: String = "en", downloads: Int = 1, more: String = "", title: String = "Rain") =
        """{"id":"$file","attributes":{"language":"$language","release":"R$file","download_count":$downloads,"feature_details":{"title":"$title","parent_title":"$title"}$more,"files":[{"file_id":$file,"file_name":"x"}]}}"""
    private fun find(item: CatalogItem, spot: EpisodeSpot? = null) = runBlocking { service.find(item, spot) }
    private fun link(file: Long) = runBlocking { service.linkOf(FoundSubtitle(file, "en", "", 0, false)) }
    private fun problem(work: () -> Unit) = try { work(); "" } catch (e: SubtitleProblem) { e.message }

    @Test fun filmsAndEpisodesAreAskedByNumber() {
        service.pick("te", true)
        find(title("tt0133093"))
        find(title("tt0903747").copy(type = "series"), EpisodeSpot(2, 5))
        assertEquals("/subtitles?imdb_id=133093&languages=en,te", asked[0].path)
        assertEquals("/subtitles?episode_number=5&languages=en,te&parent_imdb_id=903747&season_number=2", asked[1].path)
        assertTrue(asked[0].getHeader("User-Agent")!!.startsWith("pova v"))
        assertEquals("a whole series has no subtitles", emptyList<Any>(), find(title("tt0903747").copy(type = "series")))
    }

    @Test fun theBestOfEachLanguageComesFirst() {
        service.pick("te", true)
        rows = ((1..8).map { row(it, downloads = it) } + row(20, "te") + row(21, "fr") + row(22, downloads = 99, more = ""","machine_translated":true""") + row(23, downloads = 99, more = ""","ai_translated":true""")).joinToString(",")
        assertEquals(listOf(8L, 7L, 6L, 5L, 4L, 20L), find(title("tt1")).map { it.file })
    }

    @Test fun withoutANumberOnlyTheSameNameCounts() {
        rows = row(1, title = "Rain") + "," + row(2, title = "Rain Man")
        assertEquals(listOf(1L), find(title("kitsu:1").copy(title = "Rain", year = "2024", imdbKey = null)).map { it.file })
        assertEquals("/subtitles?languages=en&query=rain&type=movie&year=2024", asked[0].path)
    }

    @Test fun aFileIsFetchedOnce() {
        assertEquals("https://dl.test/a.srt", link(7)); link(7)
        assertEquals(1, asked.count { it.path == "/download" })
        assertEquals(null, asked[0].getHeader("Authorization"))
    }

    @Test fun anOldLoginIsRenewed() {
        runBlocking { service.logIn(" asha ", "right") }
        assertEquals("asha", service.account)
        token = "T2"
        download = { if (it.getHeader("Authorization") == "Bearer T2") MockResponse().setBody("""{"link":"https://dl.test/b.srt","remaining":0}""") else MockResponse().setResponseCode(401).setBody("{}") }
        assertEquals("the last one of the day still counts", "https://dl.test/b.srt", link(8))
        assertEquals("another server than theirs never gets the login", 4, asked.size)
    }

    @Test fun problemsAreSaidInPlainWords() {
        assertEquals("The name or the password is not right.", problem { runBlocking { service.logIn("asha", "wrong") } })
        assertEquals("", service.account)
        download = { MockResponse().setResponseCode(406).setBody("""{"remaining":-1,"message":"You have downloaded your allowed 5 subtitles"}""") }
        assertTrue(problem { link(1) }.startsWith("No more subtitles today without an account"))
        runBlocking { service.logIn("asha", "right") }
        assertEquals("You have used all your OpenSubtitles downloads for today.", problem { link(1) })
        service.saveKey("bad")
        assertTrue(problem { find(title("tt1")) }.startsWith("OpenSubtitles refused the key"))
        server.shutdown()
        assertEquals("OpenSubtitles does not answer. Try again later.", problem { find(title("tt1")) })
    }

    @Test fun keyAndPasswordNeverLeaveInABackup() {
        runBlocking { service.logIn("asha", "right") }
        val backup = runBlocking { storage.exportBackupJson() }
        assertTrue(JSONObject(backup).length() > 0)
        listOf("opensubtitles_key", "opensubtitles_password", "opensubtitles_token", "opensubtitles_name").forEach { assertFalse(it, it in backup) }
        service.saveKey("")
        assertEquals("" to "", service.account to storage.getString("opensubtitles_password", ""))
        assertFalse(service.isReady)
    }
}
