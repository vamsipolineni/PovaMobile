package com.pova.ui.data

import android.app.Application
import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.pova.ui.data.db.PovaDatabase
import com.pova.ui.model.AppSession
import com.pova.ui.model.LibraryViewModel
import com.pova.ui.model.ProfilesViewModel
import com.pova.ui.work.started
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Every profile has its own library, and nobody loses anything on the way there. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class OwnLibraryTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, PovaDatabase::class.java).allowMainThreadQueries().build()

    /** The app from its start. */
    private inner class App {
        val storage = PovaStorage(context, db, CoroutineScope(Dispatchers.IO)).also { runBlocking { it.hydrate() } }
        val session = AppSession(storage)
        val profiles = ProfilesViewModel(storage, session)
        val library = LibraryViewModel(storage, profiles, session)
        val saved get() = library.savedItems.map { it.id }
        fun watchAs(id: String) { profiles.activeProfile = profiles.profiles.first { it.id == id } }
        fun restart(): App { runBlocking { storage.flush() }; return App() }
    }

    /** As 1.0.0 leaves it: two people and one library. */
    private fun old() = PovaStorage(context, db, CoroutineScope(Dispatchers.IO)).let { storage ->
        runBlocking { storage.hydrate() }
        storage.saveProfiles(listOf("p1" to ("Asha" to 1L), "p2" to ("Ravi" to 2L)))
        storage.saveCatalogItems("saved_items", listOf(title("tt1"), title("tt2").copy(type = "series")))
        storage.saveCatalogItems("cw_items", listOf(title("tt3").copy(positionMs = 60_000, durationMs = 600_000)))
        storage.saveWatched(listOf("movie:tt4"))
        storage.saveString("own_lists", """[{"id":"l1","name":"Weekend"}]""")
        storage.saveCatalogItems("list_l1", listOf(title("tt5")))
        runBlocking { storage.flush(); storage.exportBackupJson() }
    }

    @Test fun nobodyLosesAnythingWithTheUpdate() {
        old()
        var app = App()
        for (id in listOf("p1", "p2")) {
            app.watchAs(id)
            assertEquals(id, listOf("tt1", "tt2"), app.saved)
            assertEquals(listOf("tt3"), app.library.continueWatching.map { it.id })
            assertEquals(listOf("movie:tt4"), app.library.watchedKeys.toList())
            assertEquals(listOf("tt5"), app.library.itemsOf(app.library.lists.single()).map { it.id })
        }
        // From here on they go their own ways.
        app.library.toggleSaved(title("tt1"))
        app.library.toggleWatched(title("tt9"))
        app.library.removeFromContinueWatching(title("tt3"))
        app.library.deleteList(app.library.lists.single())
        app.watchAs("p1")
        repeat(2) {
            assertEquals(listOf("tt1", "tt2"), app.saved)
            assertEquals(listOf("tt3"), app.library.continueWatching.map { it.id })
            assertEquals(listOf("tt5"), app.library.itemsOf(app.library.lists.single()).map { it.id })
            assertEquals(listOf("tt2") to listOf("movie:tt4", "movie:tt9"), app.library.of("p2").run { saved.map { it.id } to watched })
            assertTrue(app.library.of("p2").run { lists.isEmpty() && progress.isEmpty() })
            app = app.restart()
        }
    }

    @Test fun aNewProfileStartsEmpty() {
        old()
        val app = App()
        app.storage.saveString("recent_searches", "[\"dune\"]")
        assertTrue(app.profiles.save(null, "Meera", Color.Red, false))
        val meera = app.profiles.activeProfile.id
        assertEquals(OwnLibrary(), app.library.of(meera))
        assertTrue(app.library.savedItems.isEmpty() && app.library.lists.isEmpty() && app.library.viewingHistory().isEmpty())
        assertEquals("", app.storage.getString(app.storage.ownKey(PovaStorage.RECENT, meera), ""))
        app.library.updateContinueWatching(title("tt8").copy(addonBaseUrl = ""), null, null, 60_000, 600_000)
        assertEquals("the widget shows who watched last", listOf("tt8"), started(app.storage).map { it.id })
        app.library.toggleSaved(title("tt7").copy(type = "series"))
        assertEquals("alerts are for everybody", setOf("tt2", "tt7"), app.storage.savedByAnyone().filter { it.isShow }.map { it.id }.toSet())
        val next = app.restart()
        assertEquals("only the ones who were there before got a copy", listOf("tt7"), next.library.of(meera).saved.map { it.id })
    }

    @Test fun deletingTheFirstProfileLeavesTheOthersAlone() {
        old()
        var app = App()
        app.watchAs("p2")
        app.library.toggleSaved(title("tt6"))
        app.watchAs("p1")
        app.profiles.deleteProfile(app.profiles.activeProfile)
        repeat(2) {
            assertEquals("p2", app.profiles.activeProfile.id)
            assertEquals(listOf("tt6", "tt1", "tt2"), app.saved)
            assertEquals(listOf("tt5"), app.library.itemsOf(app.library.lists.single()).map { it.id })
            assertEquals(listOf("movie:tt4"), app.library.watchedKeys.toList())
            app = app.restart()
        }
        app.profiles.save(null, "Asha", Color.Red, false)
        assertTrue("nothing of a deleted profile comes back", app.library.savedItems.isEmpty())
    }

    @Test fun backupsOfBothKindsFit() = runBlocking {
        val before = old()
        val app = App()
        app.watchAs("p2")
        app.library.toggleSaved(title("tt6"))
        app.storage.flush()
        val now = app.storage.exportBackupJson()
        suspend fun restored(backup: String): App {
            context.getSharedPreferences("pova_prefs", Context.MODE_PRIVATE).edit().clear().commit()
            db.clearAllTables()
            return App().also { it.storage.importBackupJson(backup); it.profiles.reload(); it.library.reload() }
        }
        restored(now).let {
            assertEquals(listOf("tt1", "tt2"), it.saved)
            assertEquals(listOf("tt6", "tt1", "tt2"), it.library.of("p2").saved.map { it.id })
            assertEquals(listOf("tt5"), it.library.of("p2").titles.values.single().map { it.id })
        }
        restored(before).let {
            assertEquals(listOf("tt1", "tt2"), it.saved)
            assertEquals("everybody has what was for everybody", listOf("tt1", "tt2"), it.library.of("p2").saved.map { it.id })
        }
    }
}
