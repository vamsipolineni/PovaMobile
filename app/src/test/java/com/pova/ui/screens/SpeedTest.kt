package com.pova.ui.screens

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.pova.ui.data.CatalogItem
import com.pova.ui.data.CatalogRow
import com.pova.ui.data.PovaStorage
import com.pova.ui.data.db.PovaDatabase
import com.pova.ui.model.HeroStyle
import com.pova.ui.model.PovaAppState
import com.pova.ui.model.rememberPovaAppState
import com.pova.ui.theme.LocalPovaColors
import com.pova.ui.theme.PovaLook
import com.pova.ui.theme.PovaTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertTrue
import androidx.room.Room
import com.pova.ui.data.AddonCatalog
import com.pova.ui.data.InstalledAddon
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Keeps Home quiet: work that never ends warms the phone and empties the battery. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class SpeedTest {
    @org.junit.Before fun inPlace() { com.pova.ui.data.Work.heavy = kotlinx.coroutines.Dispatchers.Default }
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private lateinit var state: PovaAppState
    private var seed by mutableStateOf(Color(0xFF48B861))
    private var composed = 0
    private var drawn = 0

    @Composable
    private fun ReadsColours() {
        val accent = LocalPovaColors.current.accent
        SideEffect { if (accent != Color.Unspecified) composed++ }
    }

    private fun home(style: HeroStyle) {
        val storage = storage()
        rule.mainClock.autoAdvance = false
        rule.setContent {
            PovaTheme(seed, PovaLook.ARTWORK, null) {
                state = rememberPovaAppState(storage)
                remember {
                    state.isOffline = true
                    state.heroStyle = style
                    state.catalog.heroItems.addAll((1..5).map { film("f$it") })
                    state.catalog.catalogRows.add(CatalogRow("a:movie:top", "Top", (1..8).map { film("r$it") }))
                    state.library.continueWatching.add(film("f1").copy(positionMs = 900_000, durationMs = 5_000_000))
                    true
                }
                ReadsColours()
                HomeScreen(state)
            }
        }
        frames(120)
        assertTrue("the hero is there", rule.onAllNodes(hasText("Resume")).fetchSemanticsNodes().isNotEmpty())
    }

    private fun frames(count: Int) = repeat(count) {
        rule.mainClock.advanceTimeByFrame()
        Snapshot.sendApplyNotifications()
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** Whatever moves writes its new place before each frame, so frames without a change are not drawn on a phone. */
    private fun quiet(style: HeroStyle) {
        home(style)
        var changed = false
        val watcher = Snapshot.registerApplyObserver { states, _ -> if (states.isNotEmpty()) changed = true }
        repeat(125) {
            changed = false
            frames(1)
            if (changed) drawn++
        }
        watcher.dispose()
        println("SPEED ${style.name}: $drawn of 125 frames changed in two seconds of rest")
        // The dot of the film shown fills in steps, one in a second. More of them cost battery.
        assertTrue("$style changed in $drawn of 125 frames while nothing happened", drawn in 1..5)
    }
    @Test fun fullRests() = quiet(HeroStyle.FULL)
    @Test fun topDeckRests() = quiet(HeroStyle.TOP_DECK)

    @Test fun aNewColourIsComposedOnce() {
        home(HeroStyle.FULL)
        composed = 0
        rule.runOnUiThread { seed = Color(0xFF3B82F6) }
        frames(40)
        println("SPEED colours: composed $composed times for one new colour")
        assertTrue("composed $composed times", composed in 1..2)
    }

    private fun storage(): PovaStorage {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, PovaDatabase::class.java).build()
        val storage = PovaStorage(context, db, CoroutineScope(Dispatchers.IO))
        runBlocking { storage.hydrate() }
        storage.saveAddons(
            listOf(
                InstalledAddon(
                    "a", "Test", "", "https://addon.test/manifest.json", "https://addon.test", "1", listOf("movie"),
                    listOf("catalog"), listOf(AddonCatalog("movie", "top", "Top")),
                ),
            ),
        )
        return storage
    }
    private fun film(id: String) = CatalogItem(
        id = id, type = "movie", title = "Film $id", posterUrl = null, backgroundUrl = null, description = "", year = "2024", rating = "7.1",
        genres = listOf("Drama"), addonName = "Test", addonBaseUrl = "https://addon.test",
    )

    /** Twenty rows of a hundred titles, as somebody with a few add-ons has them. */
    private fun manyRows() = List(20) { r ->
        CatalogRow("a:movie:$r", "Row $r", List(100) { i ->
            film("tt${r * 1000 + i}").copy(
                title = "The Long Story of Number ${r * 1000 + i} (2024) 1080p", genres = listOf("Drama", "Crime").take(1 + i % 2),
                description = "A quiet lighthouse keeper finds a letter that changes everything about the harbour and its people, number $i.",
                posterUrl = "https://x.test/$r/$i.jpg",
            )
        })
    }

    private fun <T> timed(name: String, block: () -> T): T {
        val start = System.nanoTime()
        return block().also { println("SPEED $name: ${(System.nanoTime() - start) / 1_000_000} ms") }
    }

    /** The time each drawn frame takes on the drawing thread, the longest first. */
    private fun frameTimes(count: Int, before: (Int) -> Unit = {}) = List(count) { i ->
        val start = System.nanoTime()
        rule.runOnUiThread { before(i) }
        frames(1)
        (System.nanoTime() - start) / 1_000_000
    }.sortedDescending()

    /** One second and a half of frames, with the clock of the phone and the network running along. Milliseconds of work on the drawing thread for each. */
    private fun watched(count: Int = 90, before: (Int) -> Unit = {}) = List(count) { i ->
        val start = System.nanoTime()
        rule.runOnUiThread { before(i) }
        rule.mainClock.advanceTimeByFrame()
        Snapshot.sendApplyNotifications()
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(16))
        val took = (System.nanoTime() - start) / 1e6
        Thread.sleep((16 - took).toLong().coerceAtLeast(1))
        took
    }

    /** Home stays ready below an open film, but it must not turn, show or answer to a finger there. */
    @Test fun homeSleepsBelowAnOpenFilm() {
        val storage = storage()
        rule.mainClock.autoAdvance = false
        rule.setContent {
            PovaTheme(seed, PovaLook.ARTWORK, null) {
                state = rememberPovaAppState(storage)
                remember {
                    state.isOffline = true
                    state.heroStyle = HeroStyle.FULL
                    state.catalog.heroItems.addAll((1..5).map { film("f$it") })
                    state.catalog.catalogRows.add(CatalogRow("a:movie:top", "Top", (1..8).map { film("r$it") }))
                    true
                }
                Stage(state, state.selectedDetails?.let { "details:${it.type}:${it.id}" } ?: "tab:${state.currentTab.name}")
            }
        }
        fun tapHero() = listOf(android.view.MotionEvent.ACTION_DOWN, android.view.MotionEvent.ACTION_UP).forEach { what ->
            rule.runOnUiThread {
                val now = android.os.SystemClock.uptimeMillis()
                rule.activity.window.decorView.dispatchTouchEvent(android.view.MotionEvent.obtain(now, now, what, 640f, 300f, 0))
            }
            watched(3)
        }
        watched(60)
        rule.runOnUiThread { state.openDetails(film("other")) }
        watched(60)
        val at = state.heroIndex
        repeat(9) { shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1)); frames(2) }
        org.junit.Assert.assertEquals("Home turned below the film", at, state.heroIndex)
        tapHero()
        org.junit.Assert.assertEquals("The finger went through the film", "other", state.selectedDetails?.id)
        rule.runOnUiThread { state.selectedDetails = null }
        watched(60)
        tapHero()
        org.junit.Assert.assertEquals("Home answers again", state.catalog.heroItems[at].id, state.selectedDetails?.id)
        // Away to another tab and back.
        rule.runOnUiThread { state.selectedDetails = null; state.currentTab = com.pova.ui.model.MainTab.LIBRARY }
        watched(40)
        assertTrue(rule.onAllNodes(hasText("Library")).fetchSemanticsNodes().isNotEmpty())
        rule.runOnUiThread { state.currentTab = com.pova.ui.model.MainTab.HOME }
        watched(40)
        tapHero()
        assertTrue("Home answers after a tab", state.selectedDetails != null)
    }

    /** Pulls the large film to the left, a step each frame. */
    private var down = 0L
    private fun finger(i: Int) {
        if (i > 12) return
        val now = android.os.SystemClock.uptimeMillis()
        if (i == 0) down = now
        val what = when (i) { 0 -> android.view.MotionEvent.ACTION_DOWN; 12 -> android.view.MotionEvent.ACTION_UP; else -> android.view.MotionEvent.ACTION_MOVE }
        val event = android.view.MotionEvent.obtain(down, now, what, 640f - minOf(i, 11) * 40f, 400f, 0)
        rule.activity.window.decorView.dispatchTouchEvent(event)
        event.recycle()
    }

    /** What people do all day, with everything from TMDB and MDBList on Home and the page of the film filled by an add-on over the network. */
    @Test fun everydayMoves() {
        val server = okhttp3.mockwebserver.MockWebServer()
        val cast = (1..20).joinToString(",") { """{"name":"Actor $it","character":"Part $it"}""" }
        server.dispatcher = object : okhttp3.mockwebserver.Dispatcher() {
            override fun dispatch(request: okhttp3.mockwebserver.RecordedRequest) = okhttp3.mockwebserver.MockResponse().setBodyDelay(120, java.util.concurrent.TimeUnit.MILLISECONDS)
                .setBody("""{"meta":{"id":"tt1","type":"movie","name":"Film","description":"A long story about a harbour and the people who live there.","releaseInfo":"2024","runtime":"112 min","imdbRating":"7.4","genres":["Drama","Crime"],"cast":["Ann","Bo","Cy","Di","Ed"],"app_extras":{"cast":[$cast]}}}""")
        }
        server.start()
        val base = server.url("/").toString().removeSuffix("/")
        val storage = storage()
        storage.saveAddons(listOf(InstalledAddon("a", "Test", "", "$base/manifest.json", base, "1", listOf("movie"), listOf("catalog", "meta"), listOf(AddonCatalog("movie", "top", "Top")))))
        storage.saveString("daily_token", "t")
        storage.saveString("daily_date", java.time.LocalDate.now().toString())
        storage.saveCatalogItems("daily_movies", List(10) { film("tt9$it").copy(title = "Daily film $it") })
        rule.mainClock.autoAdvance = false
        rule.setContent {
            PovaTheme(seed, PovaLook.ARTWORK, null) {
                state = rememberPovaAppState(storage)
                remember {
                    state.settings.homeRowOrder.addAll(listOf("gilded_chart", "premiere_mosaic"))
                    state.heroStyle = HeroStyle.FULL
                    state.catalog.heroItems.addAll((1..8).map { film("f$it") })
                    state.catalog.catalogRows.addAll(manyRows().map { row -> row.copy(items = row.items.map { it.copy(addonBaseUrl = base) }) })
                    state.library.watchedKeys.add("movie:tt3")
                    true
                }
                Stage(state, state.selectedDetails?.let { "details:${it.type}:${it.id}" } ?: "tab:HOME") //NEW
            }
        }
        watched(60)
        val seen = linkedMapOf<String, MutableList<List<Double>>>()
        val firstFilm = state.heroIndex
        watched(60) { finger(it) }
        assertTrue("The finger did not turn the hero", state.heroIndex != firstFilm)
        repeat(9) { round ->
            val item = state.catalogRows[1].items[round]
            fun note(name: String, times: List<Double>) { if (round >= 4) seen.getOrPut(name) { mutableListOf() } += times }
            note("swipe the hero", watched(60) { i -> finger(i) })
            note("next by itself", watched(60) { i -> if (i == 0) state.heroIndex = (state.heroIndex + 1) % 8 })
            note("scroll Home", watched(60) { state.homeListState.dispatchRawDelta(38f) })
            note("scroll back", watched(60) { state.homeListState.dispatchRawDelta(-38f) })
            note("open a film", watched { i ->
                if (i == 0) state.openDetails(item)
                if (i == 60) state.details.extras = com.pova.ui.data.TitleExtras(similar = state.catalogRows[2].items.take(20)) //NEW
            })
            note("back to Home", watched(50) { i -> if (i == 0) state.selectedDetails = null })
        }
        server.shutdown()
        fun middle(values: List<Double>) = values.sorted()[values.size / 2]
        seen.forEach { (name, rounds) ->
            println("SPEED %-15s longest frame %5.1f ms, second %5.1f ms, frames over 8 ms: %4.1f, all together %5.0f ms".format(java.util.Locale.US, name,
                middle(rounds.map { it.max() }), middle(rounds.map { it.sortedDescending()[1] }), rounds.map { r -> r.count { it > 8 } }.average(), middle(rounds.map { it.sum() })))
        }
    }

    /** With TMDB on, Home has the Daily Top 10 and gets better pictures and facts for each large film while you look at it. */
    @Test fun homeWithTmdb() {
        val storage = storage()
        storage.saveString("daily_token", "t")
        storage.saveString("daily_date", java.time.LocalDate.now().toString())
        storage.saveCatalogItems("daily_movies", List(10) { film("tt9$it").copy(title = "Daily film $it") })
        storage.saveCatalogItems("premiere_history_" + "p", listOf(film("tt5")))
        rule.mainClock.autoAdvance = false
        var show by mutableStateOf(false)
        rule.setContent {
            PovaTheme(seed, PovaLook.ARTWORK, null) {
                state = rememberPovaAppState(storage)
                remember {
                    state.isOffline = true
                    state.settings.homeRowOrder.addAll(listOf("gilded_chart", "premiere_mosaic"))
                    state.showHero = false
                    state.heroStyle = HeroStyle.FULL
                    state.catalog.heroItems.addAll((1..8).map { film("f$it") })
                    state.catalog.catalogRows.addAll(manyRows())
                    state.library.watchedKeys.add("movie:tt3")
                    true
                }
                if (show) HomeScreen(state)
            }
        }
        frames(5)
        repeat(12) { round ->
            val open = frameTimes(12) { if (it == 0) show = true }
            // The first rounds also load the classes.
            if (round >= 6) println("SPEED opening Home, longest frame: ${open.first()} ms, all twelve: ${open.sum()} ms")
            rule.runOnUiThread { state.showHero = true }; frames(3)
            val answers = frameTimes(8) { state.catalog.heroItems[it] = state.catalog.heroItems[it].copy(runtime = "${100 + round} min") }
            if (round >= 6) println("SPEED answers from TMDB, longest frame: ${answers.first()} ms, all eight: ${answers.sum()} ms")
            rule.runOnUiThread { state.showHero = false; show = false }; frames(3)
        }
    }

    @Test fun lookingForRelatedTitles() {
        // Without any page the rule waits for ever.
        rule.setContent { }
        val all = manyRows().flatMap { it.items }
        repeat(4) { timed("related titles") { relatedTitles(all[150], all[150], all) } }
    }

    @Test fun theListsSwitchTakesTheRowsAwayAndBringsThemBack() {
        rule.setContent { }
        val storage = storage()
        val list = com.pova.ui.data.ListRow(5, "Sea films", "ann", 1)
        storage.saveString("mdblist_rows", com.pova.ui.data.MdbList.write(listOf(list)))
        storage.saveCatalogItems(list.key, listOf(film("tt1")))
        storage.saveString("mdblist_api_key", "k")
        fun open() = com.pova.ui.model.SettingsViewModel(storage, com.pova.ui.model.AppSession(storage))
        val settings = open()
        val extras = com.pova.ui.model.HomeExtras(storage, settings)
        org.junit.Assert.assertEquals(listOf("Sea films"), extras.listRows.map { it.title })
        settings.mdblistListsEnabled = false
        settings.saveIntegrationPrefs()
        org.junit.Assert.assertEquals(0, extras.listRows.size)
        org.junit.Assert.assertEquals(false, open().mdblistListsEnabled)
        settings.mdblistListsEnabled = true
        org.junit.Assert.assertEquals(1, extras.listRows.size)
    }

    @Test fun threeScoresAtFirstAndOwnChoicesStay() {
        rule.setContent { }
        val keys = listOf("imdb", "rt", "popcorn", "metacritic", "letterboxd", "avg", "digital")
        fun shown(storage: com.pova.ui.data.PovaStorage) = com.pova.ui.model.SettingsViewModel(storage, com.pova.ui.model.AppSession(storage)).run {
            listOf(mdblistImdbEnabled, mdblistRtEnabled, mdblistPopcornEnabled, mdblistMetacriticEnabled, mdblistLetterboxdEnabled, mdblistAvgEnabled, mdblistDigitalEnabled, mdblistTmdbEnabled, mdblistTraktEnabled)
        }
        val three = List(9) { it < 3 }
        org.junit.Assert.assertEquals("new", three, shown(storage()))
        // All of them write to one file, so an older pova has to be made: it did not know the mark.
        fun older() = storage().also { it.saveBool("mdb_three_first", false) }
        val used = older().also { s -> keys.forEach { s.saveBool("mdb_$it", true) } }
        org.junit.Assert.assertEquals("never touched", three, shown(used))
        used.saveBool("mdb_metacritic", true)
        org.junit.Assert.assertEquals("switched on later", List(9) { it < 4 }, shown(used))
        val own = older().also { s -> keys.forEach { s.saveBool("mdb_$it", it != "popcorn") } }
        org.junit.Assert.assertEquals("an old choice", listOf(true, true, false, true, true, true, true, false, false), shown(own))
    }

    @Test fun glassIsOffUntilChosen() {
        rule.setContent { }
        val storage = storage()
        // Versions up to 1.4 saved this together with any other setting.
        storage.saveBool("glass_on", true)
        val session = com.pova.ui.model.AppSession(storage)
        val settings = com.pova.ui.model.SettingsViewModel(storage, session)
        org.junit.Assert.assertNull(settings.glass)
        settings.glassOn = true
        settings.persistPrefs()
        org.junit.Assert.assertNotNull(com.pova.ui.model.SettingsViewModel(storage, session).glass)
    }

    @Test fun softPictureSpreadsLight() {
        val pixels = IntArray(21 * 21) { 0xFF000000.toInt() }.also { it[10 * 21 + 10] = -1 }
        com.pova.ui.components.SoftPicture.soften(pixels, 21, 21)
        assertTrue("the middle is dim", (pixels[10 * 21 + 10] and 255) in 1..60)
        assertTrue("its neighbour is lit", (pixels[10 * 21 + 12] and 255) > 0)
        assertTrue("every pixel stays solid", pixels.all { it ushr 24 == 255 })
    }
}
