package com.pova.ui.screens

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.pova.ui.data.CatalogItem
import com.pova.ui.data.CatalogRow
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

/** How much work a frame is while a finger scrolls. It prints numbers to compare with another version; it does not draw, so a phone has the last word. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class SmoothTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private lateinit var state: PovaAppState
    /** Bytes this thread asked for so far. The class is part of Java but not of Android, so it is looked up by name. */
    private val counter = Class.forName("java.lang.management.ManagementFactory").getMethod("getThreadMXBean").invoke(null)!!
    private val count = Class.forName("com.sun.management.ThreadMXBean").getMethod("getThreadAllocatedBytes", Long::class.javaPrimitiveType)
    private fun bytes() = count.invoke(counter, Thread.currentThread().id) as Long

    /** Measuring takes minutes and wants the machine for itself, so it only runs when asked: SMOOTH=1 ./gradlew :app:testDebugUnitTest --tests '*SmoothTest' */
    @org.junit.Before fun onlyWhenAsked() = org.junit.Assume.assumeTrue(System.getenv("SMOOTH") != null)
    @org.junit.Before fun inPlace() { com.pova.ui.data.Work.heavy = Dispatchers.Default }

    private fun films(row: Int, count: Int = 100) = List(count) { i ->
        CatalogItem(
            id = "tt${row * 1000 + i}", type = "movie", title = "The Long Story of Number ${row * 1000 + i}", posterUrl = "https://x.test/$row/$i.jpg", backgroundUrl = null,
            description = "", year = "2024", rating = "${5 + i % 5}.${i % 10}", genres = listOf("Drama"), addonName = "Test", addonBaseUrl = "https://addon.test",
        )
    }

    private fun show(prepare: (PovaAppState) -> Unit, page: @Composable (PovaAppState) -> Unit) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val storage = PovaStorage(context, Room.inMemoryDatabaseBuilder(context, PovaDatabase::class.java).build(), CoroutineScope(Dispatchers.IO))
        runBlocking { storage.hydrate() }
        // Home only shows rows of add-ons that are there.
        storage.saveAddons(listOf(com.pova.ui.data.InstalledAddon("a", "Test", "", "https://addon.test/manifest.json", "https://addon.test", "1", listOf("movie"), listOf("catalog"), listOf(com.pova.ui.data.AddonCatalog("movie", "top", "Top")))))
        rule.mainClock.autoAdvance = false
        rule.setContent {
            PovaTheme(Color(0xFF48B861), PovaLook.ARTWORK, null) {
                state = rememberPovaAppState(storage)
                remember { state.isOffline = true; prepare(state); true }
                page(state)
            }
        }
        frames(30)
    }

    /** Milliseconds and kilobytes of each frame. */
    private fun frames(count: Int, before: (Int) -> Unit = {}): List<Pair<Double, Double>> = List(count) { i ->
        val had = bytes()
        val start = System.nanoTime()
        rule.runOnUiThread { before(i) }
        rule.mainClock.advanceTimeByFrame()
        Snapshot.sendApplyNotifications()
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(16))
        val took = (System.nanoTime() - start) / 1e6
        val made = (bytes() - had) / 1024.0
        Thread.sleep((6 - took).toLong().coerceAtLeast(1))
        took to made
    }

    /** The names of the pictures on the page, to see whether it moved. */
    private fun pictures(node: androidx.compose.ui.semantics.SemanticsNode): String =
        (node.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription) { null }.orEmpty() +
            node.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.Text) { null }.orEmpty().map { it.text }).joinToString().filter { it.isDigit() }.ifEmpty { "" }
            .let { if (it.isEmpty()) "" else "$it@${node.boundsInRoot.left.toInt()},${node.boundsInRoot.top.toInt()} " } + node.children.joinToString("", transform = ::pictures)

    private fun measure(name: String, rounds: Int = 14, look: () -> String = { "" }, move: (round: Int, frame: Int) -> Unit) {
        // The first rounds also load the classes.
        val seen = mutableSetOf<String>()
        fun note() { seen += look() + rule.onAllNodes(androidx.compose.ui.test.isRoot())[0].fetchSemanticsNode().let(::pictures) }
        val all = List(rounds) { round -> note(); frames(40) { move(round, it) } }.drop(rounds / 2)
        println("MOVED $name: ${seen.size} views, e.g. ${seen.first().take(90)} / ${seen.last().take(90)}")
        org.junit.Assert.assertTrue("$name did not move, so its numbers say nothing", seen.size > 1)
        fun middle(values: List<Double>) = values.sorted()[values.size / 2]
        println("SMOOTH %-22s longest frame %5.1f ms, all forty %5.0f ms, memory %6.0f KB".format(
            java.util.Locale.US, name, middle(all.map { r -> r.maxOf { it.first } }), middle(all.map { r -> r.sumOf { it.first } }), middle(all.map { r -> r.sumOf { it.second } })))
    }

    /** Drags the finger over the page, back and forth, always fast enough that new cards come in. */
    private var down = 0L
    private fun finger(frame: Int, x: (Float) -> Float, y: (Float) -> Float) {
        val now = android.os.SystemClock.uptimeMillis()
        if (frame == 0) down = now
        if (frame > 20) return
        val what = when (frame) { 0 -> android.view.MotionEvent.ACTION_DOWN; 20 -> android.view.MotionEvent.ACTION_UP; else -> android.view.MotionEvent.ACTION_MOVE }
        val at = minOf(frame, 19) / 19f
        val event = android.view.MotionEvent.obtain(down, now, what, x(at), y(at), 0)
        rule.activity.window.decorView.dispatchTouchEvent(event)
        event.recycle()
    }

    private fun home(style: RowStyle) {
        show({
            it.showHero = false; it.rowStyle = style; it.isLoadingHome = false
            it.catalog.heroItems.addAll(films(90, 5))
            it.catalog.catalogRows.addAll(List(20) { r -> CatalogRow("a:movie:$r", "Test · Row $r", films(r)) })
        }) { HomeScreen(it) }
        measure("${style.name} down Home") { round, _ -> state.homeListState.dispatchRawDelta(if (round % 2 == 0) 60f else -60f) }
        rule.runOnUiThread { state.homeListState.dispatchRawDelta(-100_000f) }; frames(5)
        measure("${style.name} along a row") { round, frame -> finger(frame, { if (round % 4 < 2) 700f - 620f * it else 80f + 620f * it }, { 420f }) }
    }
    @Test fun middle() = home(RowStyle.entries[0])
    @Test fun sideBySide() = home(RowStyle.entries[1])
    @Test fun framed() = home(RowStyle.entries[2])

    @Test fun library() {
        show({ it.library.savedItems.addAll(films(1, 400)) }) { LibraryScreen(it) }
        measure("down the Library") { round, frame -> finger(frame, { 390f }, { if (round % 4 < 2) 1500f - 900f * it else 600f + 900f * it }) }
    }
    @Test fun seeAll() {
        show({ it.isOffline = false; it.catalog.catalogRows.add(CatalogRow("a:movie:0", "Test · Row", films(1, 400))) }) { SearchScreen(it) }
        measure("down Search") { round, frame -> finger(frame, { 390f }, { if (round % 4 < 2) 1500f - 700f * it else 800f + 700f * it }) }
    }

    /** A large playlist: twenty thousand channels in two hundred groups, with programmes for the first ones. */
    private fun manyChannels(state: PovaAppState) {
        val all = List(20_000) { n -> com.pova.ui.data.LiveChannel("pl|$n", "pl", "Channel $n", "Group ${n % 200}", null, "https://tv.test/$n.m3u8", emptyMap(), "c$n") }
        val now = System.currentTimeMillis()
        runBlocking {
            com.pova.ui.data.db.LiveDatabase.open(ApplicationProvider.getApplicationContext()).run {
                live().putProgrammes((0 until 120).flatMap { n -> (0 until 40).map { h ->
                    val start = now - 20 * 60_000L + h * 30 * 60_000L
                    com.pova.ui.data.db.ProgrammeEntity("pl", "c$n", start, start + 30 * 60_000L, "Programme $n-$h", "", null)
                } })
                close()
            }
            state.live.setChannels(all)
        }
        state.live.javaClass.declaredMethods.first { it.name == "setPlaylists" }.run {
            isAccessible = true
            invoke(state.live, listOf(com.pova.ui.data.Playlist("pl", "Large", "https://tv.test/l.m3u", foundGuide = "https://tv.test/g.xml", channels = 20_000, groups = 200, updatedAt = now, guideAt = now)))
        }
    }
    @Test fun channels() {
        show(::manyChannels) { LiveScreen(it) }
        measure("down 20000 channels", look = { state.live.channels.size.toString() }) { round, frame -> finger(frame, { 300f }, { if (round % 4 < 2) 1500f - 900f * it else 600f + 900f * it }) }
        measure("choosing a group", look = { state.live.group }) { round, frame -> if (frame == 0) state.live.group = "Group ${round * 7}" }
        rule.runOnUiThread { state.live.group = "All" }; frames(3)
        measure("typing in the search", look = { state.live.query + state.live.shown.size }) { round, frame -> if (frame % 8 == 0) state.live.query = "channel ${round}${frame / 8}" }
        org.junit.Assert.assertTrue("the search found nothing", state.live.shown.size in 1..19_999)
    }
    @Test fun guide() {
        show({ manyChannels(it); it.live.showGuide = true }) { LiveScreen(it) }
        frames(60)
        measure("down the guide", look = { "" }) { round, frame -> finger(frame, { 400f }, { if (round % 4 < 2) 1500f - 900f * it else 600f + 900f * it }) }
        measure("along the guide", look = { "" }) { round, frame -> finger(frame, { if (round % 4 < 2) 700f - 500f * it else 200f + 500f * it }, { 900f }) }
    }

    /** What one new card costs. How far a swipe goes on by itself differs from run to run, so what a whole swipe costs says little about a grid. */
    private fun perCard(name: String, visible: (() -> Set<String>)? = null, move: (round: Int, frame: Int) -> Unit) {
        val names = Regex("Number (\\d+)")
        fun cards(node: androidx.compose.ui.semantics.SemanticsNode): Set<String> =
            node.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription) { null }.orEmpty().mapNotNull { names.find(it)?.value }.toSet() + node.children.flatMap(::cards)
        fun here() = visible?.invoke() ?: cards(rule.onAllNodes(androidx.compose.ui.test.isRoot(), useUnmergedTree = true)[0].fetchSemanticsNode())
        var before = here()
        var time = 0.0; var made = 0.0; var count = 0
        repeat(16) { round -> repeat(40) { frame ->
            val (took, kilobytes) = frames(1) { move(round, frame) }.first()
            val now = here()
            // Lazy lists prepare cards in the frame before, so all frames of the swipe count.
            if (round >= 8) { time += took; made += kilobytes; count += (now - before).size }
            before = now
        } }
        org.junit.Assert.assertTrue("$name: no new cards", count > 20)
        println("SMOOTH %-22s each new card %5.2f ms, memory %5.1f KB (%d cards)".format(java.util.Locale.US, name, time / count, made / count, count))
    }
    @Test fun cardLibrary() {
        show({ it.library.savedItems.addAll(films(1, 400)) }) { LibraryScreen(it) }
        perCard("Library") { round, frame -> finger(frame, { 390f }, { if (round % 4 < 2) 1500f - 900f * it else 600f + 900f * it }) }
    }
    @Test fun cardSearch() {
        show({ it.isOffline = false; it.catalog.catalogRows.add(CatalogRow("a:movie:0", "Test · Row", films(1, 400))) }) { SearchScreen(it) }
        val grid = state.searchGridState
        fun visibleMovies(): Set<String> {
            val layout = grid.layoutInfo
            return layout.visibleItemsInfo.filter {
                it.offset.y < layout.viewportEndOffset && it.offset.y + it.size.height > layout.viewportStartOffset
            }.mapNotNull { it.key as? String }.filter { it.startsWith("movie:tt") }.toSet()
        }
        // Search sorts results asynchronously while the test clock is paused.
        rule.waitUntil(timeoutMillis = 10_000) {
            frames(1)
            grid.canScrollForward && visibleMovies().isNotEmpty()
        }
        // Move the same distance each time, independent of fling velocity.
        perCard("Search", ::visibleMovies) { round, frame ->
            if (frame < 20) grid.dispatchRawDelta(if (round % 4 < 2) 35f else -35f)
        }
    }
}
