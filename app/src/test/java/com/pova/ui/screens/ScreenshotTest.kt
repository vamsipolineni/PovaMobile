package com.pova.ui.screens

import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Info
import android.app.Application
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.material.icons.rounded.*
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import coil3.asImage
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.compose.runtime.CompositionLocalProvider
import com.pova.ui.components.ActionRow
import com.pova.ui.components.GlassMenu
import com.pova.ui.components.GlassQuestion
import com.pova.ui.components.LocalOverlays
import com.pova.ui.components.OverlayHost
import com.pova.ui.components.Overlays
import com.pova.ui.components.pageBackdrop
import com.pova.ui.theme.PovaLook
import com.pova.ui.components.HomeSkeleton
import com.pova.ui.components.PovaBottomBar
import com.pova.ui.components.PageAction
import com.pova.ui.data.AddonCatalog
import com.pova.ui.data.CatalogRow
import com.pova.ui.data.EpisodeItem
import com.pova.ui.data.Favourite
import com.pova.ui.data.YearSummary
import com.pova.ui.data.InstalledAddon
import com.pova.ui.data.PovaStorage
import com.pova.ui.data.StreamSource
import coil3.request.transformations
import com.pova.ui.data.db.PovaDatabase
import com.pova.ui.data.title
import com.pova.ui.model.HeroStyle
import com.pova.ui.model.MainTab
import com.pova.ui.model.PovaAppState
import com.pova.ui.model.rememberPovaAppState
import com.pova.ui.player.NextEpisodeCard
import com.pova.ui.theme.LocalPovaColors
import com.pova.ui.theme.PovaTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import com.pova.ui.components.PosterFlight
import com.pova.ui.components.PosterFlightLayer
import com.pova.ui.components.PosterSpot
import com.pova.ui.components.posterSpot
import com.pova.ui.components.takeOff
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Compares against src/test/screenshots. Update on purpose with :app:recordRoborazziDebug. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class ScreenshotTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    /** Every address shows one of the drawings in resources/art, so pages look as they do with real posters. */
    @org.junit.Before fun drawnPosters() {
        com.pova.ui.data.Work.heavy = kotlinx.coroutines.Dispatchers.Unconfined
        val context = ApplicationProvider.getApplicationContext<Context>()
        val drawings = listOf("harbour", "dunes", "reef", "space", "forest", "city", "road", "rose").associateWith { name ->
            javaClass.getResourceAsStream("/art/$name.jpg")!!.use { android.graphics.BitmapFactory.decodeStream(it) }
        }
        coil3.SingletonImageLoader.setUnsafe(
            coil3.ImageLoader.Builder(context).components {
                add(coil3.intercept.Interceptor { chain ->
                    val drawing = drawings[chain.request.data.toString().removePrefix("art:")]
                    // Logos have a real address, or they are not taken for one.
                    val logo = chain.request.data.toString().takeIf { it.startsWith("https://logo.test/") }?.let { android.net.Uri.decode(it.substringAfterLast('/')) }
                    if (chain.request.data == PRINTED) {
                        // A new series often has only a picture with its name on it.
                        val printed = drawings.getValue("city").copy(android.graphics.Bitmap.Config.ARGB_8888, true)
                        val name = drawnLogo("Neon Hours")
                        val place = android.graphics.RectF(printed.width * 0.16f, printed.height * 0.60f, printed.width * 0.84f, printed.height * 0.86f)
                        android.graphics.Canvas(printed).drawBitmap(name, null, place, null)
                        val soft = chain.request.transformations.fold(printed) { picture, change -> change.transform(picture, chain.size) }
                        coil3.request.SuccessResult(soft.asImage(), chain.request, coil3.decode.DataSource.MEMORY_CACHE)
                    } else if (logo != null) coil3.request.SuccessResult(drawnLogo(logo).asImage(), chain.request, coil3.decode.DataSource.MEMORY_CACHE)
                    else if (drawing == null) coil3.request.ErrorResult(null, chain.request, IllegalStateException("No network in tests"))
                    else coil3.request.SuccessResult(drawing.asImage(), chain.request, coil3.decode.DataSource.MEMORY_CACHE)
                })
            }.build(),
        )
    }

    private val PRINTED = "https://pictures.test/printed.jpg"

    /** A name on two lines in fat letters on nothing, as logos of films are. */
    private fun drawnLogo(name: String): android.graphics.Bitmap {
        val lines = name.uppercase().split(' ').let { if (it.size < 2) it else listOf(it.dropLast(1).joinToString(" "), it.last()) }
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE; textSize = 90f; isFakeBoldText = true; textAlign = android.graphics.Paint.Align.CENTER
            typeface = android.graphics.Typeface.SERIF
        }
        val width = lines.maxOf { paint.measureText(it) }.toInt() + 8
        return android.graphics.Bitmap.createBitmap(width, 96 * lines.size, android.graphics.Bitmap.Config.ARGB_8888).also { picture ->
            val canvas = android.graphics.Canvas(picture)
            lines.forEachIndexed { n, line -> canvas.drawText(line, width / 2f, 80f + 94 * n, paint) }
        }
    }
    private fun com.pova.ui.data.CatalogItem.withLogo() = copy(logoUrl = "https://logo.test/" + android.net.Uri.encode(title))

    private val gallery = listOf(
        Triple("harbour", "A Quiet Harbour", "Drama"), Triple("dunes", "Saffron Sky", "Drama"), Triple("reef", "Glass Reef", "Thriller"),
        Triple("space", "Ring of Ember", "Sci-fi"), Triple("forest", "Northern Pines", "Mystery"), Triple("city", "Neon Hours", "Crime"),
        Triple("road", "The Long Way Round", "Adventure"), Triple("rose", "Paper Hearts", "Romance"),
    ).map { (art, name, kind) -> title(art, name).copy(posterUrl = "art:$art", backgroundUrl = "art:$art", genres = listOf(kind), runtime = "112 min") }

    private fun fill(state: PovaAppState, style: HeroStyle = HeroStyle.TOP_DECK) {
        state.isOffline = false
        state.heroStyle = style
        state.catalog.heroItems.clear(); state.catalog.heroItems.addAll(gallery.take(5))
        state.catalog.catalogRows.clear()
        state.catalog.catalogRows.add(CatalogRow("a:movie:top", "Test · Top Movies", gallery.drop(1)))
        state.catalog.catalogRows.add(CatalogRow("a:movie:new", "Test · New This Week", gallery.reversed()))
        state.library.continueWatching.clear()
        state.library.continueWatching.addAll(listOf(
            gallery[4].withLogo().copy(type = "series", lastEpisodeLabel = "Season 2 · Episode 4", positionMs = 1_600_000, durationMs = 2_700_000),
            gallery[6].copy(positionMs = 3_000_000, durationMs = 5_520_000),
        ))
        state.profiles.clear()
        state.profiles.addAll(listOf(
            com.pova.ui.model.UserProfile("p1", "Asha", "A", Color(0xFFF59E0B)), com.pova.ui.model.UserProfile("p2", "Ravi", "R", Color(0xFF3B82F6)),
            com.pova.ui.model.UserProfile("p3", "Mia", "M", Color(0xFFA855F7)),
        ))
        state.activeProfile = state.profiles[0]
    }

    /** The cards of the hero, also the unseen ones, must not lie in the way of the profile picture. */
    private fun profileOpens(style: HeroStyle) {
        lateinit var state: PovaAppState
        val storage = storage()
        rule.mainClock.autoAdvance = false
        rule.setContent {
            PovaTheme(Color(0xFF48B861), PovaLook.ARTWORK, 1f) {
                state = rememberPovaAppState(storage)
                remember { fill(state, style); true }
                HomeScreen(state)
            }
        }
        rule.mainClock.advanceTimeBy(700)
        repeat(state.heroItems.size) { shown ->
            rule.runOnUiThread { state.heroIndex = shown }
            rule.mainClock.advanceTimeBy(700)
            for (place in listOf(0.2f, 0.5f, 0.8f)) {
                rule.runOnUiThread { state.showQuickProfile = false }
                rule.onNode(androidx.compose.ui.test.SemanticsMatcher("profile picture") {
                    it.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.OnClick)?.label == "Profile"
                }).performTouchInput { click(androidx.compose.ui.geometry.Offset(width * 0.5f, height * place)) }
                rule.mainClock.advanceTimeBy(300)
                org.junit.Assert.assertTrue("$style, film $shown, tapped at $place", state.showQuickProfile)
            }
        }
    }
    @Test fun profileOpensOverTopDeck() = profileOpens(HeroStyle.TOP_DECK)
    @Test fun profileOpensOverWide() = profileOpens(HeroStyle.WIDE)
    @Test fun profileOpensOverThree() = profileOpens(HeroStyle.THREE)

    @Test fun premiumDeck() = screen("premium_deck", { fill(it) }) { HomeScreen(it) }
    /** The soft picture behind the top of Home, made by the real picture loader. */
    @Test fun softBackdrop() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val drawing = javaClass.getResourceAsStream("/art/dunes.jpg")!!.use { android.graphics.BitmapFactory.decodeStream(it) }
        var softened = 0
        coil3.SingletonImageLoader.setUnsafe(
            coil3.ImageLoader.Builder(context).components {
                add(coil3.intercept.Interceptor { chain ->
                    chain.withRequest(chain.request.newBuilder().data(drawing).build()).proceed().also {
                        if (it is coil3.request.SuccessResult && it.image.width <= 200) softened++
                        if (it is coil3.request.ErrorResult) throw AssertionError("the picture did not load", it.throwable)
                    }
                })
            }.build(),
        )
        screen("home_soft_backdrop", {
            fill(it, HeroStyle.WIDE)
            it.catalog.heroItems.clear()
            it.catalog.heroItems.addAll(gallery.take(5).map { film -> film.copy(posterUrl = "https://art.test/${film.id}", backgroundUrl = "https://art.test/${film.id}/wide") })
        }, act = {
            // Loading and blurring happen on other threads.
            repeat(60) { rule.mainClock.advanceTimeBy(50); Thread.sleep(20); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle() }
            // Pictures fade in by the real clock, from the first time they are drawn.
            // This one is only for drawing: it is always written, never compared, so a fresh copy of the project passes too.
            rule.onRoot().captureRoboImage("build/soft_first.png", RoborazziOptions(taskType = RoborazziTaskType.Record)); Thread.sleep(400)
        }) { HomeScreen(it) }
        org.junit.Assert.assertTrue("the backdrop was made small", softened > 0)
    }

    @Test fun premiumWide() = screen("premium_wide", { fill(it, HeroStyle.WIDE) }) { HomeScreen(it) }
    @Test fun premiumThree() = screen("premium_three", { fill(it, HeroStyle.THREE) }) { HomeScreen(it) }
    @Test @Config(qualifiers = "w844dp-h390dp-land-xhdpi") fun wideSideways() = screen("hero_wide_sideways", { fill(it, HeroStyle.WIDE) }) { HomeScreen(it) }
    @Test @Config(qualifiers = "w844dp-h390dp-land-xhdpi") fun threeSideways() = screen("hero_three_sideways", { fill(it, HeroStyle.THREE) }) { HomeScreen(it) }
    @Test @Config(qualifiers = "w960dp-h540dp-land-television-xhdpi") fun wideTv() = tv("hero_wide_tv", { fill(it, HeroStyle.WIDE) }, inset = false) { HomeScreen(it) }
    @Test @Config(qualifiers = "w960dp-h540dp-land-television-xhdpi") fun threeTv() = tv("hero_three_tv", { fill(it, HeroStyle.THREE) }, inset = false) { HomeScreen(it) }
    @Test fun wideStarted() = screen("hero_wide_started", { fill(it, HeroStyle.WIDE); it.library.continueWatching.add(gallery[0].copy(positionMs = 3_000_000, durationMs = 5_520_000)) }) { HomeScreen(it) }

    /** The next film arriving, and the one before coming back: moments side by side. */
    private fun moving(style: HeroStyle) {
        lateinit var state: PovaAppState
        val storage = storage()
        rule.mainClock.autoAdvance = false
        rule.setContent {
            PovaTheme(Color(0xFF48B861), PovaLook.ARTWORK, 1f) {
                state = rememberPovaAppState(storage)
                remember { fill(state, style); true }
                HomeScreen(state)
            }
        }
        rule.mainClock.advanceTimeBy(700)
        var count = 0
        fun keep() = rule.onRoot().captureRoboImage("src/test/screenshots/hero_${style.name.lowercase()}_moving_${++count}.png")
        rule.runOnUiThread { state.heroIndex = 1 }
        repeat(3) { rule.mainClock.advanceTimeBy(80); keep() }
        rule.mainClock.advanceTimeBy(700)
        rule.runOnUiThread { state.heroIndex = 0 }
        repeat(2) { rule.mainClock.advanceTimeBy(80); keep() }
    }
    @Test fun wideMoves() = moving(HeroStyle.WIDE)
    @Test fun threeMoves() = moving(HeroStyle.THREE)

    /** A finger on a small card brings it forward; a pull on the wide card turns it, also past the last film. */
    @Test fun heroFollowsTheFinger() {
        lateinit var state: PovaAppState
        val storage = storage()
        rule.mainClock.autoAdvance = false
        rule.setContent {
            PovaTheme(Color(0xFF48B861), PovaLook.ARTWORK, 1f) {
                state = rememberPovaAppState(storage)
                remember { fill(state, HeroStyle.THREE); true }
                HomeScreen(state)
            }
        }
        rule.mainClock.advanceTimeBy(700)
        fun small(name: String) = rule.onNode(androidx.compose.ui.test.SemanticsMatcher("small $name") { node ->
            node.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.OnClick)?.label == "Show larger" &&
                node.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text).orEmpty().any { it.text == name }
        })
        small("Glass Reef").performTouchInput { click(androidx.compose.ui.geometry.Offset(width * 0.4f, height * 0.6f)) }
        rule.mainClock.advanceTimeBy(700)
        assertEquals(2, state.heroIndex)
        small("A Quiet Harbour").assertExists()
        rule.runOnUiThread { state.heroStyle = HeroStyle.WIDE; state.heroIndex = 0 }
        rule.mainClock.advanceTimeBy(700)
        fun pull(from: Float, to: Float) {
            rule.onRoot().performTouchInput {
                down(androidx.compose.ui.geometry.Offset(width * from, 180.dp.toPx()))
                repeat(8) { n -> advanceEventTime(16); moveTo(androidx.compose.ui.geometry.Offset(width * (from + (to - from) * (n + 1) / 8), 180.dp.toPx())) }
                advanceEventTime(200); up()
            }
            rule.mainClock.advanceTimeBy(1200)
        }
        pull(0.2f, 0.8f); assertEquals("back past the first film", 4, state.heroIndex)
        pull(0.8f, 0.2f); assertEquals("on past the last film", 0, state.heroIndex)
        pull(0.5f, 0.42f); assertEquals("a short pull springs back", 0, state.heroIndex)
    }
    @Test fun premiumRows() = screen("premium_rows", { fill(it); it.showHero = false }) { HomeScreen(it) }
@Test fun namedRows() = screen("rows_named", { fill(it); it.showHero = false; it.rowStyle = com.pova.ui.model.RowStyle.NAMED }) { HomeScreen(it) }
    @Test fun framedRows() = screen("rows_framed", { fill(it); it.showHero = false; it.rowStyle = com.pova.ui.model.RowStyle.FRAMED }, act = colours) { HomeScreen(it) }
    @Test fun streamingRow() = screen("rows_streaming", {
        fill(it); it.showHero = false; it.watchCountry = "IN"
        it.homeRowOrder.addAll(listOf("streaming_today", "a:movie:top"))
        it.catalog.extras.streaming = listOf("HBO Max" to 0, "Prime Video" to 3, "JioHotstar" to 5).mapIndexed { i, (name, from) ->
            com.pova.ui.data.ServiceChart(i, name, List(10) { n -> gallery[(from + n) % gallery.size].copy(id = "tmdb:$i$n") }, if (i == 0) "US" else "IN")
        }
    }) { HomeScreen(it) }
    @Test fun wideHeroHalfTurned() = screen("hero_wide_half_turned", { fill(it, HeroStyle.WIDE) }, act = {
        rule.onRoot().performTouchInput { down(androidx.compose.ui.geometry.Offset(width * 0.8f, height * 0.22f)); repeat(9) { moveBy(androidx.compose.ui.geometry.Offset(-width * 0.05f, 0f)) } }
    }) { HomeScreen(it) }
    @Test fun filmPageExtras() = screen("film_extras", { s ->
        fill(s); s.isOffline = true; s.watchCountry = "IN"; s.openDetails(gallery[1]); s.details.isLoadingDetails = false
        s.details.extras = com.pova.ui.data.TitleExtras(
            gallery.drop(3).mapIndexed { i, it -> it.copy(id = "tmdb:$i") },
            com.pova.ui.data.FilmSeries("Saffron Sky Collection", listOf(gallery[6].copy(id = "tmdb:90", title = "Saffron Dawn", year = "2019"), gallery[1], gallery[5].copy(id = "tmdb:91", title = "Saffron Night", year = ""))),
            com.pova.ui.data.WatchOffers(listOf("Netflix", "JioHotstar"), emptyList(), listOf("Prime Video"), listOf("Prime Video", "Apple TV Store")),
        )
    }, act = { repeat(2) { rule.onRoot().performTouchInput { swipeUp(durationMillis = 900) } } }) { ContentDetailsScreen(gallery[1], it) }
    private fun openPage(name: String, item: com.pova.ui.data.CatalogItem, scrolled: Boolean = false) = screen(name, { s ->
        fill(s); s.isOffline = true; s.openDetails(item); s.details.isLoadingDetails = false
    }, act = { if (scrolled) rule.onRoot().performTouchInput { swipeUp(durationMillis = 900) } }) { ContentDetailsScreen(item, it) }
    private val longName = "The Incredibly Long Journey of the Lighthouse Keeper Who Never Learned to Swim"
    @Test fun longNameIsWhole() = openPage("film_long_name", gallery[1].copy(title = longName, description = "One. ".repeat(300)))
    /** An add-on that has only a poster: clear above, soft where the printed name would be. */
    @Test fun posterOnlyPage() = openPage("film_poster_only", gallery[1].copy(backgroundUrl = null, logoUrl = null))
    @Test fun barShowsTheName() = openPage("film_bar_name", gallery[1].copy(title = longName, description = "One. ".repeat(300)), scrolled = true)
    @Test fun barShowsTheLogo() = openPage("film_bar_logo", gallery[1].copy(description = "One. ".repeat(300)).withLogo(), scrolled = true)

    /** The colour that stands out decides, not the dull one that fills more of the picture. */
    @Test fun coloursFollowThePicture() {
        fun picture(main: Int, spot: Int) = android.graphics.Bitmap.createBitmap(64, 64, android.graphics.Bitmap.Config.ARGB_8888).also {
            it.eraseColor(main)
            android.graphics.Canvas(it).drawRect(0f, 0f, 26f, 26f, android.graphics.Paint().apply { color = spot })
        }
        val pictures = mapOf("wood" to picture(0xFF6B5444.toInt(), 0xFF1565D8.toInt()), "grey" to picture(0xFF606060.toInt(), 0xFF707070.toInt()), "red" to picture(0xFF202020.toInt(), 0xFFD01818.toInt()))
        val context = ApplicationProvider.getApplicationContext<Context>()
        coil3.SingletonImageLoader.setUnsafe(coil3.ImageLoader.Builder(context).components {
            add(coil3.intercept.Interceptor { chain -> coil3.request.SuccessResult(pictures.getValue(chain.request.data.toString()).asImage(), chain.request, coil3.decode.DataSource.MEMORY_CACHE) })
        }.build())
        fun hsv(name: String) = FloatArray(3).also { android.graphics.Color.colorToHSV(premiereTint(runBlocking { extractHeroAmbientColor(context, name) }!!).let { c -> android.graphics.Color.rgb(c.red, c.green, c.blue) }, it) }
        assertTrue("blue: ${hsv("wood")[0]}", hsv("wood")[0] in 200f..230f)
        assertTrue("red: ${hsv("red").toList()}", hsv("red").let { (it[0] < 12f || it[0] > 348f) && it[1] > 0.5f })
        assertTrue("no colour: ${hsv("grey")[1]}", hsv("grey")[1] < 0.1f)
    }
    /** The page has the colour of its poster at once, while the large picture is still on its way, and is built anew only once it stands. */
    @Test fun thePageDoesNotWaitForItsColour() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        fun plain(colour: Long) = android.graphics.Bitmap.createBitmap(64, 64, android.graphics.Bitmap.Config.ARGB_8888).also { it.eraseColor(colour.toInt()) }
        val large = kotlinx.coroutines.CompletableDeferred<Unit>()
        coil3.SingletonImageLoader.setUnsafe(coil3.ImageLoader.Builder(context).components {
            add(coil3.intercept.Interceptor { chain ->
                val url = chain.request.data.toString()
                if (url.endsWith("large")) large.await()
                coil3.request.SuccessResult(plain(if (url.endsWith("large")) 0xFFD01818 else 0xFF1565D8).asImage(), chain.request, coil3.decode.DataSource.NETWORK)
            })
        }.build())
        val storage = storage()
        lateinit var state: PovaAppState
        var tint: ArtworkTint? = null
        rule.mainClock.autoAdvance = false
        rule.setContent {
            state = rememberPovaAppState(storage)
            remember { state.isOffline = true; true }
            tint = contentAccent(state)
        }
        rule.mainClock.advanceTimeBy(100)
        val before = tint!!.now
        rule.runOnUiThread { state.openDetails(title("colour", "Colour").copy(posterUrl = "https://p.test/poster", backgroundUrl = "https://p.test/large")) }
        /** Time of the page passes only in small steps, so that it is known how long the colour took. */
        fun until(most: Long, done: () -> Boolean): Long {
            var ms = 0L
            while (!done() && ms < most) {
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
                rule.mainClock.advanceTimeBy(16); ms += 16; Thread.sleep(16)
            }
            return ms
        }
        fun blue(c: Color) = c.blue > c.red
        fun red(c: Color) = c.red > c.blue
        val took = until(2_000) { tint!!.now != before && blue(tint!!.now) }
        println("poster colour after $took ms")
        assertTrue("the colour of the poster comes with the page: $took ms", took < 400)
        assertEquals("nothing is built anew while the page moves", before, tint!!.settled)
        until(2_000) { blue(tint!!.settled) && tint!!.settled != before }
        assertEquals(tint!!.now, tint!!.settled)
        large.complete(Unit)
        until(2_000) { red(tint!!.now) }
        assertTrue("then that of the large picture", red(tint!!.now))
    }
    /** The name stands in for a slow logo, but does not flash up before a quick one. */
    @Test fun slowLogoShowsTheName() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val answer = kotlinx.coroutines.CompletableDeferred<Unit>()
        coil3.SingletonImageLoader.setUnsafe(coil3.ImageLoader.Builder(context).components {
            add(coil3.intercept.Interceptor { chain -> answer.await(); coil3.request.SuccessResult(drawnLogo("Slow").asImage(), chain.request, coil3.decode.DataSource.NETWORK) })
        }.build())
        rule.mainClock.autoAdvance = false
        rule.setContent { com.pova.ui.components.TitleLogo("Slow Film", listOf("https://logo.test/slow")) }
        rule.mainClock.advanceTimeBy(200)
        rule.onAllNodesWithText("Slow Film").fetchSemanticsNodes().let { assertEquals("too early", 0, it.size) }
        rule.mainClock.advanceTimeBy(400)
        rule.onAllNodesWithText("Slow Film").fetchSemanticsNodes().let { assertEquals("the name stands in", 1, it.size) }
        answer.complete(Unit)
        repeat(20) { Thread.sleep(10); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.mainClock.advanceTimeBy(50) }
        rule.onAllNodesWithText("Slow Film").fetchSemanticsNodes().let { assertEquals("the logo took over", 0, it.size) }
    }
    /** The page of a title waits for its logo, and shows the name only when none comes. */
    @Test fun noLettersBeforeTheLogo() {
        rule.mainClock.autoAdvance = false
        var logos by mutableStateOf(emptyList<String>())
        var waiting by mutableStateOf(true)
        rule.setContent { com.pova.ui.components.TitleLogo("Slow Film", logos, waiting = waiting, standIn = false) }
        fun words() = rule.onAllNodesWithText("Slow Film").fetchSemanticsNodes().size
        rule.mainClock.advanceTimeBy(1_200)
        assertEquals("the place stays empty", 0, words())
        logos = listOf("https://logo.test/Slow"); waiting = false
        rule.mainClock.advanceTimeBy(600)
        assertEquals("only the logo", 0, words())
        logos = emptyList()
        rule.mainClock.advanceTimeBy(100)
        assertEquals("there is none: the name", 1, words())
    }
    @Test fun missingPicturesAreSkipped() {
        fun answer(code: Int) = coil3.network.HttpException(coil3.network.NetworkResponse(code = code))
        val urls = listOf("https://p.test/gone", "https://p.test/busy", "https://p.test/good")
        com.pova.ui.components.GonePictures.note(urls[0], answer(404))
        com.pova.ui.components.GonePictures.note(urls[1], answer(503))
        assertEquals("a busy server is asked again", 1, com.pova.ui.components.GonePictures.next(urls))
        assertEquals(3, com.pova.ui.components.GonePictures.next(urls, 3))
    }
    @Test fun darkLogosAreNoticed() {
        fun logo(colour: Int) = android.graphics.Bitmap.createBitmap(200, 80, android.graphics.Bitmap.Config.ARGB_8888).also {
            android.graphics.Canvas(it).drawRect(20f, 20f, 180f, 50f, android.graphics.Paint().apply { color = colour })
        }
        assertTrue(com.pova.ui.components.isDarkLogo(logo(0xFF101010.toInt())))
        org.junit.Assert.assertFalse(com.pova.ui.components.isDarkLogo(logo(0xFFE0B020.toInt())))
        org.junit.Assert.assertFalse("a plate", com.pova.ui.components.isDarkLogo(logo(0).also { it.eraseColor(0xFF000000.toInt()) }))
    }
    @Test fun listsOnHome() = screen("lists_on_home", { s ->
        s.mdblistMasterEnabled = true; s.mdblistApiKey = "key"
        s.catalog.extras.lists.addAll(listOf(com.pova.ui.data.ListRow(1, "Films by the sea", "ann", 48), com.pova.ui.data.ListRow(2, "Quiet thrillers", "bo", 120)))
    }) { Box(Modifier.padding(16.dp)) { ListsOnHome(it) } }
    @Test @Config(qualifiers = "w960dp-h540dp-land-television-xhdpi") fun rowsTv() = tv("rows_tv", { fill(it); it.showHero = false; it.showCwRow = false }, inset = false) { HomeScreen(it) }

    /** A finger slides along the dock: the light follows, and the page opens when it lets go. */
    @Test fun dockFollowsTheFinger() {
        var tab by mutableStateOf(MainTab.HOME)
        val opened = mutableListOf<MainTab>()
        var passes = 0
        rule.mainClock.autoAdvance = false
        rule.setContent {
            PovaTheme(Color(0xFF48B861), PovaLook.ARTWORK, 1f) {
                Box(Modifier.fillMaxSize().background(Color(0xFF20352A)), androidx.compose.ui.Alignment.BottomCenter) {
                    PovaBottomBar(tab, showLabels = true, onSelect = { opened += it; tab = it }, onPass = { passes++ })
                }
            }
        }
        rule.mainClock.advanceTimeBy(700)
        fun to(x: Float, above: Float = 40f) = rule.onRoot().performTouchInput { advanceEventTime(30); moveTo(androidx.compose.ui.geometry.Offset(width * x, height - above.dp.toPx())) }
        rule.onRoot().performTouchInput { down(androidx.compose.ui.geometry.Offset(width * 0.15f, height - 40.dp.toPx())) }
        to(0.25f); to(0.40f); to(0.62f)
        rule.mainClock.advanceTimeBy(500)
        rule.onRoot().captureRoboImage("src/test/screenshots/dock_held.png")
        assertEquals("nothing opens while the finger is down", emptyList<MainTab>(), opened)
        assertEquals("one vibration for each tab", 2, passes)
        rule.onRoot().performTouchInput { up() }; rule.mainClock.advanceTimeBy(500)
        assertEquals(listOf(MainTab.LIBRARY), opened)
        rule.onRoot().performTouchInput { down(androidx.compose.ui.geometry.Offset(width * 0.62f, height - 40.dp.toPx())) }
        to(0.8f); to(0.9f); to(0.9f, above = 200f)
        rule.onRoot().performTouchInput { up() }; rule.mainClock.advanceTimeBy(500)
        assertEquals("sliding off the dock opens nothing", listOf(MainTab.LIBRARY), opened)
        rule.onRoot().performTouchInput { click(androidx.compose.ui.geometry.Offset(width * 0.14f, height - 40.dp.toPx())) }
        rule.mainClock.advanceTimeBy(500)
        assertEquals("a tap still works", listOf(MainTab.LIBRARY, MainTab.HOME), opened)
    }

    /** Pulled a little, the row settles on the next poster. */
    @Test fun middleRowSettles() {
        val storage = storage()
        rule.mainClock.autoAdvance = false
        rule.setContent {
            PovaTheme(Color(0xFF48B861), PovaLook.ARTWORK, 1f) {
                val state = rememberPovaAppState(storage)
                remember { fill(state); state.showHero = false; state.showCwRow = false; state.rowStyle = com.pova.ui.model.RowStyle.MIDDLE; state.posterSize = com.pova.ui.model.PosterSize.LARGE; true }
                HomeScreen(state)
            }
        }
        rule.mainClock.advanceTimeBy(900)
        fun middle(name: String) = rule.onAllNodes(androidx.compose.ui.test.hasContentDescription(name)).fetchSemanticsNodes().first().boundsInRoot
        val centre = rule.onRoot().fetchSemanticsNode().size.width / 2f
        assertEquals(centre, middle("Glass Reef").center.x, 4f)
        rule.onRoot().performTouchInput {
            down(androidx.compose.ui.geometry.Offset(width * 0.7f, 260.dp.toPx()))
            repeat(8) { advanceEventTime(16); moveBy(androidx.compose.ui.geometry.Offset(-width * 0.04f, 0f)) }
        }
        rule.mainClock.advanceTimeBy(32)
        rule.onRoot().captureRoboImage("src/test/screenshots/rows_moving.png")
        rule.onRoot().performTouchInput { up() }
        rule.mainClock.advanceTimeBy(1500)
        assertEquals("the next poster is in the middle", centre, middle("Ring of Ember").center.x, 4f)
    }
    @Test fun premiumTopTen() = screen("premium_top10") {
        it.catalog.extras.daily = gallery.map { film -> film.withLogo() };
        Column(Modifier.padding(top = 60.dp)) { Gilded(it) }
    }
    private val ten get() = List(10) { gallery[it % gallery.size].withLogo().copy(id = "t$it") }
    @Test fun topTenNumbers() = screen("top10_numbers", { it.topTenLook = com.pova.ui.model.TopTenLook.NUMBERS; it.catalog.extras.daily = ten }) { Column(Modifier.padding(top = 60.dp)) { Gilded(it) } }
    @Test @Config(qualifiers = "w1900dp-h400dp-xhdpi") fun topTenNumbersAll() = screen("top10_numbers_all", { it.topTenLook = com.pova.ui.model.TopTenLook.NUMBERS; it.catalog.extras.daily = ten }) { Column(Modifier.padding(top = 60.dp)) { Gilded(it) } }
    @Test fun topTenSettings() = settingsPage("top10_settings", "top10") { it.watchCountry = "IN"; it.topTenLook = com.pova.ui.model.TopTenLook.NUMBERS; it.catalog.extras.daily = ten }
    @Test @Config(qualifiers = "w390dp-h1000dp-xhdpi") fun servicesSettings() = settingsPage("services", "services") {
        it.watchCountry = "IN"
        fun service(name: String, country: String, usual: Boolean) = com.pova.ui.data.StreamingService(name.hashCode(), name, country, usual)
        it.catalog.extras.services = listOf("Netflix", "Prime Video", "JioHotstar", "Apple TV", "SonyLIV", "ZEE5").map { name -> service(name, "IN", true) } +
            listOf(service("HBO Max", "US", true), service("Hulu", "US", true), service("Peacock", "US", false))
    }
    @Test fun premiumProfile() = screen("premium_profile", { fill(it) }) { ProfilePopup(it) }
    @Test fun premiumEditRows() = screen("premium_edit_rows", { fill(it) }) { ProfilePopup(it, startWithRows = true) }
    @Test fun premiumOptions() = screen("premium_options") {
        com.pova.ui.components.LongPressPopupContainer("Glass Reef", "2022 · Thriller · 1h 52m", "art:reef", {}, "Play" to {}, options(false, false), score = "★ 7.6")
    }

    @Test fun premiumDiscover() = screen("premium_discover", { fill(it) }) { SearchScreen(it) }
    @Test @Config(qualifiers = "w390dp-h2000dp-xhdpi") fun extrasWithSubtitles() = settingsPage("extras_subtitles", "extras") { it.subtitles.saveKey("0123456789abcdef") }
    @Test fun subtitlesInPlayer() = shoot("subtitles_in_player") {
        Box(Modifier.fillMaxSize().background(Color.Black).padding(24.dp)) {
            androidx.compose.foundation.layout.Column {
                com.pova.ui.screens.PlayerOption("Off", false) {}
                com.pova.ui.screens.PlayerOption("Import VTT / SRT") {}
                com.pova.ui.screens.PlayerOption("Find subtitles") {}
                com.pova.ui.screens.PlayerOption("English · Glass.Reef.2011.1080p.BluRay", true) {}
                com.pova.ui.screens.PlayerOption("English · Glass.Reef.2011.WEB · With sound notes") {}
                com.pova.ui.screens.PlayerOption("Telugu · Glass.Reef.2011.1080p.BluRay") {}
            }
        }
    }
    @Test fun discoverWithMicrophone() {
        val window = android.content.ComponentName("speech", "speech.Window")
        org.robolectric.Shadows.shadowOf(rule.activity.packageManager).run {
            addActivityIfNotPresent(window)
            addIntentFilterForActivity(window, android.content.IntentFilter(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply { addCategory(android.content.Intent.CATEGORY_DEFAULT) })
        }
        screen("discover_microphone", { fill(it) }) { SearchScreen(it) }
    }
    /** An add-on that calls everything "other": a show that is known as one is not here, and what nobody knows is said below. */
    @Test fun discoverMovies() = screen("discover_movies", { s ->
        fill(s); s.catalog.catalogRows.clear(); s.searchFilter = "Movies"
        val show = gallery[1].copy(type = "other")
        s.kinds.learn(show, true)
        s.kinds.learn(gallery[3].copy(type = "other"), null)
        s.catalog.catalogRows.add(CatalogRow("a:other:top", "Top", listOf(gallery[0], show, gallery[2], gallery[3].copy(type = "other"), gallery[4], gallery[5]).mapIndexed { n, it -> if (n % 2 == 0) it.copy(type = "movie") else if (n == 5) it.copy(type = "series") else it }))
    }) { SearchScreen(it) }
    @Test fun premiumSaved() = screen("premium_saved", { fill(it); it.currentTab = MainTab.LIBRARY; it.library.savedItems.addAll(gallery.drop(2)) }) { LibraryScreen(it) }
    @Test fun premiumUpcoming() = screen("premium_upcoming", { s ->
        fill(s)
        listOf(4 to "2026-05-14", 6 to "2026-05-15", 0 to "2026-05-18", 5 to "2026-05-21").forEach { (n, day) ->
            val show = gallery[n].copy(type = "series")
            s.library.savedItems.add(show)
            s.discover.upcoming.add(com.pova.ui.data.ComingUp("series:${show.id}", show.title, show.posterUrl, 2, 5, "Low Water", day))
        }
    }) { Box(Modifier.padding(horizontal = 18.dp, vertical = 40.dp)) { ComingSoon(it, java.time.LocalDate.of(2026, 5, 14)) } }
    /** The bar of the Library slides under a finger, as the dock does. */
    @Test fun libraryBarFollowsTheFinger() {
        val opened = mutableListOf<String>()
        var passes = 0
        val names = listOf("Saved", "Lists", "Upcoming", "Downloads")
        rule.setContent {
            PovaTheme(Color(0xFF48B861), PovaLook.ARTWORK, 1f) {
                var tab by androidx.compose.runtime.remember { mutableStateOf("Saved") }
                Box(Modifier.fillMaxSize().background(Color(0xFF07120A)).padding(18.dp)) {
                    com.pova.ui.components.SegmentTrack(names, tab, { it }, byWords = true, onPass = { passes++ }) { opened += it; tab = it }
                }
            }
        }
        val from = rule.onNodeWithText("Saved"); val middle = rule.onNodeWithText("Downloads")
        fun centre(node: androidx.compose.ui.test.SemanticsNodeInteraction) = node.fetchSemanticsNode().boundsInRoot.center
        val start = centre(from); val end = centre(middle)
        rule.onRoot().performTouchInput { down(start); repeat(20) { n -> moveTo(androidx.compose.ui.geometry.Offset(start.x + (end.x - start.x) * (n + 1) / 20, start.y)) } }
        rule.waitForIdle()
        assertEquals("nothing opens before the finger lets go", emptyList<String>(), opened.toList())
        assertEquals("one tap at each part on the way", 3, passes)
        rule.onRoot().captureRoboImage("src/test/screenshots/library_bar_held.png")
        rule.onRoot().performTouchInput { up() }
        rule.waitForIdle()
        assertEquals(listOf("Downloads"), opened.toList())
        // Pulled away from the bar: never mind.
        rule.onRoot().performTouchInput { down(end); moveTo(androidx.compose.ui.geometry.Offset(start.x, start.y)); moveTo(androidx.compose.ui.geometry.Offset(start.x, start.y + 600f)); up() }
        rule.waitForIdle()
        assertEquals(listOf("Downloads"), opened.toList())
        from.performClick()
        assertEquals("a tap still works", listOf("Downloads", "Saved"), opened.toList())
    }
    @Test fun premiumLists() = screen("premium_lists", { s ->
        fill(s); s.librarySubTab = "Lists"
        listOf("Weekend" to 0, "With family" to 3, "Scary nights" to 4).forEach { (name, from) ->
            val list = s.library.createList(name)!!
            gallery.drop(from).take(4).forEach { s.library.toggleInList(list, it) }
        }
    }) { LibraryScreen(it) }
    @Test fun premiumDownloads() {
        com.pova.ui.data.PovaDownloader.tasks.clear()
        fun task(n: Int, status: com.pova.ui.data.FastDownloadStatus, had: Long) = com.pova.ui.data.FastDownloadTask(
            "t$n", gallery[n].title, "Test", "p1", "https://a.test/$n", emptyMap(), "/none/$n", status, 2_800_000_000, had,
            about = com.pova.ui.data.DownloadAbout(gallery[n], gallery[n].id, "", null),
        )
        com.pova.ui.data.PovaDownloader.tasks.addAll(listOf(
            task(3, com.pova.ui.data.FastDownloadStatus.PAUSED, 1_800_000_000), task(1, com.pova.ui.data.FastDownloadStatus.COMPLETED, 2_800_000_000),
            task(2, com.pova.ui.data.FastDownloadStatus.COMPLETED, 2_800_000_000), task(4, com.pova.ui.data.FastDownloadStatus.COMPLETED, 2_800_000_000),
        ))
        try { screen("premium_downloads", { fill(it); it.librarySubTab = "Downloads" }) { LibraryScreen(it) } } finally { com.pova.ui.data.PovaDownloader.tasks.clear() }
    }

    /** A page with what an add-on would have told about the title. */
    private fun page(name: String, item: com.pova.ui.data.CatalogItem, meta: com.pova.ui.data.FullMeta) = screen(name, { fill(it) }) { s ->
        ContentDetailsScreen(item, s)
        androidx.compose.runtime.LaunchedEffect(Unit) {
            kotlinx.coroutines.delay(300)
            s.detailsMeta = meta
            s.details.isLoadingDetails = false
        }
    }
    private val cast = listOf("Leela", "Jonas", "Noor", "Tomas", "Ines").map { com.pova.ui.data.CastMember(it) }
    @Test fun premiumFilm() {
        val reef = gallery[2].copy(description = "A diver finds a drowned town that is not on any map, and somebody who has been waiting there.", rating = "7.6")
        page("premium_film", reef, com.pova.ui.data.FullMeta(reef, emptyList(), emptyList(), castMembers = cast, director = listOf("Mara Lind")))
    }
    @Test fun printedNameDoesNotShowThrough() {
        val item = gallery[5].copy(type = "series", backgroundUrl = PRINTED, year = "2026", rating = "5.8", description = "An accountant takes another name and is found all the same.")
        page("premium_printed_name", item, com.pova.ui.data.FullMeta(item, emptyList(), emptyList(), castMembers = cast))
    }
    private val pines get() = gallery[4].copy(type = "series", rating = "8.6")
    private val pinesEpisodes = listOf(4 to "The Ferryman", 5 to "Low Water", 6 to "A Lamp Left On", 7 to "Salt").mapIndexed { n, (nr, name) ->
        EpisodeItem("s2e$nr", name, 2, nr, thumbnail = "art:" + listOf("forest", "harbour", "city", "reef")[n], overview = "", released = "12 May 2026")
    } + EpisodeItem("s1e1", "Arrival", 1, 1, thumbnail = null, overview = "", released = "") + EpisodeItem("s0e1", "Behind the scenes", 0, 1, thumbnail = null, overview = "", released = "")
    @Test fun premiumSeries() {
        val item = pines.copy(lastEpisodeId = "s2e4", lastEpisodeLabel = "S2 · E4 · The Ferryman", positionMs = 1_600_000, durationMs = 2_700_000)
        screen("premium_series", { fill(it); it.library.continueWatching[0] = item }) { s ->
            ContentDetailsScreen(pines, s)
            androidx.compose.runtime.LaunchedEffect(Unit) {
                kotlinx.coroutines.delay(300)
                s.detailsMeta = com.pova.ui.data.FullMeta(pines, emptyList(), pinesEpisodes, castMembers = cast)
                s.details.isLoadingDetails = false
            }
        }
    }
    /** Phones with three buttons at the bottom: the list has to end above them. */
    @Test fun sourcesAboveButtons() = screen(
        "sources_above_buttons",
        { it.streamResults.addAll(List(24) { n -> sources[n % sources.size].copy(url = "https://x.test/$n.mkv") }); it.streamItem = gallery[1] },
    ) { state ->
        SourceSheet(state)
        val view = androidx.compose.ui.platform.LocalView.current
        androidx.compose.runtime.LaunchedEffect(Unit) {
            kotlinx.coroutines.delay(350)
            val buttons = androidx.core.view.WindowInsetsCompat.Builder()
                .setInsets(androidx.core.view.WindowInsetsCompat.Type.navigationBars(), androidx.core.graphics.Insets.of(0, 0, 0, 96)).build()
            androidx.core.view.ViewCompat.dispatchApplyWindowInsets(view.parent as android.view.View, buttons)
        }
    }
    @Test fun premiumSources() = screen("premium_sources", { it.streamResults.addAll(sources); it.streamItem = gallery[1] }) { SourceSheet(it) }

    @Composable private fun drawnPlayer(buttons: Boolean, over: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) = Box(Modifier.fillMaxSize()) {
        com.pova.ui.components.RealPosterImage(if (buttons) "art:reef" else "art:forest", "", Modifier.fillMaxSize())
        over()
    }
    @Test @Config(qualifiers = "w844dp-h390dp-land-xhdpi") fun premiumPlayer() = shoot("premium_player") {
        drawnPlayer(true) {
            com.pova.ui.player.PlayerCentre(true, androidx.compose.ui.focus.FocusRequester(), Modifier.align(androidx.compose.ui.Alignment.Center), onStep = {}) {}
            val icons = androidx.compose.material.icons.Icons.Rounded
            com.pova.ui.player.PlayerTitleRow(
                "Glass Reef", "1080p · Harbor · Ends 21:40", true,
                listOf(icons.Subtitles, icons.GraphicEq, icons.Speed, icons.HighQuality, icons.AspectRatio, icons.MoreHoriz).mapIndexed { n, icon -> com.pova.ui.player.PlayerButton("B$n", icon, text = "1.5×".takeIf { n == 2 }) {} },
                Modifier.align(androidx.compose.ui.Alignment.BottomCenter).padding(18.dp, 48.dp),
            )
        }
    }
    private fun solidPlayer(name: String, look: PovaLook, seed: Color) = shoot(name) {
        PovaTheme(seed, look, null) {
            drawnPlayer(true) {
                com.pova.ui.player.PlayerCentre(true, androidx.compose.ui.focus.FocusRequester(), Modifier.align(androidx.compose.ui.Alignment.Center), onStep = {}) {}
                val icons = androidx.compose.material.icons.Icons.Rounded
                com.pova.ui.player.PlayerTitleRow(
                    "Glass Reef", "1080p · Harbor · Ends 21:40", true,
                    listOf(icons.Subtitles, icons.GraphicEq, icons.Speed, icons.HighQuality, icons.AspectRatio, icons.MoreHoriz).mapIndexed { n, icon -> com.pova.ui.player.PlayerButton("B$n", icon, text = "1.5×".takeIf { n == 2 }) {} },
                    Modifier.align(androidx.compose.ui.Alignment.BottomCenter).padding(18.dp, 48.dp),
                )
            }
        }
    }
    @Test @Config(qualifiers = "w844dp-h390dp-land-xhdpi") fun solidMidnight() = solidPlayer("solid_midnight", PovaLook.MIDNIGHT, Color.White)
    @Test @Config(qualifiers = "w844dp-h390dp-land-xhdpi") fun solidArtwork() = solidPlayer("solid_artwork", PovaLook.ARTWORK, Color(0xFFE0A050))
    @Test @Config(qualifiers = "w844dp-h390dp-land-xhdpi") fun premiumNext() = shoot("premium_next") {
        drawnPlayer(false) {
            NextEpisodeCard(pinesEpisodes[1], null, 8, 0.7f, Modifier.align(androidx.compose.ui.Alignment.BottomEnd).padding(24.dp), onPlay = {}, onCancel = {})
        }
    }

    // ---- Profiles and settings

    private fun settle(state: PovaAppState, route: String? = null) {
        fill(state)
        fun addon(id: String, name: String, resources: List<String>, enabled: Boolean, vararg rows: String) = InstalledAddon(
            id, name, "Films and series from a test server.", "https://$id.test/manifest.json", "https://$id.test", "3.1.0", listOf("movie"), resources,
            rows.map { AddonCatalog("movie", it.lowercase(), it) }, enabled, configurable = true,
        )
        state.installedAddons.clear()
        state.installedAddons.addAll(listOf(
            addon("north", "North Catalog", listOf("catalog", "meta"), true, "Popular", "New", "Featured", "Classics"),
            addon("river", "River Streams", listOf("stream"), true), addon("lines", "Clear Lines", listOf("subtitles"), false),
        ))
        state.library.savedItems.addAll(gallery.drop(2))
        state.watchedKeys.addAll((1..64).map { "movie:w$it" })
        state.settingsSubRoute = route
    }
    private fun settingsPage(name: String, route: String?, act: (() -> Unit)? = null, more: (PovaAppState) -> Unit = {}) = screen("premium_$name", { settle(it, route); more(it) }, act = act) { SettingsScreen(it) }
    /** The private setters of a website, which only its server moves in the app. */
    private fun site(state: PovaAppState, site: com.pova.ui.data.Site, setter: String, value: Any) = state.sync.of(site).run { javaClass.declaredMethods.first { it.name == setter }.also { it.isAccessible = true }.invoke(this, value) }
    private fun PovaAppState.link(site: com.pova.ui.data.Site) = storage.saveString("${site.key}_access@${activeProfile.id}", "x")

    @Test fun premiumWho() = screen("premium_who", { settle(it) }) { WhoIsWatchingScreen(it, {}, {}) }
    @Test @Config(qualifiers = "w960dp-h540dp-land-television-xhdpi") fun premiumWhoTv() = tv("premium_who_tv", { settle(it) }, inset = false) { WhoIsWatchingScreen(it, {}, {}) }
    private fun PovaAppState.lock(n: Int, pin: String = "1234") = profilesModel.lock(profiles[n], pin)
    private fun see(text: String) = rule.onNodeWithText(text).assertExists()
    /** Frames, and what the main thread does between them. */
    private fun pass(ms: Long) {
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        repeat((ms / 16).toInt()) { rule.mainClock.advanceTimeByFrame(); org.robolectric.shadows.ShadowLooper.idleMainLooper() }
    }
    private fun who(name: String, prepare: (PovaAppState) -> Unit = {}, act: (PovaAppState) -> Unit) {
        lateinit var state: PovaAppState
        screen(name, { settle(it); faces(it); it.showWhoWatching = true; prepare(it); state = it }, act = { act(state) }) {
            if (it.showWhoWatching) WhoIsWatchingScreen(it, { it.showWhoWatching = false }, it::manageProfiles)
            PinQuestions(it)
        }
    }
    @Test fun whoCountsDown() = who("who_counts") { pass(4_000); see("Asha opens in 6 s"); assertTrue(it.showWhoWatching) }
    @Test fun whoInTheColoursOfAnother() = who("who_counts_ravi", { it.activeProfile = it.profiles[1] }) { pass(5_000); assertTrue(it.showWhoWatching) }
    @Test fun whoInAnotherTheme() = screen("who_midnight", { settle(it); faces(it) }, look = PovaLook.MIDNIGHT, glass = null) { WhoIsWatchingScreen(it, {}, {}) }
    @Test fun whoOpensByItself() = who("who_opened") { it.activeProfile = it.profiles[1]; pass(9_000); assertTrue(it.showWhoWatching); pass(2_500); assertFalse(it.showWhoWatching); assertEquals("Asha", it.activeProfile.name) }
    @Test fun whoStopsWhenTouched() = who("who_touched") {
        pass(2_000); rule.onNodeWithText("Who's watching?").performClick(); pass(15_000)
        see("Tap a face to start"); assertTrue(it.showWhoWatching)
        rule.onNodeWithText("Ravi").performClick(); pass(1_000)
        assertFalse(it.showWhoWatching); assertEquals("Ravi", it.activeProfile.name)
    }
    @Test fun whoNeverOpensALockedOne() = who("who_locked", { it.lock(0) }) { pass(15_000); see("Tap a face to start"); assertTrue(it.showWhoWatching) }
    @Test fun whoCanBeToldToWait() = who("who_waits", { it.profilesModel.opensItself = false }) { pass(15_000); assertTrue(it.showWhoWatching) }
    @Test fun whoAsksForThePin() = who("who_pin", { it.lock(0) }) {
        rule.onNodeWithText("Asha").performClick(); pass(300); see("Enter the PIN")
        repeat(4) { rule.onNodeWithText("9").performClick() }; pass(300)
        see("That is not the PIN. Try again"); assertTrue(it.showWhoWatching)
        listOf("1", "2").forEach { rule.onNodeWithText(it).performClick() }; pass(300)
    }
    @Test fun whoOpensWithThePin() = who("who_pin_right", { it.lock(0) }) {
        rule.onNodeWithText("Asha").performClick(); pass(300)
        "1234".forEach { rule.onNodeWithText("$it").performClick() }; pass(1_000)
        assertFalse(it.showWhoWatching); assertEquals(null, it.shell.pinAsked)
    }
    /** Somebody without a PIN may not make a PIN for grown-ups and open the others with it. */
    @Test fun theFirstGrownUpsPinTakesTheOthers() = who("who_grownups_guard", { it.lock(0) }) {
        it.activeProfile = it.profiles[1]; it.showWhoWatching = false; it.chooseGrownUpsPin(); pass(300)
        assertFalse(it.shell.choosingPin); assertEquals("Asha", it.shell.pinAsked?.person?.name)
        "1234".forEach { rule.onNodeWithText("$it").performClick() }; pass(300)
        assertTrue(it.shell.choosingPin)
    }
    @Test @Config(qualifiers = "w960dp-h540dp-land-television-xhdpi") fun whoPinTv() = tv("who_pin_tv", { settle(it); faces(it); it.showWhoWatching = true; it.lock(0); it.switchTo(it.profiles[0]) {} }, inset = false) { PinQuestions(it) }
    @Test @Config(qualifiers = "w390dp-h1000dp-xhdpi") fun profilesLocked() = settingsPage("profiles_locked", "profiles") { faces(it); it.lock(0) }
    @Test @Config(qualifiers = "w390dp-h960dp-xhdpi") fun profileEditLocked() = screen("profile_edit_locked", { settle(it, "profiles"); faces(it); it.lock(0) }) { SettingsScreen(it); ProfileEditor(it, it.profiles[0]) {} }
    @Test fun choosingAnOwnPin() = screen("pin_own", { settle(it); it.shell.choosingPinOf = it.profiles[0] }) { SettingsScreen(it); PinQuestions(it) }
    @Test fun premiumYourProfile() = settingsPage("your_profile", "account")
    @Test fun premiumProfiles() = settingsPage("profiles", "profiles") { it.profiles[2] = it.profiles[2].copy(kids = true) }
    private fun faces(state: PovaAppState) = listOf("astronaut", "fox", "rose").forEachIndexed { n, it ->
        state.profiles[n] = state.profiles[n].copy(picture = it)
        if (n == 0) state.activeProfile = state.profiles[0]
    }
    @Test fun facesWho() = screen("faces_who", { settle(it); faces(it) }, ) { WhoIsWatchingScreen(it, {}, {}) }
    @Test fun facesProfiles() = screen("faces_profiles", { settle(it, "profiles"); faces(it) }) { SettingsScreen(it) }
    @Test fun facesCard() = screen("faces_card", { fill(it); faces(it) }) { HomeScreen(it); ProfilePopup(it) }
    @Test fun facesEdit() = screen("faces_edit", { settle(it, "profiles"); faces(it) }) { SettingsScreen(it); ProfileEditor(it, it.profiles[1]) {} }
    @Test @Config(qualifiers = "w960dp-h540dp-land-television-xhdpi") fun facesEditTv() = tv("faces_edit_tv", { settle(it, "profiles"); faces(it) }) { SettingsScreen(it); ProfileEditor(it, it.profiles[0]) {} }
    private fun account(state: PovaAppState, setter: String, value: Any) = state.account.javaClass.declaredMethods.first { it.name == setter }.run { isAccessible = true; invoke(state.account, value) }
    @Test fun accountLogIn() = screen("account_login", { settle(it) }) { AccountScreen(it, 0) {} }
    @Test fun accountSignUp() = screen("account_signup", { settle(it) }, act = { rule.onNodeWithText("Sign up").performClick() }) { AccountScreen(it, 1) {} }
    @Test fun accountProblem() = screen("account_problem", { settle(it) }, act = { rule.onAllNodesWithText("Log in")[1].performClick() }) { AccountScreen(it, 4) {} }
    @Test @Config(qualifiers = "w360dp-h600dp-xhdpi") fun accountSmall() = screen("account_small", { settle(it) }) { AccountScreen(it, 2) {} }
    @Test @Config(qualifiers = "w960dp-h540dp-land-television-xhdpi") fun accountTv() = tv("account_tv", { settle(it) }, inset = false) { AccountScreen(it, 0) {} }
    @Test fun accountPageOut() = settingsPage("account_out", "login")
    @Test @Config(qualifiers = "w390dp-h1000dp-xhdpi") fun accountPageIn() = settingsPage("account_in", "login") { account(it, "setEmail", "asha@example.com"); account(it, "setLastSync", System.currentTimeMillis() - 300_000L) }
    @Test fun premiumProfileEdit() = screen("premium_profile_edit", { settle(it, "profiles") }) { SettingsScreen(it); ProfileEditor(it, it.profiles[1]) {} }
    @Test @Config(qualifiers = "w390dp-h1440dp-xhdpi") fun premiumSettings() = settingsPage("settings", null)
    @Test @Config(qualifiers = "w390dp-h1160dp-xhdpi") fun premiumAppearance() = settingsPage("appearance", "appearance")
    @Test @Config(qualifiers = "w390dp-h1160dp-xhdpi") fun premiumCustomColour() = screen("premium_custom_colour", { settle(it, "appearance") }, look = PovaLook.CUSTOM, seed = Color(0xFF3355FF)) { SettingsScreen(it) }
    @Test @Config(qualifiers = "w390dp-h1860dp-xhdpi") fun premiumLayout() = settingsPage("layout", "layout")
    @Test @Config(qualifiers = "w390dp-h1360dp-xhdpi") fun premiumHeroShows() = settingsPage("hero_shows", "hero") { it.heroTmdbFiltersRaw = "popular,in_theatres" }
    @Test @Config(qualifiers = "w390dp-h1000dp-xhdpi") fun premiumPlayback() = settingsPage("playback", "playback")
    @Test fun premiumSubtitles() = settingsPage("subtitles", "subtitles")
    @Test @Config(qualifiers = "w390dp-h1100dp-xhdpi") fun premiumAddons() = settingsPage("addons", "discovery")
    @Test @Config(qualifiers = "w390dp-h1000dp-xhdpi") fun premiumAddon() = settingsPage("addon", "addon:https://north.test/manifest.json")
    @Test fun premiumExtras() = settingsPage("extras", "extras")
    @Test @Config(qualifiers = "w390dp-h1100dp-xhdpi") fun extrasWithAKey() = settingsPage("extras_key", "extras") { it.watchCountry = "IN"; it.storage.saveString("daily_token", "key") }
    @Test @Config(qualifiers = "w390dp-h1320dp-xhdpi") fun licencesPage() = screen("licences", { it.settingsSubRoute = "licences" }, look = PovaLook.MIDNIGHT, glass = null) { SettingsScreen(it) }
    @Test fun licenceText() = screen("licence_text", { it.settingsSubRoute = "licence:GPL-3.0.txt" }, look = PovaLook.MIDNIGHT, glass = null, act = until("GNU GENERAL PUBLIC LICENSE")) { SettingsScreen(it) }
    @Test fun everyLicenceIsInTheApp() = licences.flatMap { it.files.asList() }.forEach {
        val text = java.io.File("src/main/assets/licenses/$it").readText()
        org.junit.Assert.assertTrue(it, licencePieces(text).size > 3)
        assertEquals("a word was lost in $it", text.split(Regex("\\s+")).filter(String::isNotEmpty), licencePieces(text).flatMap { p -> p.split(Regex("\\s+")) }.filter(String::isNotEmpty))
    }
    @Test fun premiumTrakt() = settingsPage("trakt", "trakt")
    @Test fun premiumTraktCode() = settingsPage("trakt_code", "trakt") { site(it, com.pova.ui.data.Site.TRAKT, "setCode", com.pova.ui.data.LinkCode("d", "7K2MQ9XA", "https://trakt.tv/activate", 60_000, 600_000)) }
    @Test fun premiumSimklKey() = settingsPage("simkl_key", "simkl") { it.sync.of(com.pova.ui.data.Site.SIMKL).saveKey("sample", "") }
    @Test fun premiumSimklCode() = settingsPage("simkl_code", "simkl") { site(it, com.pova.ui.data.Site.SIMKL, "setCode", com.pova.ui.data.LinkCode("d", "K7M2-Q4XB", "https://simkl.com/pin", 60_000, 600_000)) }
    @Test fun premiumSimklLinked() = settingsPage("simkl_linked", "simkl") { it.link(com.pova.ui.data.Site.SIMKL) }
    @Test fun premiumTraktLinked() = settingsPage("trakt_linked", "trakt") { it.link(com.pova.ui.data.Site.TRAKT) }
    @Test fun premiumTraktLeftOut() = settingsPage("trakt_left_out", "trakt") { s ->
        s.link(com.pova.ui.data.Site.TRAKT); s.storage.saveString("trakt_last@" + s.activeProfile.id, "1700000000000")
        s.library.savedItems.addAll(listOf(gallery[0].copy(id = "own1", type = "other"), gallery[2].copy(id = "own2", type = "other"), gallery[3].copy(id = "tt9")))
    }
    @Test fun premiumSync() = settingsPage("sync", "sync") { it.link(com.pova.ui.data.Site.TRAKT); it.link(com.pova.ui.data.Site.SIMKL) }
    @Test fun premiumSimkl() = settingsPage("simkl", "simkl")
    @Test fun premiumAniListLinked() = settingsPage("anilist_linked", "anilist") { it.storage.saveString("anilist_note@" + it.activeProfile.id, "SENT|Paper Lanterns"); it.link(com.pova.ui.data.Site.ANILIST) }
    @Test fun premiumAniList() = settingsPage("anilist", "anilist") { it.storage.saveString("anilist_id", "12345") }
    @Test fun premiumYou() = settingsPage("you", "account")
    @Test fun premiumYear() = settingsPage("year", "year", until("Nothing to look back on yet"))
    @Test fun premiumBackup() = settingsPage("backup", "backup")

    private fun shoot(
        name: String, look: PovaLook = PovaLook.ARTWORK, glass: Float? = 1f,
        seed: Color = Color(0xFF48B861), act: (() -> Unit)? = null, content: @Composable () -> Unit,
    ) {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            PovaTheme(seed, look, glass) {
                val overlays = remember { Overlays() }
                CompositionLocalProvider(LocalOverlays provides overlays) {
                    content()
                    OverlayHost(overlays)
                }
            }
        }
        rule.mainClock.advanceTimeBy(700)
        act?.let { it(); rule.mainClock.advanceTimeBy(700) }
        rule.onRoot().captureRoboImage(
            "src/test/screenshots/$name.png",
            RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.005f)),
        )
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

    private fun home(style: HeroStyle) {
        val storage = storage()
        storage.saveString("hero_style", style.name)
        shoot("home_${style.name.lowercase()}") {
            val state = rememberPovaAppState(storage)
            if (state.heroItems.isEmpty()) {
                state.catalog.heroItems.addAll((1..5).map { title("h$it", "Hero Number $it") })
                state.catalog.catalogRows.add(CatalogRow("a:movie:top", "Test · Top Movies", (1..8).map { title("m$it") }))
            }
            HomeScreen(state)
        }
    }

    @Test fun homeWide() = home(HeroStyle.WIDE)
    @Test fun homeTopDeck() = home(HeroStyle.TOP_DECK)
    @Test fun homeThree() = home(HeroStyle.THREE)

    @Test fun loadingHome() = shoot("home_loading") {
        Box(Modifier.fillMaxSize().background(LocalPovaColors.current.background).padding(top = 60.dp)) {
            HomeSkeleton(124.dp, 176.dp, showHero = true)
        }
    }

    @Test fun detailsActions() = shoot("details_actions") {
        Box(Modifier.background(LocalPovaColors.current.background).padding(20.dp)) {
            ActionRow(
                listOf(
                    PageAction(Icons.Rounded.Bookmark, "Saved", active = true) {},
                    PageAction(Icons.Rounded.Download, "Download") {},
                    PageAction(Icons.Rounded.Share, "Share") {},
                ),
            )
        }
    }

    /** A whole screen on the app's background, without a network. */
    private fun screen(
        name: String, prepare: (PovaAppState) -> Unit = {}, look: PovaLook = PovaLook.ARTWORK,
        glass: Float? = 1f, seed: Color = Color(0xFF48B861), act: (() -> Unit)? = null, content: @Composable (PovaAppState) -> Unit,
    ) {
        val storage = storage()
        storage.saveString("look", look.name)
        storage.saveBool("liquid_glass", glass != null)
        shoot(name, look, glass, seed, act) {
            val state = rememberPovaAppState(storage)
            remember { state.isOffline = true; prepare(state); true }
            Box(Modifier.fillMaxSize().pageBackdrop()) { content(state) }
        }
    }

    @Test fun library() = screen("library", { it.library.savedItems.addAll((1..4).map { n -> title("s$n") }) }) { LibraryScreen(it) }
    @Test fun settings() = screen("settings") { SettingsScreen(it) }
    @Test @Config(qualifiers = "w390dp-h1600dp-xhdpi") fun settingsWhole() = screen("settings_whole") { SettingsScreen(it) }
    @Test @Config(qualifiers = "w390dp-h1600dp-xhdpi") fun clearCacheAsks() = screen("settings_clear_cache", act = { rule.onNodeWithText("Clear").performClick() }) { SettingsScreen(it) }
    // What new people see: Midnight, without glass.
    @Test fun midnightSwitches() = screen("midnight_switches", { it.settingsSubRoute = "layout"; it.showHero = false }, look = PovaLook.MIDNIGHT, glass = null) { SettingsScreen(it) }
    @Test @Config(qualifiers = "w390dp-h1100dp-xhdpi") fun midnightSources() = screen("midnight_sources", { liveTv(it); it.settingsSubRoute = "discovery" }, look = PovaLook.MIDNIGHT, glass = null) { SettingsScreen(it) }
    @Test fun midnightHome() = screen("midnight_home", { fill(it) }, look = PovaLook.MIDNIGHT, glass = null) { HomeScreen(it) }
    @Test fun midnightLive() = screen("midnight_live", { liveTv(it) }, look = PovaLook.MIDNIGHT, glass = null, act = until("Evening Report", "Cup Final", "The Long Way Round", "Into the Pines")) { LiveScreen(it) }
    @Test fun midnightLibrary() = screen("midnight_library", { fill(it) }, look = PovaLook.MIDNIGHT, glass = null) { LibraryScreen(it) }
    @Test fun themeMidnight() = screen("theme_midnight", look = PovaLook.MIDNIGHT) { SettingsScreen(it) }
    @Test fun themeAurora() = screen("theme_aurora", look = PovaLook.AURORA) { SettingsScreen(it) }
    @Test fun themeEmber() = screen("theme_ember", look = PovaLook.EMBER) { SettingsScreen(it) }
    @Test fun themeFrost() = screen("theme_frost", look = PovaLook.FROST) { SettingsScreen(it) }
    @Test fun themeCustom() = screen("theme_custom", look = PovaLook.CUSTOM, seed = Color(0xFF3355FF)) { SettingsScreen(it) }
    private fun christmas(name: String, prepare: (PovaAppState) -> Unit, look: PovaLook, glass: Float? = 1f, content: @Composable (PovaAppState) -> Unit) =
        screen(name, { it.christmas = true; prepare(it) }, look, glass) { state ->
            androidx.compose.runtime.CompositionLocalProvider(com.pova.ui.components.LocalChristmas provides com.pova.ui.components.Christmas(isHere = true, isWanted = state.christmas)) { content(state) }
        }
    @Test fun christmasDeck() = christmas("christmas_deck", { fill(it) }, PovaLook.MIDNIGHT, glass = null) { HomeScreen(it) }
    @Test fun christmasFalling() = christmas("christmas_falling", { fill(it) }, PovaLook.MIDNIGHT, glass = null) {
        HomeScreen(it)
        val bottom = with(androidx.compose.ui.platform.LocalDensity.current) { 475.dp.toPx() }
        com.pova.ui.components.FallingFlakes(androidx.compose.runtime.remember { com.pova.ui.components.Snowfall().apply { seconds = 6f; strength = 1f; this.bottom = bottom } })
    }
    @Test fun christmasWide() = christmas("christmas_wide", { fill(it, HeroStyle.WIDE) }, PovaLook.AURORA) { HomeScreen(it) }
    @Test fun christmasThree() = christmas("christmas_three", { fill(it, HeroStyle.THREE) }, PovaLook.FROST) { HomeScreen(it) }
    @Test fun christmasArtwork() = christmas("christmas_artwork", { fill(it) }, PovaLook.ARTWORK) { HomeScreen(it) }
    @Test fun christmasSettings() = christmas("christmas_settings", {}, PovaLook.EMBER) { SettingsScreen(it) }
    @Test @Config(qualifiers = "w390dp-h1160dp-xhdpi") fun christmasSwitch() = christmas("christmas_switch", { it.settingsSubRoute = "appearance" }, PovaLook.CUSTOM) { SettingsScreen(it) }
    @Test fun glassOff() = screen("glass_off", glass = null) { SettingsScreen(it) }
    @Test fun sourceSheet() = screen("source_sheet", { it.streamResults.addAll(sources); it.streamItem = title("m1", "A Quiet Harbour") }) {
        SourceSheet(it)
    }
    @Test fun channelSources() = screen("source_sheet_channel", { it.streamResults.addAll(sources); it.streamItem = title("m1", "Nova News").copy(type = "tv") }) {
        SourceSheet(it)
    }
    @Test fun question() = shoot("question") {
        GlassQuestion("Delete Asha?", "This removes the profile from your device.", "Delete", {}, {})
    }
    @Test fun menu() = shoot("menu") {
        Box(Modifier.offset(200.dp, 80.dp).size(120.dp, 40.dp).background(Color.DarkGray)) {
            GlassMenu(true, {}, listOf("By quality", "Largest first", "Most shared"), "By quality", { it }) {}
        }
    }
    @Test fun settingsLayout() = screen("settings_layout", { it.settingsSubRoute = "layout" }) { SettingsScreen(it) }
    @Test fun settingsPlayback() = screen("settings_playback", { it.settingsSubRoute = "playback" }) { SettingsScreen(it) }
    @Test fun settingsSources() = screen("settings_sources", { it.settingsSubRoute = "discovery" }) { SettingsScreen(it) }
    @Test fun search() = screen("search", { fill(it) }) { SearchScreen(it) }
    @Test fun details() = screen("details") { ContentDetailsScreen(title("m1", "A Quiet Harbour"), it) }

    private val sources = listOf(
        StreamSource("Vault 4K", "A.Quiet.Harbour.2024.2160p.NF.WEB-DL.DV.HDR10.TrueHD.Atmos.HEVC 18.4 GB 👤 142 cached", "https://x/1.mkv", "Vault"),
        StreamSource("Vault 4K", "A.Quiet.Harbour.2024.2160p.BluRay.REMUX.HDR10.DTS-HD 54.1 GB 👤 31", "https://x/2.mkv", "Vault"),
        StreamSource("Harbor 1080p", "A Quiet Harbour 1080p AMZN WEB-DL DDP5.1 x264 4.2 GB 👤 210 Hindi English", "https://x/3.mkv", "Harbor"),
        StreamSource("Harbor 1080p", "A Quiet Harbour 1080p WEBRip AAC 1.9 GB 👤 12", "https://x/4.mkv", "Harbor"),
        StreamSource("Harbor 720p", "A Quiet Harbour 720p 900 MB", "https://x/5.mkv", "Harbor"),
        StreamSource("Lantern", "Direct link", "https://x/6.mp4", "Lantern"),
    )

    @Test fun sourcePicker() = screen("sources", { it.streamResults.addAll(sources) }) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 40.dp)) {
            SourceList(it, LocalPovaColors.current.accent, false, Modifier.weight(1f)) {}
        }
    }

    @Test fun sourcePickerInPlayer() = screen("sources_in_player", { it.streamResults.addAll(sources) }) {
        Column(Modifier.width(340.dp).padding(horizontal = 12.dp, vertical = 40.dp)) {
            SourceList(it, LocalPovaColors.current.accent, true, Modifier.weight(1f)) {}
        }
    }

    /** The dock as it looks where nothing can be captured behind it. */
    @Test fun dock() = shoot("dock") {
        Box(Modifier.background(Brush.horizontalGradient(listOf(Color(0xFFE04A6A), Color(0xFFE79A3C), Color(0xFF2FA7A0)))).padding(vertical = 24.dp)) {
            PovaBottomBar(MainTab.HOME, showLabels = true, onSelect = {})
        }
    }

    // New in 1.7
    @Test fun dockWithLive() = shoot("dock_live") {
        Box(Modifier.background(Brush.horizontalGradient(listOf(Color(0xFFE04A6A), Color(0xFFE79A3C), Color(0xFF2FA7A0)))).padding(vertical = 24.dp)) {
            PovaBottomBar(MainTab.LIVE, showLabels = true, onSelect = {}, showLive = true)
        }
    }
    @Test fun rowsMedium() = screen("corners_medium", { fill(it); it.showHero = false; it.cardCorners = com.pova.ui.model.CardCorners.MEDIUM }) { corners(it) { HomeScreen(it) } }
    @Test fun rowsSoft() = screen("corners_soft", { fill(it); it.showHero = false; it.cardCorners = com.pova.ui.model.CardCorners.SOFT; it.rowStyle = com.pova.ui.model.RowStyle.FRAMED }, act = colours) { corners(it) { HomeScreen(it) } }
    @Composable private fun corners(state: PovaAppState, content: @Composable () -> Unit) =
        CompositionLocalProvider(com.pova.ui.theme.LocalCardCorners provides state.cardCorners, content = content)
    /** Three whole posters next to each other, on a narrow phone too. */
    private fun compact(name: String, style: com.pova.ui.model.RowStyle) = screen(name, { fill(it); it.showHero = false; it.showCwRow = false; it.rowStyle = style; it.posterSize = com.pova.ui.model.PosterSize.COMPACT }, act = if (style == com.pova.ui.model.RowStyle.FRAMED) colours else null) { HomeScreen(it) }
    @Test @Config(qualifiers = "w357dp-h800dp-xhdpi") fun compactRows() = compact("compact_rows", com.pova.ui.model.RowStyle.NAMED)
    @Test @Config(qualifiers = "w357dp-h800dp-xhdpi") fun compactFramed() = compact("compact_framed", com.pova.ui.model.RowStyle.FRAMED)
    @Test @Config(qualifiers = "w357dp-h800dp-xhdpi") fun compactMiddle() = compact("compact_middle", com.pova.ui.model.RowStyle.MIDDLE)
    @Test @Config(qualifiers = "w390dp-h800dp-xhdpi") fun dockNamesFit() {
        rule.setContent { PovaTheme(Color(0xFF48B861), PovaLook.ARTWORK, 1f) { Box(Modifier.width(357.dp)) { com.pova.ui.components.PovaBottomBar(com.pova.ui.model.MainTab.SETTINGS, true, {}, showLive = true) } } }
        val results = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        rule.onNodeWithText("Settings", useUnmergedTree = true).fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action!!(results)
        val name = results.single()
        val needs = name.multiParagraph.maxIntrinsicWidth
        assertTrue("Settings is cut off: it has ${name.size.width} and needs $needs", name.size.width >= needs - 1)
    }
    /** A channel of an add-on: no time bar, nothing to skip, and no list of channels. */
    @Test @Config(qualifiers = "w806dp-h360dp-land-xhdpi") fun addonChannel() = shoot("live_addon") {
        drawnPlayer(true) {
            com.pova.ui.player.PlayerCentre(true, androidx.compose.ui.focus.FocusRequester(), Modifier.align(androidx.compose.ui.Alignment.Center), steps = false, onStep = {}) {}
            val icons = androidx.compose.material.icons.Icons.Rounded
            com.pova.ui.player.PlayerTitleRow(
                "Nova News", "1080p · Harbor", true, listOf(icons.Subtitles, icons.GraphicEq, icons.HighQuality, icons.AspectRatio, icons.MoreHoriz).map { com.pova.ui.player.PlayerButton("B", it) {} },
                Modifier.align(androidx.compose.ui.Alignment.BottomCenter).padding(18.dp), onAir = true,
            )
        }
    }
    @Test @Config(qualifiers = "w806dp-h360dp-land-xhdpi") fun channelProblem() = screen("live_problem", { liveTv(it) }) { s ->
        remember { s.live.play(s.live.channels[2]); s.activePlayer = null; true }
        com.pova.ui.player.PlayerProblem(
            "This channel does not play", com.pova.ui.player.problemWords(com.pova.ui.player.FailureKind.SOURCE, true), "Other channels",
            { com.pova.ui.player.ChannelHead(s.live, s.live.channels[2], it) }, {}, {}, {},
        )
    }
    /** The next page never comes, so the loading sign is always there. An address that does not exist fails sooner or later. */
    @Test fun seeAll() {
        val silent = okhttp3.mockwebserver.MockWebServer().apply { start() }
        val url = silent.url("/").toString().removeSuffix("/")
        try {
            screen("see_all", { state ->
                fill(state)
                state.installedAddons[0] = state.installedAddons[0].copy(baseUrl = url)
                state.catalog.catalogRows[0] = state.catalog.catalogRows[0].let { row -> row.copy(items = row.items.map { it.copy(addonBaseUrl = url) }) }
            }) { CategoryGridScreen(it.catalogRows[0], it) }
        } finally { silent.shutdown() }
    }

    private val evening = java.time.LocalDateTime.of(2026, 3, 14, 21, 12).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
    /** Eight channels, what is on them tonight, and a playlist they came from. */
    private fun liveTv(state: PovaAppState) {
        val names = listOf("Nova News" to "News", "Sport One" to "Sports", "Cine Gold" to "Movies", "Wild Planet" to "Documentaries", "Kido" to "Kids", "Taste TV" to "Food", "Muze" to "Music", "Globe HD" to "Documentaries")
        val channels = names.map { (name, group) -> com.pova.ui.data.LiveChannel("pl|$name", "pl", name, group, null, "https://tv.test/$name.m3u8", emptyMap(), name) }
        val evenings = listOf(
            listOf("Evening Report" to 30, "World Tonight" to 45, "Late Desk" to 60), listOf("Cup Final" to 60, "Match Talk" to 60), listOf("The Long Way Round" to 50, "Saffron Sky" to 100),
            listOf("Into the Pines" to 30, "Deep Reef" to 60), listOf("Pip" to 15, "Moon Bus" to 30, "Tiny Tales" to 60), listOf("Street Kitchens" to 45, "Slow Bakes" to 45), listOf("Live Lounge" to 60, "Night Mix" to 90),
        )
        val nine = evening - 12 * 60_000L
        runBlocking {
            com.pova.ui.data.db.LiveDatabase.open(ApplicationProvider.getApplicationContext()).run {
                evenings.forEachIndexed { n, shows ->
                    var start = nine
                    live().putProgrammes(shows.map { (title, minutes) ->
                        com.pova.ui.data.db.ProgrammeEntity("pl", names[n].first, start, start + minutes * 60_000L, title, "", null).also { start = it.end }
                    })
                }
                close()
            }
        }
        fun put(setter: String, value: Any) = state.live.javaClass.declaredMethods.first { it.name == setter }.run { isAccessible = true; invoke(state.live, value) }
        put("setPlaylists", listOf(com.pova.ui.data.Playlist("pl", "City Cable", "https://tv.test/list.m3u", foundGuide = "https://tv.test/guide.xml", channels = 248, groups = 12, updatedAt = evening)))
        runBlocking { state.live.setChannels(channels) }
        state.live.time = { evening }
        state.live.now = evening
        listOf(0, 1, 2, 4).forEach { state.live.toggleFavourite(channels[it]) }
        state.live.play(channels[3]); state.activePlayer = null
    }
    /** What comes from the database comes on threads of its own, and on a busy machine that takes a while: so wait for what should be there. */
    private fun until(vararg texts: String): () -> Unit = {
        val end = System.currentTimeMillis() + 15_000
        fun missing() = texts.filter { rule.onAllNodesWithText(it, substring = true).fetchSemanticsNodes().isEmpty() }
        do { Thread.sleep(25); org.robolectric.shadows.ShadowLooper.idleMainLooper(); rule.mainClock.advanceTimeBy(50) } while (missing().isNotEmpty() && System.currentTimeMillis() < end)
        assertEquals("never appeared", emptyList<String>(), missing())
        rule.mainClock.advanceTimeBy(600)
    }
    /** Frames take the colour of their picture, which is worked out on threads of its own. */
    private val colours: () -> Unit = {
        val end = System.currentTimeMillis() + 15_000
        fun missing() = listOf("dunes", "reef", "space", "rose", "road", "city", "forest").filter { povaPictureColours["art:$it"] == null }
        do { Thread.sleep(25); org.robolectric.shadows.ShadowLooper.idleMainLooper(); rule.mainClock.advanceTimeBy(50) } while (missing().isNotEmpty() && System.currentTimeMillis() < end)
        assertEquals("no colour", emptyList<String>(), missing())
        rule.mainClock.advanceTimeBy(600)
    }
    private val programmes: () -> Unit = { repeat(12) { Thread.sleep(25); org.robolectric.shadows.ShadowLooper.idleMainLooper(); rule.mainClock.advanceTimeBy(50) } }
    @Test fun liveChannels() = screen("live_channels", { liveTv(it) }, act = until("Evening Report", "Cup Final", "The Long Way Round", "Into the Pines")) { LiveScreen(it) }
    @Test fun liveGroup() = screen("live_group", { liveTv(it); it.live.group = "Documentaries" }, act = until("Into the Pines")) { LiveScreen(it) }
    @Test fun liveGuide() = screen("live_guide", { liveTv(it); it.live.showGuide = true }, act = until("Evening Report", "Cup Final", "The Long Way Round", "Into the Pines", "Pip", "Street Kitchens", "Live Lounge", "No programme information")) { LiveScreen(it) }
    @Test fun livePlaylists() = screen("live_playlists", { settle(it, "live"); liveTv(it) }) { SettingsScreen(it) }
    @Test @Config(qualifiers = "w960dp-h540dp-land-television-xhdpi") fun liveTelevision() = screen("live_tv", { liveTv(it) }, act = until("Into the Pines")) { s -> com.pova.ui.components.TvSupport(true) { LiveScreen(s) } }
    @Test fun liveTelugu() = speaking(com.pova.ui.data.AppLanguage.TELUGU) { screen("live_telugu", { liveTv(it) }, act = until("Evening Report", "Cup Final", "The Long Way Round", "Into the Pines")) { LiveScreen(it) } }
    @Test @Config(qualifiers = "w844dp-h390dp-land-xhdpi") fun livePlayer() = screen("live_player", { liveTv(it) }, act = until("The Long Way Round")) { s ->
        drawnPlayer(true) {
            val channel = s.live.channels[2]
            remember { s.live.play(channel); s.activePlayer = null; true }
            com.pova.ui.player.ChannelHead(s.live, channel, Modifier.padding(start = 70.dp, top = 12.dp))
            com.pova.ui.player.PlayerCentre(true, androidx.compose.ui.focus.FocusRequester(), Modifier.align(androidx.compose.ui.Alignment.Center), channels = true, onStep = {}) {}
            val icons = androidx.compose.material.icons.Icons.Rounded
            com.pova.ui.player.ChannelFoot(
                s.live, channel, true, Modifier.align(androidx.compose.ui.Alignment.BottomCenter).padding(18.dp),
                listOf(icons.Subtitles, icons.GraphicEq, icons.AspectRatio, icons.MoreHoriz).map { com.pova.ui.player.PlayerButton("B", it) {} }, false,
            ) {}
        }
    }
    @Test @Config(qualifiers = "w844dp-h390dp-land-xhdpi") fun liveList() = screen("live_list", { liveTv(it) }, act = until("Evening Report", "Cup Final")) { s ->
        drawnPlayer(true) {
            Box(Modifier.align(androidx.compose.ui.Alignment.CenterEnd).width(370.dp).padding(14.dp)) { com.pova.ui.player.ChannelList(s.live, s.live.channels[2]) }
        }
    }
    /** No name is written on a poster any more, so it has to be there for those who listen, next to the rating. */
    @Test fun postersSayTheirName() {
        lateinit var state: PovaAppState
        val storage = storage()
        rule.setContent {
            PovaTheme(Color(0xFF48B861), PovaLook.ARTWORK, null) {
                state = rememberPovaAppState(storage)
                androidx.compose.foundation.layout.Column { PosterTile(state, films[0]); PosterTile(state, films[1].copy(rating = "")) }
            }
        }
        // The name is on the picture, or written on the card when the picture does not load.
        fun named(name: String) = androidx.compose.ui.test.hasContentDescription(name) or androidx.compose.ui.test.hasText(name)
        rule.onNode(named(films[0].title) and androidx.compose.ui.test.hasStateDescription("★ " + films[0].rating)).assertExists()
        rule.onNode(named(films[1].title)).assertExists()
    }
    /** The real player with a channel: it changes channels, says so when one does not play, and leaves no trace in Continue Watching. */
    @Test @Config(qualifiers = "w844dp-h390dp-land-xhdpi") fun watchingAChannel() {
        lateinit var state: PovaAppState
        val storage = storage()
        rule.mainClock.autoAdvance = false
        rule.setContent {
            PovaTheme(Color(0xFF48B861), PovaLook.ARTWORK, null) {
                state = rememberPovaAppState(storage)
                remember { liveTv(state); true }
                com.pova.ui.player.PovaPlayerHost(state)
            }
        }
        fun playing() = state.live.channelOf(state.activePlayer!!)!!.name
        rule.runOnUiThread { state.live.play(state.live.channels[7]) }
        programmes()
        rule.onAllNodesWithText("Globe HD").fetchSemanticsNodes().let { org.junit.Assert.assertTrue("the start screen names the channel", it.isNotEmpty()) }
        rule.runOnUiThread { state.live.step(state.live.channels[7], 1) }; programmes()
        assertEquals("after the last comes the first", "Nova News", playing())
        rule.runOnUiThread { state.live.step(state.live.channels[0], -1) }; programmes()
        assertEquals("Globe HD", playing())
        rule.runOnUiThread { state.live.play(state.live.favourites[0], state.live.favourites) }; programmes()
        assertEquals(1 to 4, state.live.placeOf(state.live.channels[0]))
        rule.runOnUiThread { state.activePlayer = null }; programmes()
        assertEquals(0, state.library.continueWatching.size)
        assertEquals("Nova News", state.live.last?.name)
        rule.runOnUiThread { state.activeProfile = state.activeProfile.copy(kids = true) }
        org.junit.Assert.assertFalse("not for kids", state.hasLive)
    }
    private fun starting(item: com.pova.ui.data.CatalogItem) = com.pova.ui.model.PlayerSession(item, "v", "Season 2 · Episode 4", com.pova.ui.data.StreamSource("Harbor", "x", "https://s.test/v.mp4", "Harbor"))
    @Test @Config(qualifiers = "w844dp-h390dp-land-xhdpi") fun startLogo() = shoot("start_logo") { com.pova.ui.player.StartScreen(starting(gallery[4].withLogo()), null, "Season 2 · Episode 4", "Harbor") }
    @Test @Config(qualifiers = "w844dp-h390dp-land-xhdpi") fun startName() = shoot("start_name") { com.pova.ui.player.StartScreen(starting(gallery[6]), null, null, "Harbor") }
    @Test @Config(qualifiers = "w844dp-h390dp-land-xhdpi") fun startChannel() = screen("start_channel", { liveTv(it) }) { com.pova.ui.player.StartScreen(starting(gallery[6]), it.live.channels[2], null, "Movies") }

    // New in 1.4
    private val films = listOf(
        "A Quiet Harbour" to listOf("Comedy", "Family"), "Paper Hearts" to listOf("Romance", "Comedy"), "Glass Reef" to listOf("Thriller"),
        "Saffron Sky" to listOf("Comedy", "Drama"), "North of Noon" to listOf("Family"), "The Long Way Round" to listOf("Comedy"),
    ).mapIndexed { n, (name, genres) ->
        title("m$n", name).copy(genres = genres, year = "202$n", rating = "${8 - n / 2}.$n", runtime = "1h ${20 + n}m", description = "A small town, a long summer and one letter that changes everything.")
    }
    private val tonight: (PovaAppState) -> Unit = { it.catalog.catalogRows.add(CatalogRow("a:movie:top", "Top", films)) }
    private val series = title("s1", "Lanterns").copy(type = "series")
    private fun lists(state: PovaAppState) = state.library.run {
        val weekend = createList("Weekend")!!
        films.take(4).forEach { toggleInList(weekend, it) }
        Thread.sleep(3) // Lists are numbered by the clock.
        toggleInList(createList("With family")!!, films[4])
    }

    @Test fun pickForMe() = screen("pick_for_me", { tonight(it); it.discover.pickAgain(films.take(1), films.take(1), emptyList(), emptySet()) }) {
        SearchScreen(it); PickSheet(it)
    }
    @Test fun pickForMeLogo() = screen("pick_for_me_logo", { s ->
        fill(s)
        val one = gallery[1].withLogo().copy(description = "A small town, a long summer and one letter that changes everything.")
        s.discover.pickAgain(listOf(one), emptyList(), emptyList(), emptySet())
    }) { SearchScreen(it); PickSheet(it) }
    @Test fun pickForMeLongName() = screen("pick_for_me_long", { s ->
        fill(s)
        val long = gallery[2].copy(title = "The Remarkable Summer of the Lighthouse Keeper and Her Two Brothers", description = "")
        s.discover.pickAgain(listOf(long), listOf(long), emptyList(), emptySet())
    }) { SearchScreen(it); PickSheet(it) }
    @Test fun movieNight() = screen("movie_night", { tonight(it); it.discover.mood = com.pova.ui.data.Mood.LAUGH; it.discover.time = com.pova.ui.data.TimeLeft.SHORT }) { MovieNightScreen(it) }
    @Test fun movieNightLooking() = screen("movie_night_looking", { it.isLoadingHome = true }) { MovieNightScreen(it) }
    /** It said "0 films fit" for a moment, and then they were all there. */
    @Test fun movieNightNeverSaysZeroWhileItLooks() {
        val storage = storage()
        lateinit var state: PovaAppState
        var open by mutableStateOf(true)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            state = rememberPovaAppState(storage)
            remember { state.isOffline = true; state.isLoadingHome = true; true }
            PovaTheme(Color(0xFF48B861)) { if (open) MovieNightScreen(state) else HelpMeChoose(state) }
        }
        fun pass(ms: Int) = repeat(ms / 50) { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.mainClock.advanceTimeBy(50); Thread.sleep(5) }
        fun there(text: String) = rule.onAllNodes(androidx.compose.ui.test.hasText(text)).fetchSemanticsNodes().isNotEmpty()
        assertTrue("the first moment", there("Finding films…") && !there("0 films fit"))
        pass(600)
        assertTrue("Home still loads", there("Finding films…") && !there("0 films fit") && !there("Nothing fits yet"))
        rule.runOnUiThread { state.isLoadingHome = false }
        pass(300)
        assertTrue("really nothing", there("0 films fit") && there("Nothing fits yet"))
        rule.runOnUiThread { open = false; tonight(state) }
        pass(600)
        rule.runOnUiThread { open = true }
        // The very first time the page is drawn.
        repeat(40) { if (!there("How much time do you have?")) { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.mainClock.advanceTimeByFrame() } }
        assertTrue("it opened", there("How much time do you have?"))
        assertTrue("ready when it opens", there("${films.size} films fit"))
    }
    @Test fun calendar() = screen("calendar", {
        it.library.savedItems.add(series)
        it.discover.upcoming.clear()
        listOf("2026-05-14" to 4, "2026-05-15" to 5, "2026-05-21" to 6, "2026-05-28" to 7).forEach { (day, n) ->
            it.discover.upcoming.add(com.pova.ui.data.ComingUp("series:s1", "Lanterns", null, 2, n, "Chapter $n", day))
        }
    }) { Box(Modifier.padding(horizontal = 18.dp, vertical = 40.dp)) { ComingSoon(it, java.time.LocalDate.of(2026, 5, 14)) } }
    @Test fun ownLists() = screen("lists", { lists(it); it.librarySubTab = "Lists" }) { LibraryScreen(it) }
    @Test fun addToList() = screen("add_to_list", { lists(it) }) { ListsSheet(it, films[0]) }
    @Test fun choosingAPin() = screen("pin", { it.shell.choosingPin = true }) { SettingsScreen(it); PinQuestions(it) }
    @Test fun kidsHome() = screen("kids_home", {
        tonight(it)
        val kid = com.pova.ui.model.UserProfile("k", "Mia", "M", Color(0xFFF59E0B), kids = true)
        it.profiles.add(kid)
        it.activeProfile = kid
        assertEquals(listOf("A Quiet Harbour", "North of Noon"), it.heroItems.map { hero -> hero.title })
        assertEquals(2, it.catalogRows.single().items.size)
    }) { HomeScreen(it) }
    @Test fun profilesPage() = screen("settings_profiles", { it.settingsSubRoute = "profiles" }) { SettingsScreen(it) }
    @Test fun traktPage() = screen("settings_trakt", { it.settingsSubRoute = "trakt" }) { SettingsScreen(it) }
    @Test fun actor() = screen("actor") { ActorScreen(it, com.pova.ui.data.CastMember("Ada Reed", "Captain Holm")) }

    private fun speaking(language: com.pova.ui.data.AppLanguage, what: () -> Unit) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        com.pova.ui.data.Lang.use(context, language)
        try { what() } finally { com.pova.ui.data.Lang.use(context, com.pova.ui.data.AppLanguage.ENGLISH) }
    }
    @Test fun hindiSettings() = speaking(com.pova.ui.data.AppLanguage.HINDI) { screen("hindi_settings") { SettingsScreen(it) } }
    @Test fun hindiDetails() = speaking(com.pova.ui.data.AppLanguage.HINDI) { screen("hindi_details") { ContentDetailsScreen(title("m1", "A Quiet Harbour"), it) } }
    @Test fun teluguMovieNight() = speaking(com.pova.ui.data.AppLanguage.TELUGU) { screen("telugu_movie_night", tonight) { MovieNightScreen(it) } }
    @Test fun teluguLibrary() = speaking(com.pova.ui.data.AppLanguage.TELUGU) { screen("telugu_library", { lists(it); it.librarySubTab = "Lists" }) { LibraryScreen(it) } }
    @Test fun teluguHome() = speaking(com.pova.ui.data.AppLanguage.TELUGU) { screen("telugu_home", tonight) { HomeScreen(it) } }

    /** A television, with the bar on the left and something chosen by the remote. */
    private fun tv(name: String, prepare: (PovaAppState) -> Unit = {}, inset: Boolean = true, content: @Composable (PovaAppState) -> Unit) = screen(name, prepare) { state ->
        com.pova.ui.components.TvSupport(true) { Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().padding(start = if (inset) com.pova.ui.components.TvRailSpace else 0.dp)) { content(state) }
            com.pova.ui.components.PovaSideRail(state.currentTab, {}, Modifier.align(androidx.compose.ui.Alignment.CenterStart))
        } }
    }
    private val tvHeroes: (PovaAppState) -> Unit = { tonight(it); it.catalog.heroItems.addAll(films) }
    @Test @Config(qualifiers = "w960dp-h540dp-land-television-xhdpi") fun tvHome() = tv("tv_home", tvHeroes, inset = false) { HomeScreen(it) }
    @Test @Config(qualifiers = "w960dp-h540dp-land-television-xhdpi") fun tvSettings() = tv("tv_settings") { SettingsScreen(it) }
    @Test @Config(qualifiers = "w960dp-h540dp-land-television-xhdpi") fun tvLibrary() = tv("tv_library", { it.currentTab = MainTab.LIBRARY; it.library.savedItems.addAll(films) }) { LibraryScreen(it) }
    @Test @Config(qualifiers = "w960dp-h540dp-land-television-xhdpi") fun tvDetails() = screen("tv_details") { s -> com.pova.ui.components.TvSupport(true) { ContentDetailsScreen(films[0], s) } }

    private fun options(saved: Boolean, resume: Boolean) = listOfNotNull(
        com.pova.ui.components.PopupAction("Details", androidx.compose.material.icons.Icons.Rounded.Info) {},
        com.pova.ui.components.PopupAction(if (saved) "Saved" else "Save", androidx.compose.material.icons.Icons.Rounded.BookmarkBorder, saved) {},
        com.pova.ui.components.PopupAction(if (resume) "Watched" else "Share", androidx.compose.material.icons.Icons.Rounded.CheckCircle) {},
    )
    @Test fun optionsResume() = screen("options_resume") {
        com.pova.ui.components.LongPressPopupContainer("Harbour Lights", "S1 E1 · Chapter 1 · 7m left", null, {}, "Resume" to {}, options(false, true), 0.36f, "Remove from Continue Watching", {})
    }
    @Test fun optionsPoster() = screen("options_poster") {
        com.pova.ui.components.LongPressPopupContainer("The Long Way Round", "2021 · Drama · Mystery", null, {}, "Play" to {}, options(true, false))
    }
    private val nextUp = EpisodeItem("e2", "The Lighthouse Keeper", 1, 2, thumbnail = null, overview = "", released = "")

    @Test @Config(qualifiers = "w844dp-h390dp-land-xhdpi")
    fun nextEpisodeCard() = shoot("next_episode") {
        Box(Modifier.background(Color(0xFF20303A)).padding(24.dp)) { NextEpisodeCard(nextUp, null, 12, 0.6f, onPlay = {}, onCancel = {}) }
    }

    @Test fun yearCard() = shoot("year") {
        Box(Modifier.background(LocalPovaColors.current.background).padding(20.dp)) {
            YearCard(
                YearSummary(
                    2026, 187 * 3_600_000L + 1_200_000L, 64, listOf("Drama" to .6f, "Science fiction" to .4f, "Comedy" to .2f),
                    listOf("Paper Hearts", "Saffron Sky", "Glass Reef").map { Favourite(it, null, 40_000_000L) }, 11,
                ),
            )
        }
    }

    @Test @Config(qualifiers = "w1280dp-h800dp-land-mdpi")
    fun tabletSettings() = screen("tablet_settings") { SettingsScreen(it) }
    @Test @Config(qualifiers = "w1280dp-h800dp-land-mdpi")
    fun tabletDetails() = screen("tablet_details") { ContentDetailsScreen(title("m1", "A Quiet Harbour"), it) }
    @Test @Config(qualifiers = "w1280dp-h800dp-land-mdpi")
    fun tabletSearch() = screen("tablet_search", { it.isOffline = false; it.catalog.catalogRows.add(CatalogRow("a:movie:top", "Top", (1..20).map { n -> title("m$n") })) }) { SearchScreen(it) }

    /** Growing out of a poster, arriving, and shrinking back: one strip of moments. */
    @Test @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun posterFlight() {
        val flight = PosterFlight()
        var open by mutableStateOf<String?>(null)
        val spot = PosterSpot()
        rule.mainClock.autoAdvance = false
        rule.setContent {
            PovaTheme(seed = Color(0xFF48B861)) {
                Box(Modifier.fillMaxSize().background(Color(0xFF6A7A90))) {
                    Box(Modifier.offset(200.dp, 500.dp).size(120.dp, 180.dp).posterSpot(spot).background(Color(0xFFE0A030)))
                    PosterFlightLayer(flight, open, 420.dp)
                }
            }
        }
        rule.mainClock.advanceTimeBy(100)
        fun moment(name: String, after: Long) {
            rule.mainClock.advanceTimeBy(after)
            rule.onRoot().captureRoboImage("src/test/screenshots/flight_$name.png")
        }
        fun change(what: () -> Unit) {
            rule.runOnUiThread { what(); androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications() }
            rule.waitForIdle()
        }
        change { flight.takeOff("movie:a", "x", spot); open = "movie:a" }
        moment("1_leaving", 64)
        moment("2_growing", 80)
        moment("3_arrived", 300)
        moment("4_gone", 900)
        change { open = null }
        moment("5_returning", 64)
        moment("5b_returning", 64)
        moment("5c_returning", 64)
        moment("6_back", 1200)
        assertEquals(false, flight.carries("movie:a"))
    }
}
