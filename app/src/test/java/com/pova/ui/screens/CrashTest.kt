package com.pova.ui.screens

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.pova.ui.data.AddonCatalog
import com.pova.ui.data.CatalogItem
import com.pova.ui.data.CatalogRow
import com.pova.ui.data.EpisodeItem
import com.pova.ui.data.FullMeta
import com.pova.ui.data.InstalledAddon
import com.pova.ui.data.PovaStorage
import com.pova.ui.data.db.PovaDatabase
import com.pova.ui.model.PovaAppState
import com.pova.ui.model.RowStyle
import com.pova.ui.model.rememberPovaAppState
import com.pova.ui.theme.PovaLook
import com.pova.ui.theme.PovaTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Add-ons send what they like. A list with the same thing twice once closed the app, so here every page gets one. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = "w390dp-h1400dp-xhdpi")
class CrashTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun film(id: String, title: String = "Film $id", addon: String = "https://addon.test", type: String = "movie") = CatalogItem(
        id = id, type = type, title = title, posterUrl = null, backgroundUrl = null, description = "", year = "2024", rating = "7.1", genres = listOf("Drama"), addonName = "Test", addonBaseUrl = addon,
    )

    private fun open(prepare: (PovaAppState) -> Unit, isNew: Boolean = false, page: @Composable (PovaAppState) -> Unit) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val storage = PovaStorage(context, Room.inMemoryDatabaseBuilder(context, PovaDatabase::class.java).build(), CoroutineScope(Dispatchers.IO))
        runBlocking { storage.hydrate() }
        if (!isNew) storage.saveAddons(listOf(InstalledAddon("a", "Test", "", "https://addon.test/manifest.json", "https://addon.test", "1", listOf("movie"), listOf("catalog"), listOf(AddonCatalog("movie", "top", "Top")))))
        rule.mainClock.autoAdvance = false
        lateinit var state: PovaAppState
        rule.setContent {
            PovaTheme(Color(0xFF48B861), PovaLook.ARTWORK, null) {
                state = rememberPovaAppState(storage)
                remember { prepare(state); true }
                page(state)
            }
        }
        repeat(30) { shadowOf(Looper.getMainLooper()).idle(); rule.mainClock.advanceTimeBy(50) }
    }

    private fun home(style: RowStyle) = open({
        it.isOffline = true; it.showHero = false; it.isLoadingHome = false; it.rowStyle = style
        it.catalog.catalogRows.add(CatalogRow("a:movie:top", "Top", listOf(film("tt1"), film("tt2"), film("tt1"))))
        it.library.continueWatching.addAll(listOf(film("tt5"), film("tt5")))
    }) { HomeScreen(it) }
    @Test fun homeWithAFilmTwiceInTheMiddleRow() = home(RowStyle.entries[0])
    @Test fun homeWithAFilmTwiceInCards() = home(RowStyle.entries[1])

    @Test fun libraryWithAFilmTwice() = open({ it.library.savedItems.addAll(listOf(film("tt9"), film("tt1"), film("tt2"), film("tt1"))) }) { LibraryScreen(it) }

    /** Two add-ons know the same film by the same number, but call it something else. */
    @Test fun searchWithOneFilmUnderTwoNames() = open({
        it.isLoadingHome = false
        it.catalog.catalogRows.add(CatalogRow("a:movie:top", "Top", listOf(film("tt1", "Amelie"), film("tt2"))))
        it.catalog.catalogRows.add(CatalogRow("b:movie:top", "Other", listOf(film("tt1", "Le Fabuleux Destin", "https://other.test"))))
    }) { SearchScreen(it) }

    @Test fun seriesWithAnEpisodeTwice() {
        val show = film("tt7", "Show", type = "series")
        fun episode(n: Int) = EpisodeItem("tt7:1:$n", "Part $n", 1, n, thumbnail = null, overview = "", released = "")
        open({
            it.isOffline = true
            it.detailsMeta = FullMeta(show, emptyList(), listOf(episode(1), episode(2), episode(1)))
        }) { state ->
            ContentDetailsScreen(show, state)
            androidx.compose.runtime.LaunchedEffect(Unit) {
                kotlinx.coroutines.delay(300)
                state.detailsMeta = FullMeta(show, emptyList(), listOf(episode(1), episode(2), episode(1)))
                state.details.isLoadingDetails = false
            }
        }
    }

    @Test fun twoNamesStayOneResultWithBothAddons() {
        rule.setContent { }
        val merged = com.pova.ui.data.mergeTitles(listOf(film("tt1", "Amelie"), film("tt1", "Le Fabuleux Destin", "https://other.test"), film("tt2")))
        org.junit.Assert.assertEquals(listOf("tt1", "tt2"), merged.map { it.id })
        org.junit.Assert.assertEquals("https://other.test", merged[0].alternatives.single().addonBaseUrl)
    }

    /** What is kept of a film leaves room for the pictures, on a small phone and on a large one. */
    @Test fun theFilmLeavesRoomInMemory() {
        rule.setContent { }
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = shadowOf(context.getSystemService(android.app.ActivityManager::class.java))
        listOf(96 to 24, 192 to 48, 256 to 64, 512 to 128, 1024 to 128).forEach { (heap, film) ->
            manager.setMemoryClass(heap)
            org.junit.Assert.assertEquals(film, com.pova.ui.player.bufferBytes(context) / 1024 / 1024)
        }
    }

    /** Television goes on without us, whether a playlist or an add-on brought it. A film before it stays. */
    @Test fun channelsAreNothingToContinue() = open({
        val library = it.library
        library.updateContinueWatching(film("tt1"), null, null, 60_000, 600_000)
        listOf("tv", "channel", "live").forEach { type -> library.updateContinueWatching(film("c-$type", type = type), null, null, 60_000, 600_000) }
        org.junit.Assert.assertEquals(listOf("tt1"), library.continueWatching.map { it.id })
        // What an older version kept, or the account of somebody who still has one.
        library.replace(it.activeProfile.id, com.pova.ui.data.OwnLibrary(progress = listOf(film("c1", type = "tv"), film("tt2"))))
        org.junit.Assert.assertEquals(listOf("tt2"), library.continueWatching.map { it.id })
        it.storage.saveCatalogItems("cw_items", listOf(film("c1", type = "tv"), film("tt3")))
        library.reload()
        org.junit.Assert.assertEquals(listOf("tt3"), library.continueWatching.map { it.id })
    }) { }

    @Test fun newPeopleStartWithMidnightAndKeepIt() = open({
        org.junit.Assert.assertEquals(PovaLook.MIDNIGHT, it.look)
        it.storage.saveAddons(listOf(InstalledAddon("a", "Test", "", "https://addon.test/manifest.json", "https://addon.test", "1", listOf("movie"), listOf("catalog"), emptyList())))
        it.settings.reload()
        org.junit.Assert.assertEquals(PovaLook.MIDNIGHT, it.look)
    }, isNew = true) { }
    @Test fun othersKeepArtwork() = open({ org.junit.Assert.assertEquals(PovaLook.ARTWORK, it.look) }) { }

    /** Switched off, Live TV leaves the menu, its playlists stay, and the choice is remembered. */
    @Test fun liveTvCanBeSwitchedOff() = open({
        val mine = listOf(com.pova.ui.data.Playlist(id = "p", name = "Mine", url = "https://list.test", channels = 3, groups = 1))
        it.live.javaClass.getDeclaredMethod("setPlaylists", List::class.java).apply { isAccessible = true }.invoke(it.live, mine)
        org.junit.Assert.assertTrue(it.hasLive)
        it.showLiveTv = false
        it.persistPrefs()
        org.junit.Assert.assertFalse(it.hasLive)
        it.settings.reload()
        org.junit.Assert.assertFalse(it.showLiveTv)
        org.junit.Assert.assertEquals(1, it.live.playlists.size)
    }) { }
}
