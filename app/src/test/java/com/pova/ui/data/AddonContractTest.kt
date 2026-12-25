package com.pova.ui.data

import android.app.Application
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What pova expects from an add-on, checked against a local server. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class AddonContractTest {
    private val server = MockWebServer()
    @Before fun start() = server.start()
    @After fun stop() = server.shutdown()

    private fun reply(json: String) = server.enqueue(MockResponse().setBody(json))
    private fun install(manifest: String): InstalledAddon {
        reply(manifest)
        return runBlocking { AddonRepository.fetchManifest(server.url("/cfg/manifest.json").toString()) }
            .also { server.takeRequest() }
    }

    private val manifest = """
        {"id":"t.addon","name":"Test","version":"1.2.0","types":["movie","series"],
         "resources":["catalog",{"name":"stream","types":["movie"]}],
         "catalogs":[
           {"type":"movie","id":"top","name":"Top","extra":[{"name":"search"},{"name":"skip"}]},
           {"type":"movie","id":"genre","extra":[{"name":"genre","isRequired":true,"options":["Drama"]}]},
           {"type":"movie","id":"find","extra":[{"name":"search","isRequired":true}]}]}
    """

    @Test fun readsBothResourceFormsAndRequiredExtras() {
        val addon = install(manifest)
        assertTrue(addon.supportsResource("catalog") && addon.supportsResource("stream"))
        assertTrue(addon.catalogs[0].supportsSearch)
        assertEquals("Drama", addon.catalogs[1].defaultGenre)
        assertEquals(listOf("top", "genre"), addon.homeCatalogs.map { it.id })
    }

    @Test fun buildsCatalogAddressesTheProtocolWay() = runBlocking {
        val addon = install(manifest)
        repeat(4) { reply("""{"metas":[{"id":"tt1","type":"movie","name":"One"}]}""") }
        assertEquals("One", AddonRepository.fetchCatalog(addon, addon.catalogs[0]).single().title)
        AddonRepository.fetchCatalog(addon, addon.catalogs[0], skip = 100)
        AddonRepository.fetchCatalog(addon, addon.catalogs[1], skip = 20)
        AddonRepository.fetchCatalog(addon, addon.catalogs[0], searchQuery = "a b&c")
        assertEquals(
            listOf(
                "/cfg/catalog/movie/top.json", "/cfg/catalog/movie/top/skip=100.json",
                "/cfg/catalog/movie/genre/genre=Drama&skip=20.json", "/cfg/catalog/movie/top/search=a%20b%26c.json",
            ),
            List(4) { server.takeRequest().path },
        )
    }

    @Test fun findsPreviewPicturesAndKeepsThemOutOfTheSubtitles() = runBlocking {
        val addon = install(manifest)
        reply(
            """{"streams":[{"name":"A","url":"https://cdn/a.mkv","behaviorHints":{"thumbnails":"https://cdn/a.vtt"}},
               {"name":"B","url":"https://cdn/b.mkv","subtitles":[{"lang":"en","url":"https://s/1.srt"},{"kind":"thumbnails","lang":"x","url":"https://cdn/b.vtt"}]},
               {"name":"C","url":"https://cdn/c.mkv"}]}""",
        )
        val streams = AddonRepository.fetchStreams(addon, "movie", "tt1")
        assertEquals(listOf("https://cdn/a.vtt", "https://cdn/b.vtt", null), streams.map { it.previews })
        assertEquals(listOf("en"), streams[1].captions.map { it.first })
    }

    @Test fun keepsOnlyPlayableStreamsAndSafeHeaders() = runBlocking {
        val addon = install(manifest)
        reply(
            """{"streams":[{"infoHash":"abc"},{"externalUrl":"https://x"},
               {"name":"HD","url":"https://cdn/v.mkv","behaviorHints":{"proxyHeaders":{"request":
                 {"Referer":"https://r","Host":"evil","User-Agent":"UA"}}},
                "subtitles":[{"lang":"en","url":"https://s/1.srt"},{"lang":"xx","url":"http://insecure"}]}]}""",
        )
        val stream = AddonRepository.fetchStreams(addon, "series", "tt1:1:2").single()
        assertEquals("/cfg/stream/series/tt1%3A1%3A2.json", server.takeRequest().path)
        assertEquals(setOf("Referer", "User-Agent"), stream.headers.keys)
        assertEquals(listOf("en" to "https://s/1.srt"), stream.captions)
    }

    @Test fun reportsServerErrorsAndToleratesEmptyAnswers() {
        val addon = install(manifest)
        server.enqueue(MockResponse().setResponseCode(500))
        assertThrows(IllegalStateException::class.java) { runBlocking { AddonRepository.fetchCatalog(addon, addon.catalogs[0]) } }
        reply("{}")
        assertTrue(runBlocking { AddonRepository.fetchCatalog(addon, addon.catalogs[0]) }.isEmpty())
        assertFalse(addon.configurationRequired)
    }
}
