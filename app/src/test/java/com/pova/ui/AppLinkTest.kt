package com.pova.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.pova.ui.data.PovaStorage
import com.pova.ui.data.db.PovaDatabase
import com.pova.ui.data.db.WatchTimeEntity
import com.pova.ui.data.title
import com.pova.ui.work.widgetViews
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class AppLinkTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun linksSurviveTheTripThroughAnIntent() {
        for (link in listOf(AppLink.Search, AppLink.Downloads, AppLink.Open("series", "tt1:a/b ?&"), AppLink.Resume("movie", "kitsu:7"))) {
            assertEquals(link, AppLink.from(link.intent(context)))
        }
        assertNull(AppLink.from(Intent(Intent.ACTION_MAIN)))
        assertNull(AppLink.from(null))
    }

    private fun widget(count: Int, tall: Boolean): View {
        val items = (1..count).map { title("t$it", "Title $it").copy(positionMs = 600_000, durationMs = 2_400_000, lastEpisodeLabel = "S1 E$it") }
        return widgetViews(context, items, items.map { null }, tall).apply(context, FrameLayout(context))
    }

    @Test fun theWidgetShowsWhatFits() {
        val empty = widget(0, tall = true)
        assertEquals(View.VISIBLE, empty.findViewById<View>(R.id.widget_empty).visibility)
        assertEquals(View.GONE, empty.findViewById<View>(R.id.widget_main).visibility)
        val small = widget(3, tall = false)
        assertEquals("Title 1", small.findViewById<TextView>(R.id.widget_title).text)
        assertEquals("S1 E1 · 30m left", small.findViewById<TextView>(R.id.widget_note).text)
        assertEquals(View.GONE, small.findViewById<View>(R.id.widget_more).visibility)
        val tall = widget(2, tall = true)
        assertEquals("Title 2", tall.findViewById<TextView>(R.id.widget_title_2).text)
        assertEquals(View.GONE, tall.findViewById<View>(R.id.widget_row_3).visibility)
    }

    @Test fun watchTimeAddsUpAndTravelsInBackups() = runBlocking {
        fun storage() = PovaStorage(context, Room.inMemoryDatabaseBuilder(context, PovaDatabase::class.java).build(), CoroutineScope(Dispatchers.IO))
        val row = WatchTimeEntity("2026-12", "p1", "movie:a", "A", null, "Drama", 1_000)
        val first = storage().apply { hydrate(); addWatchTime(row); addWatchTime(row.copy(watchedMs = 500)) }
        assertEquals(1_500L, first.loadWatchTime().single().watchedMs)
        val second = storage().apply { hydrate(); importBackupJson(first.exportBackupJson()) }
        assertEquals(first.loadWatchTime(), second.loadWatchTime())
    }

    /** People who tried the previous beta keep their library. */
    @Test fun theFirstDatabaseVersionIsUpgraded() = runBlocking {
        val name = "upgrade.db"
        val file = context.getDatabasePath(name).apply { parentFile?.mkdirs(); delete() }
        val schema = org.json.JSONObject(java.io.File("schemas/com.pova.ui.data.db.PovaDatabase/1.json").readText()).getJSONObject("database")
        android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            val tables = schema.getJSONArray("entities")
            for (i in 0 until tables.length()) tables.getJSONObject(i).let {
                old.execSQL(it.getString("createSql").replace("\${TABLE_NAME}", it.getString("tableName")))
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) old.execSQL(setup.getString(i))
            old.execSQL("INSERT INTO watched VALUES ('movie:kept', 0)")
            old.version = 1
        }
        val db = Room.databaseBuilder(context, PovaDatabase::class.java, name).build()
        assertEquals("movie:kept", db.library().watched().single().titleKey)
        assertEquals(0, db.watchTime().all().size)
        db.close()
    }
}
