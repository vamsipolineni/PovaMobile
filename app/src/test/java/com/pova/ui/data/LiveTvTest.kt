package com.pova.ui.data

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.pova.ui.data.db.LiveDatabase
import com.pova.ui.data.db.PovaDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.zip.GZIPOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class LiveTvTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, LiveDatabase::class.java).build()
    private val pova = Room.inMemoryDatabaseBuilder(context, PovaDatabase::class.java).build()
    private val storage = PovaStorage(context, pova, CoroutineScope(Dispatchers.IO))
    private val tv = LiveTv(context, storage, db)
    private val server = MockWebServer()
    private val answers = mutableMapOf<String, () -> MockResponse>()

    @Before fun start() {
        runBlocking { storage.hydrate() }
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = answers[request.requestUrl!!.encodedPath]?.invoke() ?: MockResponse().setResponseCode(404)
        }
        server.start()
    }
    @After fun stop() { server.shutdown(); db.close(); pova.close() }

    private fun read(text: String): Pair<M3u.Result, List<PlaylistEntry>> {
        val found = mutableListOf<PlaylistEntry>()
        return M3u.read(text.reader().buffered()) { found += it } to found
    }

    @Test fun readsWhatPlaylistsSay() {
        val (result, found) = read("\uFEFF" + """
            #EXTM3U url-tvg="https://g.test/a.xml.gz,https://g.test/b.xml"
            #EXTINF:-1 tvg-id="nova.uk" tvg-logo="https://l.test/n.png" group-title="News;UK",Nova News, the first
            #EXTVLCOPT:http-user-agent=TV Box/2.0
            #EXTVLCOPT:http-referrer=https://nova.test/
            https://s.test/nova.m3u8?token=a|b

            #EXTINF:-1 tvg-name="Sport, One" group-title="",
            #EXTGRP:Sports
            http://s.test/live/me/secret/12
            #EXTINF:-1,Third
            https://s.test/3.ts|User-Agent=Box%201&Referer=https://r.test/
            #EXTINF:7200 group-title="Films",A Film
            https://s.test/movie/me/secret/9.mkv
            #EXTINF:-1,Odd
            rtp://239.0.0.1:1234
        """.trimIndent())
        assertEquals("https://g.test/a.xml.gz", result.guideUrl)
        assertEquals(3, result.channels); assertEquals("films are no channels", 1, result.films)
        val (nova, sport, third) = found
        assertEquals("Nova News, the first", nova.name); assertEquals("News", nova.group); assertEquals("nova.uk", nova.guideId)
        assertEquals("https://l.test/n.png", nova.logo)
        assertEquals("https://s.test/nova.m3u8?token=a", nova.url)
        assertEquals(mapOf("User-Agent" to "TV Box/2.0", "Referer" to "https://nova.test/"), nova.headers)
        assertEquals("Sport, One", sport.name); assertEquals("Sports", sport.group); assertTrue(sport.headers.isEmpty()); assertNull(sport.logo)
        assertEquals("https://s.test/3.ts", third.url); assertEquals(mapOf("User-Agent" to "Box 1", "Referer" to "https://r.test/"), third.headers)
    }

    @Test fun refusesWhatIsNoPlaylist() {
        assertThrows(IllegalArgumentException::class.java) { read("<html><body>Log in first</body></html>") }
        assertEquals("the parts of one stream are no channels", 0, read("#EXTM3U\n#EXT-X-TARGETDURATION:6\nhttps://s.test/1.ts").first.channels)
    }

    @Test fun readsTimesOfGuides() {
        fun at(text: String) = Instant.parse(text).toEpochMilli()
        assertEquals(at("2026-03-14T15:00:00Z"), Xmltv.time("20260314203000 +0530"))
        assertEquals(at("2026-03-14T20:30:00Z"), Xmltv.time("20260314203000"))
        assertEquals(at("2026-03-14T20:30:00Z"), Xmltv.time("202603142030 +0000"))
        assertNull(Xmltv.time("soon")); assertNull(Xmltv.time(null)); assertNull(Xmltv.time("20269914203000"))
    }

    @Test fun namesMeetTheirGuide() {
        assertEquals(plainChannelName("BBC One HD"), plainChannelName("bbc one"))
        assertEquals(plainChannelName("[UK] Nova-News (backup)"), plainChannelName("Nova News"))
        assertFalse(plainChannelName("ఈటీవీ") == plainChannelName("జెమినీ"))
    }

    private val list = """#EXTM3U
#EXTINF:-1 tvg-id="nova.uk" group-title="News",Nova News
https://s.test/nova.m3u8
#EXTINF:-1 group-title="Sports",Sport One HD
https://s.test/sport.m3u8
#EXTINF:-1 group-title="Sports",Sport One HD
https://s.test/sport-2.m3u8
"""
    private val stamp = DateTimeFormatter.ofPattern("yyyyMMddHHmmss Z").withZone(ZoneOffset.UTC)
    private fun guide(now: Long): ByteArray {
        fun show(channel: String, from: Int, to: Int, title: String) =
            """<programme channel="$channel" start="${stamp.format(Instant.ofEpochMilli(now + from * 60_000L))}" stop="${stamp.format(Instant.ofEpochMilli(now + to * 60_000L))}"><title lang="en">$title</title><desc>About &amp; more</desc><category>x</category></programme>"""
        val text = """<?xml version="1.0" encoding="UTF-8"?><!DOCTYPE tv SYSTEM "xmltv.dtd"><tv><channel id="NOVA.uk"><display-name>Nova</display-name></channel>
            <channel id="77"><display-name>77</display-name><display-name>sport one</display-name></channel><channel id="none"><display-name>Nobody</display-name></channel>
            ${show("NOVA.uk", -200, -100, "Long over")}${show("NOVA.uk", -20, 10, "Evening Report")}${show("NOVA.uk", 10, 70, "World Tonight")}
            ${show("77", -5, 60, "Cup Final")}${show("none", -5, 60, "Nothing")}${show("77", 60 * 24 * 9, 60 * 24 * 9 + 30, "Next week")}</tv>"""
        return ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(text.toByteArray()) } }.toByteArray()
    }

    @Test fun keepsChannelsAndWhatIsOn() = runBlocking {
        answers["/list.m3u"] = { MockResponse().setBody(list) }
        answers["/guide.xml.gz"] = { MockResponse().setBody(Buffer().write(guide(System.currentTimeMillis()))) }
        val added = tv.refresh(Playlist("p", "Home", server.url("/list.m3u").toString(), guideUrl = server.url("/guide.xml.gz").toString()))
        assertEquals(3, added.channels); assertEquals(2, added.groups); assertTrue(added.updatedAt > 0)
        val channels = tv.channels()
        assertEquals(listOf("Nova News", "Sport One HD", "Sport One HD"), channels.map { it.name })
        assertEquals("every channel has its own key", 3, channels.map { it.key }.distinct().size)

        tv.refreshGuide(added)
        val now = System.currentTimeMillis()
        assertEquals("the id may be written in capitals", listOf("Evening Report", "World Tonight"), tv.upNext(channels[0], now).map { it.title })
        assertEquals("found by its name", listOf("Cup Final"), tv.upNext(channels[1], now).map { it.title })
        assertEquals("About & more", tv.upNext(channels[1], now).first().about)
        assertEquals("only what matters is kept", 3, tv.between(channels[0], 0, Long.MAX_VALUE).size + tv.between(channels[1], 0, Long.MAX_VALUE).size)

        // The list again, with new addresses: the keys favourites are stored by stay.
        answers["/list.m3u"] = { MockResponse().setBody(list.replace("s.test", "new.test")) }
        tv.refresh(added)
        assertEquals(channels.map { it.key }, tv.channels().map { it.key })
        assertTrue(tv.channels().all { "new.test" in it.url })
    }

    @Test fun aBadAnswerTakesNothingAway() = runBlocking {
        answers["/list.m3u"] = { MockResponse().setBody(list) }
        answers["/guide.xml.gz"] = { MockResponse().setBody(Buffer().write(guide(System.currentTimeMillis()))) }
        val added = tv.refresh(Playlist("p", "Home", server.url("/list.m3u").toString(), guideUrl = server.url("/guide.xml.gz").toString()))
        tv.refreshGuide(added)
        for (bad in listOf("<html>Expired</html>", "#EXTM3U\n", "")) {
            answers["/list.m3u"] = { MockResponse().setBody(bad) }
            assertTrue(bad, runCatching { tv.refresh(added) }.isFailure)
        }
        answers["/guide.xml.gz"] = { MockResponse().setBody("<tv><programme") }
        assertTrue(runCatching { tv.refreshGuide(added) }.isFailure)
        answers.clear()
        assertEquals("The server answered with 404", runCatching { tv.refresh(added) }.exceptionOrNull()?.message)
        assertEquals(3, tv.channels().size)
        assertEquals(2, tv.upNext(tv.channels()[0], System.currentTimeMillis()).size)
        tv.remove(added)
        assertEquals(0, tv.channels().size)
    }

    @Test fun remembersPlaylistsAndFavourites() = runBlocking {
        val playlist = Playlist("p", "Home \"TV\"", "https://s.test/get.php?username=me&password=secret", "", "https://g.test/x", 5, 2, 7L, 8L)
        tv.save(listOf(playlist))
        tv.saveFavourites("asha", listOf("p|a|a", "p|b|b"))
        assertEquals(listOf(playlist), tv.playlists())
        assertEquals(listOf("p|a|a", "p|b|b"), tv.favourites("asha")); assertEquals(emptyList<String>(), tv.favourites("ravi"))
        assertFalse("links can hold a password, so they stay out of the backup", "secret" in storage.exportBackupJson())
    }

    @Test fun aLongListIsReadQuickly() {
        val many = buildString { append("#EXTM3U\n"); repeat(20_000) { append("#EXTINF:-1 tvg-id=\"c$it\" group-title=\"Group ${it % 60}\",Channel $it\nhttps://s.test/$it.m3u8\n") } }
        val from = System.nanoTime()
        assertEquals(20_000, read(many).second.size)
        val took = (System.nanoTime() - from) / 1_000_000
        assertTrue("took $took ms", took < 5_000)
    }

    @Test fun aChannelIsNoSeries() {
        assertFalse(title("c").copy(type = "tv").isSeries); assertTrue(title("c").copy(type = "tv").isLive)
        assertTrue(title("s").copy(type = "series").isSeries)
        assertEquals("Test · News Channels", catalogRowTitle("Test", "News", "tv"))
    }
}
