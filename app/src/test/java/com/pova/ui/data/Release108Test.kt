package com.pova.ui.data

import com.pova.ui.screens.*
import com.pova.ui.model.PosterSize
import com.pova.ui.player.SeekTaps
import org.junit.Assert.*
import org.junit.Test
import org.json.JSONObject
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class Release108Test {
    @Test fun percentage() {
        assertNull(watchedPercent(25, 0))
        assertEquals("100%", watchedPercent(101, 100))
        assertEquals("25%", watchedPercent(25, 100))
    }
    @Test fun posterScale() {
        assertEquals(1f, chartScale(PosterSize.COMPACT))
        assertTrue(chartScale(PosterSize.LARGE) > chartScale(PosterSize.STANDARD))
        assertTrue(chartScale(PosterSize.STANDARD) > 1f)
    }
    @Test fun consecutiveTaps() {
        val taps = SeekTaps()
        assertEquals(10L, taps.add(10000, 0))
        assertEquals(14L, taps.add(4000, 300))
        assertEquals(5L, taps.add(-5000, 400))
        assertEquals(5L, taps.add(-5000, 1400))
    }
    @Test fun utf16() {
        val sample = "Привет"
        assertEquals(sample, decodeCaption(sample.toByteArray(Charsets.UTF_16), "UTF-8"))
        assertEquals(sample, decodeCaption(sample.toByteArray(charset("windows-1251")), "windows-1251"))
    }
    @Test fun retryOnce() = kotlinx.coroutines.test.runTest {
        var count = 0
        val value = retryCaption(true) { if (++count == 1) throw java.io.IOException() else "OK" }
        assertEquals("OK", value)
        assertEquals(2, count)
    }
    @Test fun noLocalRetry() = kotlinx.coroutines.test.runTest {
        var count = 0
        runCatching { retryCaption(false) { count++; throw java.io.IOException() } }
        assertEquals(1, count)
    }
    @Test fun airingMatch() {
        val data = JSONObject("""{"data":{"Media":{"id":1,"status":"RELEASING","nextAiringEpisode":{"episode":5,"airingAt":200}}}}""")
        assertEquals(5, broadcast(data,1,0)?.episode)
        assertNull(broadcast(data,2,0))
        assertNull(broadcast(data,1,200000))
    }
    @Test fun artworkPriority() {
        val data = JSONObject("""{"hdmovielogo":[{"url":"https://assets.fanart.tv/logo"}],"moviebackground":[{"url":"https://assets.fanart.tv/wide"}]}""")
        val art = withFanart(TitleArt("wide",listOf("logo")),data,"Automatic")
        assertEquals("wide", art.wide)
        assertEquals(listOf("logo","https://assets.fanart.tv/logo"),art.logos)
        assertTrue(OptionalMedia.KEY in credentialNames)
    }
    @Test fun ratingTags() {
        val data = JSONObject("""{"content_ratings":{"results":[{"iso_3166_1":"US","rating":"TV-MA","descriptors":["Violence","Drama"]}]}}""")
        assertEquals(listOf("Violence"), Tmdb("").descriptors(data,"US"))
    }
}
