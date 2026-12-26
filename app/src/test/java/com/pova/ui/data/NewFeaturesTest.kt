package com.pova.ui.data

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.pova.ui.data.db.PovaDatabase
import com.pova.ui.model.AppSession
import com.pova.ui.model.LibraryViewModel
import com.pova.ui.model.ProfilesViewModel
import com.pova.ui.work.watchedDownload
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.random.Random

/** The logic behind what 1.4 added. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class NewFeaturesTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private fun storage() = PovaStorage(context, Room.inMemoryDatabaseBuilder(context, PovaDatabase::class.java).build(), CoroutineScope(Dispatchers.IO))
        .also { runBlocking { it.hydrate() } }

    private fun film(id: String, vararg genres: String, rated: String = "", rating: String = "", runtime: String = "") =
        title(id).copy(genres = genres.toList(), certification = rated, rating = rating, runtime = runtime)

    @Test fun kidsSeeOnlyWhatIsMarkedForChildren() {
        assertTrue(KidsRules.allows(film("a", rated = "PG")))
        assertTrue(KidsRules.allows(film("a", "Animation", "Family")))
        assertFalse("nothing is known", KidsRules.allows(film("a", "Animation")))
        assertFalse(KidsRules.allows(film("a", "Family", "Horror")))
        for (older in listOf("PG-13", "R", "TV-MA", "UA 16+", "15", "18", "FSK 12")) {
            assertFalse(older, KidsRules.allows(film("a", "Family", rated = older)))
            assertTrue(older, KidsRules.isRatedOlder(film("a", rated = older)))
        }
        assertTrue("a parent allowed it", KidsRules.allows(film("a", rated = "PG-13"), setOf("movie:a")))
    }

    @Test fun thePinIsHashedAndGuessingTakesTime() {
        var now = 1_000L
        val storage = storage()
        val pin = PinLock(storage) { now }
        assertFalse(pin.isSet)
        pin.set("4821")
        assertTrue(pin.opens("4821"))
        assertFalse(PinLock.secrets.any { "4821" in storage.getString(it, "") })
        assertFalse(runBlocking { storage.exportBackupJson() }.contains("kids_pin"))
        repeat(5) { assertFalse(pin.opens("0000")) }
        assertFalse("has to wait", pin.opens("4821"))
        now += 31_000
        assertTrue(pin.opens("4821"))
        assertTrue(PinLock.isPin("0123") && !PinLock.isPin("123") && !PinLock.isPin("12a4"))
    }

    @Test fun readsRuntimes() {
        assertEquals(listOf(105, 105, 105, 120, null, null), listOf("1h 45m", "105 min", "105", "2h", "", "soon").map(::runtimeMinutes))
    }

    @Test fun moodsKeepOutWhatSpoilsThem() {
        assertTrue(Mood.LAUGH.fits(film("a", "Comedy", "Drama")))
        assertFalse(Mood.LAUGH.fits(film("a", "Comedy", "Horror")))
        assertFalse(Mood.LAUGH.fits(film("a")))
    }

    @Test fun picksNothingThatWasSeenAndSaysWhy() {
        val seen = film("seen", "Drama")
        val all = listOf(seen, film("skip"), film("saved"), film("new", rating = "8.1"))
        repeat(40) {
            val pick = pickOne(all, listOf(all[2]), listOf(seen), emptySet(), setOf("movie:skip"), Random(it))!!
            assertTrue(pick.item.id in setOf("saved", "new"))
            assertEquals(if (pick.item.id == "saved") "You saved this one" else "Rated 8.1 by viewers", pick.reason)
        }
        assertNull(pickOne(listOf(seen), emptyList(), emptyList(), setOf("movie:seen")))
    }

    /** Some add-ons send titles without a name that can be seen, or without a picture. */
    @Test fun aPickHasANameAndAPicture() {
        val good = film("good").copy(posterUrl = "https://p.test/a.jpg")
        val nameless = film("none").copy(title = "\u200b ", posterUrl = "https://p.test/b.jpg")
        repeat(20) { assertEquals("good", pickOne(listOf(nameless, film("bare").copy(posterUrl = null, backgroundUrl = null), good), emptyList(), emptyList(), emptySet(), random = Random(it))?.item?.id) }
    }

    /** Many add-ons call their films "other". Channels and podcasts are still nothing for tonight. */
    @Test fun aFilmCalledOtherCanBePicked() {
        val other = film("king").copy(type = "other")
        assertEquals("king", pickOne(listOf(other, film("n").copy(type = "tv"), film("p").copy(type = "podcast")), emptyList(), emptyList(), emptySet())?.item?.id)
    }

    private fun episode(n: Int, day: String, season: Int = 1) =
        EpisodeItem("tt5:$season:$n", "E$n", season, n, thumbnail = null, overview = "", released = day)

    @Test fun theCalendarStartsTodayAndSurvivesARestart() = runBlocking {
        val show = title("tt5", "Show").copy(type = "series")
        val found = comingUp(show, listOf(episode(3, "2026-05-08"), episode(1, "2026-04-30"), episode(2, "2026-05-01"), episode(9, "2026-05-02", 0)), "2026-05-01")
        assertEquals(listOf(2, 3), found.map { it.episode })
        assertEquals(found, decodeUpcoming(encodeUpcoming(found)))
        assertEquals(emptyList<ComingUp>(), decodeUpcoming("broken"))
        val result = loadUpcoming(listOf(show, show.copy(id = "bad"))) { if (it.id == "bad") error("no answer") else listOf(episode(1, "2999-01-01")) }
        assertEquals(1 to 1, result.episodes.size to result.failed)
    }

    private fun library(storage: PovaStorage) = AppSession(storage).let { LibraryViewModel(storage, ProfilesViewModel(storage, it), it) }

    @Test fun ownListsAreSavedAndPartOfABackup() {
        val storage = storage()
        val library = library(storage)
        val weekend = library.createList("  Weekend ")!!
        assertEquals("Weekend", weekend.name)
        assertNull("the name is taken", library.createList("weekend"))
        library.toggleInList(weekend, title("m1"))
        library.toggleInList(weekend, title("m2"))
        library.toggleInList(weekend, title("m1"))

        val other = storage()
        runBlocking { other.importBackupJson(storage.exportBackupJson()) }
        val restored = library(other)
        assertEquals(listOf("m2"), restored.itemsOf(restored.lists.single()).map { it.id })
        restored.deleteList(restored.lists.single())
        assertTrue(library(other).lists.isEmpty())
    }

    @Test fun onlyWatchedEpisodesMakeRoom() {
        val show = title("tt5", "Show").copy(type = "series", genres = listOf("Drama"), certification = "TV-14")
        val about = DownloadAbout(show, "tt5:1:1", "S1E1", SourceTaste("Vault", "Vault 4K", SourceQuality.UHD))
        val back = DownloadAbout.of(about.toJson())!!
        assertEquals(about.copy(item = back.item), back)
        assertEquals(listOf(show.id, show.type, show.title, show.certification), back.item.run { listOf(id, type, title, certification) })
        assertNull(DownloadAbout.of(""))
        fun task(status: FastDownloadStatus, about: DownloadAbout?) =
            FastDownloadTask("t", "T", "Vault", "p1", "https://x", emptyMap(), "/f", status, about = about)
        val done = task(FastDownloadStatus.COMPLETED, about)
        assertEquals(done, watchedDownload(listOf(done), "p1", "tt5:1:1"))
        assertNull(watchedDownload(listOf(done), "p2", "tt5:1:1"))
        assertNull(watchedDownload(listOf(task(FastDownloadStatus.PAUSED, about)), "p1", "tt5:1:1"))
        val film = DownloadAbout(title("m1"), "m1", "M", null)
        assertNull("films stay", watchedDownload(listOf(task(FastDownloadStatus.COMPLETED, film)), "p1", "m1"))
    }

    @Test fun livePlaylistsAreNotFiles() {
        fun ext(url: String, name: String = "HD") = downloadExtension(StreamSource(name, "", url, "A"))
        assertEquals(listOf("mkv", "mp4", null, null, null), listOf(ext("https://x/a.MKV?t=1"), ext("https://x/play"), ext("https://x/a.m3u8"), ext("https://x/a", "HLS"), ext("magnet:?x")))
    }

    /** Someone updating from 1.3 has a database without downloads.about. */
    @Test fun theDatabaseOf13IsUpdated() = runBlocking {
        val file = context.getDatabasePath("old.db").apply { parentFile!!.mkdirs() }
        val schema = JSONObject(File("schemas/com.pova.ui.data.db.PovaDatabase/2.json").readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val tables = schema.getJSONArray("entities")
            for (i in 0 until tables.length()) {
                val table = tables.getJSONObject(i)
                fun sql(o: JSONObject) = o.getString("createSql").replace("\${TABLE_NAME}", table.getString("tableName"))
                db.execSQL(sql(table))
                table.optJSONArray("indices")?.let { for (n in 0 until it.length()) db.execSQL(sql(it.getJSONObject(n))) }
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            db.version = 2
        }
        val db = Room.databaseBuilder(context, PovaDatabase::class.java, "old.db").allowMainThreadQueries().build()
        db.openHelper.writableDatabase.query("SELECT about FROM downloads").use { assertEquals(0, it.count) }
        assertEquals(3, db.openHelper.readableDatabase.version)
        db.close()
    }

    @Test fun aProfileKeepsItsPictureAndItsPhoto() = runBlocking {
        val storage = storage()
        fun people() = com.pova.ui.model.ProfilesViewModel(storage, com.pova.ui.model.AppSession(storage))
        val people = people()
        val red = androidx.compose.ui.graphics.Color.Red
        assertTrue(people.save(people.profiles[0], "Asha", red, false, "fox"))
        assertEquals("fox", people().profiles[0].picture)

        val id = people.profiles[0].id
        val file = com.pova.ui.components.ProfilePhoto.file(storage.photoFolder, id)
        val photo = android.graphics.Bitmap.createBitmap(8, 8, android.graphics.Bitmap.Config.ARGB_8888)
        assertTrue(people.save(people.profiles[0], "Asha", red, false, com.pova.ui.components.ProfilePhoto.mark(), photo))
        assertTrue(file.exists())
        assertTrue(com.pova.ui.components.ProfilePhoto.isPhoto(people().profiles[0].picture))
        assertTrue("the photo is not in the backup file", !storage.exportBackupJson().contains("jpg"))

        assertTrue(people.save(people.profiles[0], "Asha", red, false, ""))
        assertTrue("a photo nobody uses is deleted", !file.exists())
        assertTrue("a name from a backup cannot lead elsewhere", com.pova.ui.components.ProfilePhoto.file(storage.photoFolder, "../../x").parentFile == storage.photoFolder)
    }
}
