package com.pova.ui.data

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.pova.ui.data.db.PovaDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class PovaStorageTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val prefs = context.getSharedPreferences("pova_prefs", Context.MODE_PRIVATE)
    private fun database() = Room.inMemoryDatabaseBuilder(context, PovaDatabase::class.java).build()
    private fun storage(db: PovaDatabase) = PovaStorage(context, db, CoroutineScope(Dispatchers.IO))

    private val addon = InstalledAddon(
        "a", "Add-on", "", "https://a/manifest.json", "https://a", "1", listOf("movie"), listOf("catalog"),
        listOf(AddonCatalog("movie", "top", "Top", defaultGenre = "Drama")), disabledCatalogKeys = setOf("movie:x"),
    )

    /** An update from 1.2 must not lose anybody's library. */
    @Test fun listsFromOlderVersionsMoveToTheDatabase() = runBlocking {
        prefs.edit()
            .putString("saved_items", """[{"id":"tt1","type":"movie","title":"One","genres":["Drama"],"positionMs":5}]""")
            .putString("cw_items", """[{"id":"tt2","type":"series","title":"Two","positionMs":60000,"durationMs":90000,"lastEpisodeId":"tt2:1:1"}]""")
            .putString("premiere_history_p1", """[{"id":"tt3","type":"movie","title":"Three"}]""")
            .putString("watched_keys", "movie:tt9,series:tt8")
            .putString("addons_json", """[{"id":"a","name":"Add-on","manifestUrl":"https://a/manifest.json","baseUrl":"https://a","enabled":false}]""")
            .putString("theme_mode", "CHARCOAL").commit()
        val db = database()
        storage(db).hydrate()
        // A second start reads the database, not the preferences.
        val storage = storage(db).apply { hydrate() }
        assertEquals("One", storage.loadCatalogItems("saved_items").single().title)
        assertEquals(60_000L, storage.loadCatalogItems("cw_items").single().positionMs)
        assertEquals("tt2:1:1", storage.loadCatalogItems("cw_items").single().lastEpisodeId)
        assertEquals("tt3", storage.loadCatalogItems("premiere_history_p1").single().id)
        assertEquals(listOf("movie:tt9", "series:tt8"), storage.loadWatched())
        assertFalse(storage.loadAddons().single().enabled)
        assertFalse(prefs.contains("saved_items"))
        assertEquals("CHARCOAL", storage.getString("theme_mode", ""))
    }

    @Test fun aBackupRestoresTheLibraryElsewhere() = runBlocking {
        val first = storage(database()).apply { hydrate() }
        first.saveCatalogItems("saved_items", listOf(title("m1"), title("m2")))
        first.saveAddons(listOf(addon))
        first.saveWatched(listOf("movie:m1"))
        first.saveString("daily_token", "secret")
        val backup = first.exportBackupJson()
        assertFalse(backup.contains("secret"))

        val second = storage(database()).apply { hydrate(); saveCatalogItems("saved_items", listOf(title("old"))) }
        assertTrue(second.importBackupJson(backup) > 0)
        assertEquals(listOf("m1", "m2"), second.loadCatalogItems("saved_items").map { it.id })
        assertEquals(addon, second.loadAddons().single())
        assertEquals(listOf("movie:m1"), second.loadWatched())
    }

    @Test fun homeRowsSurviveARestartUntilTheAddonIsRemoved() = runBlocking {
        val db = database()
        storage(db).apply { hydrate(); saveCachedRow("https://a", CatalogRow("a:movie:top", "Top", listOf(title("m1")))); flush() }
        val next = storage(db).apply { hydrate() }
        assertEquals("Top", next.loadCachedRows()["https://a" to "a:movie:top"]?.title)
        next.pruneCachedRows(emptySet())
        next.flush()
        assertTrue(next.loadCachedRows().isEmpty())
    }

    @Test fun brokenBackupCannotPartiallyRestore() = runBlocking {
        val db = database()
        try {
            val store = storage(db)
            store.saveString("sample", "before")
            val bad = """{"app":"pova","prefs":{"sample":{"type":"string","value":"after"},"saved_items":{"type":"string","value":"invalid"}}}"""
            assertTrue(runCatching { store.importBackupJson(bad) }.isFailure)
            assertEquals("before",store.getString("sample",""))
        } finally { db.close() }
    }

    @Test fun seriesChoicesSurviveRestartAndReset() {
        val db = database()
        try {
            val store = storage(db)
            val key = "seriesChoice:1:p:show"
            fun load() = com.pova.ui.player.SeriesChoices(store,key)
            load().save("text",com.pova.ui.player.TrackChoice("off"))
            load().delay(-450)
            assertEquals(-450,load().delay)
            assertEquals("off",load().text?.origin)
            load().reset()
            assertEquals(0,load().delay)
            assertEquals(null,load().text)
        } finally { db.close() }
    }
}
