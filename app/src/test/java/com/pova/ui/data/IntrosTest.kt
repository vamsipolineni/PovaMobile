package com.pova.ui.data

import android.app.Application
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

/** Finding openings in the lists of viewers. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class IntrosTest {
    private val server = MockWebServer()
    private val asked = java.util.Collections.synchronizedList(mutableListOf<String>())
    private var answers = mapOf<String, String>()
    private lateinit var intros: Intros
    private val hour = 3_600_000L
    private val short = 1_440_000L

    @Before fun start() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                asked += request.path!!
                return answers.entries.firstOrNull { request.path!!.startsWith(it.key) }?.let { MockResponse().setBody(it.value) } ?: MockResponse().setResponseCode(404)
            }
        }
        server.start()
        val at = server.url("").toString().trimEnd('/')
        intros = Intros("$at/series", "$at/anime", AnimeNumbers("$at/numbers"))
    }
    @After fun stop() = server.shutdown()

    private val show = title("tt0903747").copy(type = "series", genres = listOf("Drama"))
    private fun find(item: CatalogItem, video: String, spot: EpisodeSpot?, length: Long = hour) = runBlocking { intros.find(item, video, spot, length) }
    private fun skips(start: Double, end: Double, length: Double = 1440.0) =
        """{"found":true,"results":[{"interval":{"startTime":$start,"endTime":$end},"skipType":"op","skipId":"x","episodeLength":$length}]}"""

    @Test fun seriesComeFromTheIntroDb() {
        answers = mapOf("/series/media" to """{"type":"tv","intro":[{"start_ms":null,"end_ms":2000},{"start_ms":60500,"end_ms":95000}],"recap":[]}""")
        assertEquals(IntroSpot(60_500, 95_000), find(show, "tt0903747:2:5", EpisodeSpot(2, 5)))
        assertEquals(listOf("/series/media?imdb_id=tt0903747&season=2&episode=5&duration_ms=3600000"), asked.toList())
    }

    @Test fun nonsenseIsNotBelieved() {
        for (bad in listOf("""{"start_ms":0,"end_ms":900000}""", """{"start_ms":3000000,"end_ms":3060000}""", """{"start_ms":90000,"end_ms":10000}""", """{"start_ms":5000,"end_ms":null}""")) {
            answers = mapOf("/series/media" to """{"intro":[$bad]}""")
            assertNull(bad, find(show, "tt0903747:2:5", EpisodeSpot(2, 5)))
        }
        assertEquals("a drama is never looked for at AniSkip", 4, asked.size)
    }

    @Test fun animeWithItsOwnNumber() {
        answers = mapOf("/numbers/ids?source=kitsu&id=11134" to """{"myanimelist":31080}""", "/anime/skip-times/31080/5?" to skips(30.5, 120.25))
        assertEquals(IntroSpot(30_500, 120_250), find(title("kitsu:11134").copy(type = "series"), "kitsu:11134:5", null, short))
        asked.clear()
        find(title("mal:31080").copy(type = "series"), "mal:31080:5", null, short)
        assertEquals("/anime/skip-times/31080/5?types[]=op&types[]=mixed-op&episodeLength=1440", java.net.URLDecoder.decode(asked.single(), "UTF-8"))
    }

    @Test fun animeBySeason() {
        val anime = show.copy(genres = listOf("Animation"))
        answers = mapOf("/numbers/imdb" to """[{"myanimelist":1,"thetvdb-season":1},{"myanimelist":2,"thetvdb-season":2}]""", "/anime/skip-times/2/5?" to skips(0.0, 90.0))
        assertEquals(IntroSpot(0, 90_000), find(anime, "tt0903747:2:5", EpisodeSpot(2, 5), short))
        // Two halves of a season: no guess.
        answers = mapOf("/numbers/imdb" to """[{"myanimelist":2,"thetvdb-season":2},{"myanimelist":3,"thetvdb-season":2}]""", "/anime/" to skips(0.0, 90.0))
        assertNull(find(anime, "tt0903747:2:5", EpisodeSpot(2, 5), short))
    }

    @Test fun anotherCutOfTheEpisodeIsNotUsed() {
        answers = mapOf("/anime/" to skips(30.0, 120.0, length = 1300.0))
        assertNull(find(title("mal:7").copy(type = "series"), "mal:7:1", null, short))
    }

    @Test fun filmsClipsAndSpecialsAskNobody() {
        assertNull(find(title("tt0133093"), "tt0133093", null))
        assertNull(find(show, "tt0903747:0:1", EpisodeSpot(0, 1)))
        assertNull(find(show, "tt0903747:1:1", EpisodeSpot(1, 1), 60_000))
        assertEquals(emptyList<String>(), asked.toList())
    }
}
