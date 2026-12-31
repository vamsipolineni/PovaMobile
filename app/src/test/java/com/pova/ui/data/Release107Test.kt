package com.pova.ui.data

import androidx.media3.common.PlaybackException
import com.pova.ui.player.*
import com.pova.ui.screens.pagePictures
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class Release107Test {
    @get:Rule val temp = TemporaryFolder()
    private val sample = """{"Response":"True","imdbID":"tt7","Rated":"PG-13","Awards":"Won 1 Oscar.","imdbRating":"7.6","Metascore":"81","Ratings":[{"Source":"Rotten Tomatoes","Value":"96%"}]}"""
    private val film = CatalogItem("tt7", "movie", "Quiet", null, "https://addon/image", description = "", year = "", rating = "", genres = emptyList(), addonName = "A", addonBaseUrl = "a")
    @Test fun downloadIdentity() {
        val one = DownloadAbout(film,"tt7:1:1","First",null)
        assertTrue(one.sameVideo(one.copy(label="Updated")))
        assertFalse(one.sameVideo(one.copy(videoId="tt7:1:2")))
        assertFalse(one.sameVideo(one.copy(item=film.copy(id="tt8"))))
    }
    @Test fun privateDownloadErrors() {
        assertTrue(downloadFailure(java.net.SocketTimeoutException()).contains("timed out"))
        assertTrue(downloadFailure(java.net.UnknownHostException()).contains("network"))
        assertFalse(downloadFailure(java.io.IOException("secret")).contains("secret"))
    }
    @Test fun staleSelection() {
        val requests = CaptionRequests()
        val before = requests.current
        requests.invalidate()
        assertNotEquals(before, requests.current)
    }

    @Test fun matchesByMeaning() {
        val japanese = TrackChoice("embedded","ja")
        val commentary = japanese.copy(role=8)
        val tracks = listOf(commentary,japanese,japanese.copy(language="en"))
        assertEquals(japanese,japanese.match(tracks.reversed()){ it })
        assertNull(japanese.match(listOf(commentary)){ it })
        assertNull(japanese.match(listOf(japanese,japanese)){ it })
        assertNull(japanese.match(listOf(japanese.copy(origin="addon:A"))){ it })
        assertEquals(commentary,TrackChoice.from(commentary.json()))
    }

    @Test fun seriesKeysAreScoped() {
        val show = film.copy(type="series")
        assertNull(seriesKey("a",film))
        assertNull(seriesKey("a",film.copy(type="tv")))
        assertNotEquals(seriesKey("a",show),seriesKey("b",show))
        assertEquals(seriesKey("a",show),seriesKey("a",show.copy(title="Translated")))
    }

    @Test fun timerLabels() {
        assertEquals("End of episode",endTimerLabel("anime",false,false))
        assertEquals("End of movie",endTimerLabel("movie",false,false))
        assertNull(endTimerLabel("tv",true,false))
        assertNull(endTimerLabel("series",false,true))
    }
    @Test fun externalPlayerHeaders() {
        assertFalse(needsHeaderWarning(emptyMap()))
        for (name in listOf("Authorization","reFERer","Cookie","X-Custom"))
            assertTrue(needsHeaderWarning(mapOf(name to "example")))
    }

    private fun prefs() = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        .getSharedPreferences("test_credentials",0).also { it.edit().clear().commit() }

    @Test fun migrateAndRetry() {
        val prefs = prefs()
        val home = temp.newFolder()
        val key = javax.crypto.KeyGenerator.getInstance("AES").generateKey()
        prefs.edit().putString("daily_token","original-value").commit()
        CredentialStore(home,prefs) { _,_ -> error("Unavailable") }.load()
        assertEquals("original-value",prefs.getString("daily_token",""))
        fun load(): CredentialStore = CredentialStore(home,prefs) { _,_ -> key }.apply { this.load() }
        assertEquals("original-value",load().get("daily_token",""))
        assertFalse(prefs.contains("daily_token"))
        assertFalse(home.listFiles()!!.single().readBytes().decodeToString().contains("original-value"))
        assertEquals("original-value",load().get("daily_token",""))
    }
    @Test fun logoutAndTamper() = runBlocking {
        val prefs = prefs()
        val home = temp.newFolder()
        val key = javax.crypto.KeyGenerator.getInstance("AES").generateKey()
        fun load(): CredentialStore = CredentialStore(home,prefs) { _,_ -> key }.apply { this.load() }
        val store = load()
        val queue = mutableListOf<suspend ()->Unit>()
        val name = "opensubtitles_password"
        store.save(name,"private"){ queue.add(it) }
        queue.last()()
        val f = home.listFiles()!!.single()
        val data = f.readBytes()
        data[data.lastIndex] = (data.last().toInt() xor 1).toByte()
        f.writeBytes(data)
        val broken = load()
        assertEquals("",broken.get(name,""))
        assertNotNull(broken.notice.value)
        store.save(name,""){queue.add(it)}
        queue.last()()
        assertFalse(f.exists())
    }

    @Test fun fallbackOnlyWaitsForPendingArt() {
        assertTrue(com.pova.ui.screens.holdFallback(true,true,false,null))
        assertFalse(com.pova.ui.screens.holdFallback(false,true,false,null))
        assertFalse(com.pova.ui.screens.holdFallback(true,false,false,null))
        assertFalse(com.pova.ui.screens.holdFallback(true,true,true,null))
        assertFalse(com.pova.ui.screens.holdFallback(true,true,false,TitleArt("ready")))
        assertFalse(com.pova.ui.screens.holdFallback(true,true,false,TitleArt()))
    }

    @Test fun explicitAdvisoriesOnly() {
        val data = JSONObject("""{"genres":["Action"],"parentsGuide":{"Violence":"Moderate","Nudity":"None"},"contentWarnings":["Language","Violence","Unknown"]}""")
        assertEquals(listOf("Language","Violence"),advisoryTags(data))
        assertTrue(advisoryTags(JSONObject("""{"genres":["Violence"]}""")).isEmpty())
        assertEquals(listOf("RATED PG"), advisoryLines("PG",emptyList(),false))
        for (type in listOf("movie","series")) {
            val item = film.copy(type=type, certification="PG",advisories=advisoryTags(data))
            val rows = com.pova.ui.screens.detailRows(item,null,TitleFacts(),"",0,0)
            val i = rows.indexOfFirst { it.label == "Age rating" }
            assertTrue(i >= 0)
            assertEquals("Advisory",rows[i+1].label)
            assertEquals("Language, Violence",rows[i+1].value)
            assertTrue(com.pova.ui.screens.detailRows(item.copy(advisories=emptyList()),null,TitleFacts(),"",0,0).none { it.label=="Advisory" })
        }
    }
    @Test fun healthLegendThresholds() {
        val labels = com.pova.ui.screens.healthLegend.map { it.first }
        assertEquals(6,labels.map { com.pova.ui.screens.healthTint(it) }.distinct().size)
        for ((ms,expected) in listOf(999L to "Fast",1000L to "Good",2999L to "Good",3000L to "Slow")) {
            assertTrue(healthSummary(listOf(HealthSample(ms,true,"test"))).startsWith(expected))
        }
        assertTrue(healthSummary(listOf(HealthSample(1,false,"test"))).startsWith("Failing"))
    }
}
