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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.hasSetTextAction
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
                    val art = chain.request.data.toString().removePrefix("art:")
                    val drawing = if (art == "white") android.graphics.Bitmap.createBitmap(160, 90, android.graphics.Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.WHITE) } else drawings[art]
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
                    else coil3.request.SuccessResult((if (blurs) chain.request.transformations else emptyList()).fold(drawing) { picture, change -> change.transform(picture, chain.size) }.asImage(), chain.request, coil3.decode.DataSource.MEMORY_CACHE)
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
    @Test fun profileOpensOverFull() = profileOpens(HeroStyle.FULL)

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
            fill(it, HeroStyle.FULL)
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

    /** The first large card is the first of the chart. */
    private fun chart(s: PovaAppState, day: java.time.LocalDate = java.time.LocalDate.now()) { s.catalog.extras.daily = gallery; s.catalog.extras.dailyDate = day.toString() }
    private fun started(s: PovaAppState) { s.library.continueWatching.add(gallery[0].copy(positionMs = 3_000_000, durationMs = 5_520_000)) }
    private fun says(words: String) = { rule.onAllNodesWithText(words)[0].assertExists(); Unit }
    private val silent = { rule.onNodeWithText("#1 in", substring = true).assertDoesNotExist(); Unit }
    @Test fun placeOnDeck() = screen("place_deck", { fill(it); chart(it) }, act = { says("#1 in movies today")() }) { HomeScreen(it) }
    @Test fun placeOnFull() = screen("place_full", { fill(it, HeroStyle.FULL); chart(it) }, act = { says("#1 in movies today")() }) { HomeScreen(it) }
    @Test fun placeOnStartedDeck() = screen("place_deck_started", { fill(it); chart(it); started(it) }) { HomeScreen(it) }
    @Test fun placeOnStartedFull() = screen("place_full_started", { fill(it, HeroStyle.FULL); chart(it); started(it) }) { HomeScreen(it) }
    @Test @Config(qualifiers = "w320dp-h700dp-xhdpi", fontScale = 1.3f) fun placeNarrow() = screen("place_narrow", { fill(it, HeroStyle.FULL); chart(it); it.settings.topTenWeek = true }) { HomeScreen(it) }
    @Test @Config(qualifiers = "w844dp-h390dp-land-xhdpi") fun placeSideways() = screen("place_sideways", { fill(it, HeroStyle.FULL); chart(it) }) { HomeScreen(it) }
    @Test fun placeOnPage() = scoresPage("place_page", false, all = false) { chart(it) }
    @Test fun noPlaceFromYesterday() = screen("place_yesterday", { fill(it); chart(it, java.time.LocalDate.of(2024, 5, 1)) }, act = { silent() }) { HomeScreen(it) }
    @Test fun noPlaceWhenTheChartIsOff() = screen("place_off", { fill(it); chart(it); it.tmdbDailyChartEnabled = false }, act = { silent() }) { HomeScreen(it) }
    @Test fun placeSaysWhatTheChartIsMadeOf() {
        fun words(kind: com.pova.ui.data.TopTen.Kind, week: Boolean) = placeWords(3, com.pova.ui.data.TopTen(kind, week))
        assertEquals("#3 in movies today", words(com.pova.ui.data.TopTen.Kind.MOVIES, false))
        assertEquals("#3 in series this week", words(com.pova.ui.data.TopTen.Kind.SERIES, true))
        assertEquals("#3 today", words(com.pova.ui.data.TopTen.Kind.BOTH, false))
    }
    /** The words and the name of the app must be readable on the brightest picture there can be. */
    @Test fun fullOnWhite() = screen("hero_full_white", { fill(it, HeroStyle.FULL); it.catalog.heroItems[0] = gallery[0].copy(posterUrl = "art:white", backgroundUrl = "art:white"); chart(it) }) { HomeScreen(it) }
    @Test fun fullBlack() = screen("hero_full_midnight", { fill(it, HeroStyle.FULL) }, look = PovaLook.MIDNIGHT) { HomeScreen(it) }
    @Test @Config(qualifiers = "w800dp-h1280dp-xhdpi") fun fullTablet() = screen("hero_full_tablet", { fill(it, HeroStyle.FULL) }) { HomeScreen(it) }
    @Test fun fullWaits() = screen("home_loading_full", { fill(it, HeroStyle.FULL); it.catalog.heroItems.clear(); it.catalog.isLoadingHome = true }) { HomeScreen(it) }
    /** Whoever had one of the two styles that are gone gets the new one; Top Deck stays. */
    @Test fun fullScreenIsTheDefault() {
        val storage = storage()
        fun style() = com.pova.ui.model.SettingsViewModel(storage, com.pova.ui.model.AppSession(storage)).heroStyle
        assertEquals("a new install", HeroStyle.FULL, style())
        for ((was, now) in listOf("WIDE" to HeroStyle.FULL, "THREE" to HeroStyle.FULL, "FULL" to HeroStyle.FULL, "TOP_DECK" to HeroStyle.TOP_DECK)) {
            storage.saveString("hero_style", was)
            assertEquals(was, now, style())
        }
    }
    private fun lift() { rule.onRoot().performTouchInput { down(center); moveBy(androidx.compose.ui.geometry.Offset(0f, -430.dp.toPx())); advanceEventTime(400); up() }; rule.mainClock.advanceTimeBy(600) }
    private fun watchingCard(name: String) = rule.onNode(androidx.compose.ui.test.SemanticsMatcher("card of $name") { node ->
        node.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.OnLongClick)?.label == "Options" &&
            node.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text).orEmpty().any { it.text == name }
    })
    @Test fun watchingCards() = screen("watching_cards", { fill(it, HeroStyle.FULL); chart(it) }, act = { lift(); rule.onNodeWithText("S2 E4", substring = true).assertExists() }) { HomeScreen(it) }
    @Test @Config(qualifiers = "w320dp-h700dp-xhdpi", fontScale = 1.4f) fun watchingNarrow() = screen("watching_narrow", { fill(it); it.showHero = false; it.library.continueWatching[1] = gallery[6].copy(title = "The Very Long Way Round the World", posterUrl = "art:white", backgroundUrl = "art:white", positionMs = 3_000_000, durationMs = 5_520_000) }, act = { rule.onRoot().performTouchInput { down(androidx.compose.ui.geometry.Offset(width * .8f, 190.dp.toPx())); moveBy(androidx.compose.ui.geometry.Offset(-width * .72f, 0f)); advanceEventTime(400); up() } }) { HomeScreen(it) }
    private val onPicture: androidx.compose.ui.test.TouchInjectionScope.() -> androidx.compose.ui.geometry.Offset = { androidx.compose.ui.geometry.Offset(width * .3f, height * .3f) }
    /** The choices that holding a card brings, over Home. */
    @Test fun watchingOptions() {
        lateinit var state: PovaAppState
        screen("watching_options", { state = it; fill(it, HeroStyle.FULL); chart(it) }, act = {
            lift()
            watchingCard("Northern Pines").performTouchInput { longClick(onPicture()) }
            rule.mainClock.advanceTimeBy(700)
            assertEquals("Northern Pines", state.cwPopupItem?.title)
        }) { s ->
            HomeScreen(s)
            s.cwPopupItem?.let { com.pova.ui.components.LongPressPopupContainer(it.title, it.lastEpisodeLabel + " · " + it.timeLeftLabel, it.backgroundUrl, {}, "Resume" to {}, options(false, true), it.progress, "Remove from Continue Watching", {}) }
        }
    }
    /** Holding a card opens nothing by itself, a tap opens the page, and the button goes on. */
    @Test fun watchingCardAnswers() {
        lateinit var state: PovaAppState
        screen("watching_after_opening", { state = it; fill(it, HeroStyle.FULL); chart(it) }, act = {
            lift()
            watchingCard("Northern Pines").performTouchInput { longClick(onPicture()) }
            rule.mainClock.advanceTimeBy(300)
            assertEquals("Northern Pines", state.cwPopupItem?.title); org.junit.Assert.assertNull("holding opens no page", state.selectedDetails)
            rule.runOnUiThread { state.cwPopupItem = null }; rule.mainClock.advanceTimeBy(300)
            watchingCard("Northern Pines").performTouchInput { click(onPicture()) }
            rule.mainClock.advanceTimeBy(300)
            assertEquals("a tap opens the page", "Northern Pines", state.selectedDetails?.title); org.junit.Assert.assertFalse(state.showStreamPicker)
            rule.runOnUiThread { state.selectedDetails = null }; rule.mainClock.advanceTimeBy(300)
            rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Resume"))[0].performTouchInput { click() }
            rule.mainClock.advanceTimeBy(300)
            assertTrue("the button goes on", state.showStreamPicker)
            rule.runOnUiThread { state.showStreamPicker = false; state.selectedDetails = null }; rule.mainClock.advanceTimeBy(300)
        }) { HomeScreen(it) }
    }
    /** Home with the style nobody chose yet. */
    @Test fun homeOfANewInstall() = screen("home_new_install", { val own = it.heroStyle; fill(it); it.heroStyle = own; chart(it) }) { HomeScreen(it) }
    @Test fun premiumFull() = screen("premium_full", { fill(it, HeroStyle.FULL) }) { HomeScreen(it) }
    @Test @Config(qualifiers = "w844dp-h390dp-land-xhdpi") fun fullSideways() = screen("hero_full_sideways", { fill(it, HeroStyle.FULL) }) { HomeScreen(it) }
    @Test fun fullStarted() = screen("hero_full_started", { fill(it, HeroStyle.FULL); it.library.continueWatching.add(gallery[0].copy(positionMs = 3_000_000, durationMs = 5_520_000)) }) { HomeScreen(it) }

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
    @Test fun fullMoves() = moving(HeroStyle.FULL)

    /** A pull on the full-screen picture turns it, also past the last film. */
    @Test fun heroFollowsTheFinger() {
        lateinit var state: PovaAppState
        val storage = storage()
        rule.mainClock.autoAdvance = false
        rule.setContent {
            PovaTheme(Color(0xFF48B861), PovaLook.ARTWORK, 1f) {
                state = rememberPovaAppState(storage)
                remember { fill(state, HeroStyle.FULL); true }
                HomeScreen(state)
            }
        }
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
    @Test @Config(qualifiers = "w390dp-h320dp-xhdpi")
    fun recommendationPosters() {
        val source = gallery.first()
        val matches = gallery.drop(1).take(4).mapIndexed { index, item ->
            item.copy(type = source.type, genres = source.genres, rating = "8.$index", backgroundUrl = "art:white")
        }
        screen("recommendation_posters", { state ->
            state.catalog.catalogRows.clear()
            state.catalog.catalogRows.add(CatalogRow("test:movie:row", "Related", matches))
        }, act = {
            see("Because you watched " + source.title)
            val sizes = matches.take(3).map { item ->
                rule.onNodeWithText(item.title).assertDoesNotExist()
                val node = rule.onNodeWithContentDescription(item.title).fetchSemanticsNode()
                assertTrue(node.config.contains(androidx.compose.ui.semantics.SemanticsProperties.StateDescription))
                node.size
            }
            assertTrue(sizes.maxOf { it.width } - sizes.minOf { it.width } <= 1)
            rule.onNodeWithContentDescription(matches[1].title).performTouchInput { swipeLeft() }
            rule.mainClock.advanceTimeBy(1500)
            rule.onNodeWithContentDescription(matches.last().title).assertIsDisplayed()
        }) { state -> Column { Mosaic(state, listOf(source)) } }
    }

    @Test fun recommendationsBelowContinueWatching() {
        val store = storage()
        rule.mainClock.autoAdvance = false
        rule.setContent {
            PovaTheme(Color(0xFF48B861), PovaLook.ARTWORK, 1f) {
                val state = rememberPovaAppState(store)
                remember {
                    fill(state)
                    state.showHero = false
                    state.library.continueWatching.clear()
                    state.library.continueWatching.add(gallery.first().copy(positionMs = 100_000L, durationMs = 5_000_000L))
                    state.catalog.catalogRows.clear()
                    state.catalog.catalogRows.add(CatalogRow("a:movie:top", "Test · Top Movies",
                        gallery.drop(1).map { it.copy(genres = gallery.first().genres) }))
                    true
                }
                HomeScreen(state)
            }
        }
        rule.mainClock.advanceTimeBy(700)
        val watching = rule.onNodeWithText("Continue Watching").fetchSemanticsNode().boundsInRoot
        val picks = rule.onNodeWithText("Because you watched " + gallery.first().title).fetchSemanticsNode().boundsInRoot
        assertTrue(watching.bottom <= picks.top)
    }

    @Test fun streamingRow() = screen("rows_streaming", {
        fill(it); it.showHero = false; it.watchCountry = "IN"
        it.homeRowOrder.addAll(listOf("streaming_today", "a:movie:top"))
        it.catalog.extras.streaming = listOf("HBO Max" to 0, "Prime Video" to 3, "JioHotstar" to 5).mapIndexed { i, (name, from) ->
            com.pova.ui.data.ServiceChart(i, name, List(10) { n -> gallery[(from + n) % gallery.size].copy(id = "tmdb:$i$n") }, if (i == 0) "US" else "IN")
        }
    }) { HomeScreen(it) }
    @Test fun fullHeroHalfTurned() = screen("hero_full_half_turned", { fill(it, HeroStyle.FULL) }, act = {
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
        val posterY = middle("Glass Reef").center.y
        rule.onRoot().performTouchInput {
            down(androidx.compose.ui.geometry.Offset(width * 0.7f, posterY))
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
    @Test @Config(qualifiers = "w390dp-h2000dp-xhdpi") fun extrasWithSubtitles() = settingsPage("extras_subtitles", "opensubtitles") { it.subtitles.saveKey("0123456789abcdef") }
    @Test fun discoverWithMicrophone() {
        val window = android.content.ComponentName("speech", "speech.Window")
        org.robolectric.Shadows.shadowOf(rule.activity.packageManager).run {
            addActivityIfNotPresent(window)
            addIntentFilterForActivity(window, android.content.IntentFilter(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply { addCategory(android.content.Intent.CATEGORY_DEFAULT) })
        }
        screen("discover_microphone", { fill(it) }) { SearchScreen(it) }
    }
    @Test fun voiceListening() = screen("voice_listening", { fill(it) }) { SearchScreen(it); VoiceSheet(remember { VoiceState().apply { words = "A Quiet Harbour"; level = 0.8f } }, {}) {} }
    @Test fun voiceStarts() = screen("voice_starts", { fill(it) }, look = PovaLook.MIDNIGHT, glass = null) { SearchScreen(it); VoiceSheet(remember { VoiceState() }, {}) {} }
    @Test fun voiceProblem() = screen("voice_problem", { fill(it) }) { SearchScreen(it); VoiceSheet(remember { VoiceState().apply { problem = Ears.NOTHING_HEARD } }, {}) {} }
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
    @Test fun failedDownload107() {
        val item = gallery[2]
        val tasks = com.pova.ui.data.PovaDownloader.tasks
        tasks.clear()
        tasks.add(com.pova.ui.data.FastDownloadTask("failed",item.title,"Test","p1","https://a.test/file",
            emptyMap(),"/none/failed",com.pova.ui.data.FastDownloadStatus.FAILED,0L,0L,
            about = com.pova.ui.data.DownloadAbout(item,item.id,item.title,null)).apply {
                errorMessage = "Connection timed out. Try again"
            })
        try {
            screen("failed_download107",{ fill(it); it.librarySubTab = "Downloads" },act = {
                see("Choose another source")
                see("Try again")
            }) { LibraryScreen(it) }
        } finally { tasks.clear() }
    }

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
    private val bare get() = gallery[2].copy(description = "", year = "", genres = emptyList(), rating = "", runtime = "")
    /** Nothing is known yet but the name and the picture. The page is never opened, so it goes on waiting. */
    @Test @Config(qualifiers = "w390dp-h1240dp-xhdpi") fun filmLoading() = screen("film_loading", { fill(it) }) { ContentDetailsScreen(bare, it) }
    @Test @Config(qualifiers = "w390dp-h1440dp-xhdpi") fun seriesLoading() = screen("series_loading", { fill(it) }) { ContentDetailsScreen(pines.copy(description = "", year = "", genres = emptyList(), rating = "", runtime = ""), it) }
    /** A tap on the name below a picture chooses it, not only one on the picture. */
    @Test fun nameChoosesTheHomeStyle() {
        lateinit var app: PovaAppState
        screen("layout_by_name", { it.settingsSubRoute = "layout"; app = it }, act = { rule.onNodeWithText("Full screen").performTouchInput { click() } }) { SettingsScreen(it) }
        org.junit.Assert.assertEquals(com.pova.ui.model.HeroStyle.FULL, app.heroStyle)
    }

    @Test fun nameChoosesTheTheme() {
        lateinit var app: PovaAppState
        screen("theme_by_name", { it.settingsSubRoute = "appearance"; app = it }, act = { rule.onNodeWithText("Aurora").performTouchInput { click() } }) { SettingsScreen(it) }
        org.junit.Assert.assertEquals(PovaLook.AURORA, app.look)
    }

    /** With large letters every name below the round buttons of a page still stands there in full. */
    private fun namesFit(name: String, words: List<String>) {
        screen(name) { ContentDetailsScreen(title("m1", "A Quiet Harbour"), it) }
        words.forEach { word ->
            val seen = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            rule.onNodeWithText(word, useUnmergedTree = true).fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action!!.invoke(seen)
            org.junit.Assert.assertFalse("$word is cut off", seen.first().isLineEllipsized(0) || seen.first().getLineEnd(0, visibleEnd = true) < word.length)
        }
    }

    @Test @Config(qualifiers = "w360dp-h780dp-xhdpi", fontScale = 1.3f) fun buttonNamesBig() = namesFit("button_names_big", listOf("Save", "Watched", "Download", "Share"))
    @Test @Config(qualifiers = "w320dp-h700dp-xhdpi", fontScale = 1.5f) fun buttonNamesBiggest() = namesFit("button_names_biggest", listOf("Save", "Watched", "Download", "Share"))
    @Test @Config(qualifiers = "w320dp-h700dp-xhdpi", fontScale = 1.5f) fun buttonNamesHindi() = speaking(com.pova.ui.data.AppLanguage.HINDI) { namesFit("button_names_hindi", listOf("डाउनलोड")) }
    @Test @Config(qualifiers = "w320dp-h700dp-xhdpi", fontScale = 1.5f) fun buttonNamesTelugu() = speaking(com.pova.ui.data.AppLanguage.TELUGU) { namesFit("button_names_telugu", listOf("డౌన్‌లోడ్")) }

    @Test @Config(qualifiers = "w390dp-h1900dp-xhdpi") fun filmAllDetails() {
        val reef = gallery[2].copy(
            description = "A diver finds a drowned town that is not on any map, and somebody who has been waiting there. ".repeat(3).trim(), rating = "7.6",
            genres = listOf("Thriller", "Mystery"), advisories = listOf("Violence", "Language"), certification = "UA 13+", awards = "2 wins & 5 nominations",
        )
        screen("film_all_details", { s ->
            fill(s)
            s.details.extras = com.pova.ui.data.TitleExtras(facts = com.pova.ui.data.TitleFacts(
                originalTitle = "Glasriff", status = "Released", released = "2024-05-17", countries = listOf("Germany", "India"), language = "German",
                writers = listOf("Jonas Weil", "Noor Amin"), studios = listOf("Lantern Pictures", "Tidewater Films"), budget = 18_000_000, revenue = 64_250_000,
            ))
        }) { s ->
            ContentDetailsScreen(reef, s)
            androidx.compose.runtime.LaunchedEffect(Unit) {
                kotlinx.coroutines.delay(300)
                s.detailsMeta = com.pova.ui.data.FullMeta(reef, emptyList(), emptyList(), castMembers = cast, director = listOf("Mara Lind"))
                s.details.isLoadingDetails = false
            }
        }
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
    /** The longest words on the narrowest phone go below each other. */
    @Test @Config(qualifiers = "w360dp-h600dp-xhdpi") fun highlightsNarrow() = screen("highlights_narrow") {
        HighlightFrames(listOf(listOf("UA 16+", "In production"), listOf("172 wins", "1269 nominations")), Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 60.dp))
    }
    /** The answer of MDBList takes its real way to the page. */
    private fun scoresPage(name: String, series: Boolean, all: Boolean = true, prepare: (PovaAppState) -> Unit = {}) {
        val answer = """{"score_average":85,"released_digital":"2024-05-14","ratings":[{"source":"imdb","value":8.6},{"source":"tomatoes","value":94},{"source":"popcorn","value":88},
            {"source":"metacritic","value":81},{"source":"letterboxd","value":4.1},{"source":"tmdb","value":84},{"source":"trakt","value":86}]}"""
        val server = okhttp3.mockwebserver.MockWebServer().apply {
            dispatcher = object : okhttp3.mockwebserver.Dispatcher() { override fun dispatch(request: okhttp3.mockwebserver.RecordedRequest) = okhttp3.mockwebserver.MockResponse().setBody(answer) }
            start()
        }
        val real = com.pova.ui.data.MdbList.address
        com.pova.ui.data.MdbList.address = server.url("").toString().trimEnd('/')
        val one = (if (series) pines else gallery[1]).copy(imdbKey = "tt0000001", awards = "4 wins & 9 nominations", certification = "UA 16+")
        try {
            screen(name, { s ->
                fill(s); s.mdblistMasterEnabled = true; s.mdblistApiKey = "key"
                if (all) { s.mdblistTmdbEnabled = true; s.mdblistTraktEnabled = true; s.mdblistMetacriticEnabled = true; s.mdblistLetterboxdEnabled = true; s.mdblistAvgEnabled = true; s.mdblistDigitalEnabled = true }
                prepare(s)
            }, act = until("8.6")) { s ->
                ContentDetailsScreen(one, s)
                androidx.compose.runtime.LaunchedEffect(Unit) {
                    kotlinx.coroutines.delay(300)
                    s.detailsMeta = com.pova.ui.data.FullMeta(one, emptyList(), if (series) pinesEpisodes else emptyList(), castMembers = cast, director = listOf("Mara Lind"))
                    s.details.isLoadingDetails = false
                }
            }
        } finally {
            com.pova.ui.data.MdbList.address = real
            server.shutdown()
        }
    }
    @Test fun scoresSeries() = scoresPage("scores_series", true)
    private val mapScores = listOf(
        listOf(8.4, 7.9, 8.1, 7.6, 8.3, 8.0, 8.8, 9.1), listOf(8.2, 8.5, 7.8, 8.6, 8.9, 8.1, 9.0, 8.7, 9.3, 9.5), listOf(8.0, 7.4, 6.8, 7.1, 7.9, 8.2, 7.7, 8.4, 8.8, 9.2),
        listOf(7.2, 6.6, 6.1, 5.4, 6.9, 7.3, 6.4, 0.0), List(8) { 0.0 },
    )
    private val mapEpisodes = mapScores.flatMapIndexed { n, row -> row.indices.map { e ->
        EpisodeItem("s${n + 1}e${e + 1}", listOf("Arrival", "Two Lanterns", "The Long Path", "Cold Harbour", "Low Water", "What the Map Hid", "Salt", "The Ferryman", "A Lamp Left On", "Snow Line")[e], n + 1, e + 1,
            thumbnail = "art:" + listOf("forest", "harbour", "city", "reef")[e % 4], overview = "", released = "${e + 5} May ${2019 + n}")
    } }
    /** The scores come the real way, from a pretended TMDB. */
    private fun mapPage(name: String, isOn: Boolean = true, hasScores: Boolean = true, act: (() -> Unit)? = null) {
        val show = pines.copy(year = "2019-", imdbKey = "tt0000001")
        val server = okhttp3.mockwebserver.MockWebServer().apply {
            dispatcher = object : okhttp3.mockwebserver.Dispatcher() {
                override fun dispatch(request: okhttp3.mockwebserver.RecordedRequest): okhttp3.mockwebserver.MockResponse {
                    val path = request.path.orEmpty()
                    val season = Regex("tv/60/season/([0-9]+)").find(path)?.groupValues?.get(1)?.toInt()
                    return when {
                        season != null -> okhttp3.mockwebserver.MockResponse().setBody(mapScores.getOrNull(season - 1).orEmpty().mapIndexed { e, score ->
                            """{"episode_number":${e + 1},"vote_average":$score,"vote_count":${if (score > 0 && hasScores) 40 else 0}}"""
                        }.joinToString(",", """{"episodes":[""", "]}"))
                        "find/tt0000001" in path -> okhttp3.mockwebserver.MockResponse().setBody("""{"tv_results":[{"id":60}]}""")
                        else -> okhttp3.mockwebserver.MockResponse().setResponseCode(404)
                    }
                }
            }
            start()
        }
        val real = com.pova.ui.data.CinemetaEnricher.tmdbBase
        com.pova.ui.data.CinemetaEnricher.tmdbBase = server.url("").toString().trimEnd('/')
        try {
            screen(name, { s -> fill(s); s.library.continueWatching.clear(); s.tmdbRatingMapEnabled = isOn; s.storage.saveString("daily_token", "token") }, act = act) { s ->
                ContentDetailsScreen(show, s)
                androidx.compose.runtime.LaunchedEffect(Unit) {
                    kotlinx.coroutines.delay(300)
                    s.detailsMeta = com.pova.ui.data.FullMeta(show, emptyList(), mapEpisodes, castMembers = cast)
                    s.details.isLoadingDetails = false
                }
            }
        } finally {
            com.pova.ui.data.CinemetaEnricher.tmdbBase = real
            server.shutdown()
        }
    }
    private fun tap(text: String, last: Boolean = false) { rule.onAllNodesWithText(text).let { if (last) it[it.fetchSemanticsNodes().size - 1] else it[0] }.performClick(); rule.mainClock.advanceTimeBy(600); rule.waitForIdle() }
    @Test @Config(qualifiers = "w390dp-h1100dp-xhdpi") fun ratingMapClosed() = mapPage("rating_map_closed") { until("Rating map")(); rule.onNodeWithText("Best", substring = true).assertDoesNotExist() }
    @Test @Config(qualifiers = "w390dp-h1100dp-xhdpi") fun ratingMapOpen() = mapPage("rating_map_open") { until("Rating map")(); tap("Rating map"); rule.onNodeWithText("Best E8 · 9.1").assertExists(); rule.onNodeWithText("Lowest E4 · 7.6").assertExists() }
    /** The button of the list moves the map too. An episode without votes is grey, and does not count. */
    @Test @Config(qualifiers = "w390dp-h1100dp-xhdpi") fun ratingMapFollowsTheSeason() = mapPage("rating_map_season") {
        until("Rating map")(); tap("Rating map"); tap("Season 4", last = true); until("7 episodes rated")(); rule.onNodeWithText("7 episodes rated", substring = true).assertExists(); tap("5.4")
        rule.onNodeWithText("E4 · Cold Harbour").assertExists()
    }
    /** And the menu of the map moves the list. */
    @Test @Config(qualifiers = "w390dp-h1100dp-xhdpi") fun ratingMapMenu() = mapPage("rating_map_menu") {
        until("Rating map")(); tap("Rating map"); tap("Season 1"); tap("Season 2", last = true); until("Best E10")()
        rule.onNodeWithText("Best E10 · 9.5").assertExists()
    }
    @Test @Config(qualifiers = "w390dp-h1100dp-xhdpi") fun ratingMapWithoutScores() = mapPage("rating_map_no_scores") {
        until("Rating map")(); tap("Rating map"); tap("Season 1"); tap("Season 5", last = true); until("No scores yet")(); rule.onNodeWithText("No scores yet for this season.").assertExists()
    }
    @Test @Config(qualifiers = "w320dp-h1900dp-xhdpi", fontScale = 1.5f) fun ratingMapNarrow() = mapPage("rating_map_narrow") { until("Rating map")(); tap("Rating map") }
    @Test @Config(qualifiers = "w1280dp-h1000dp-xhdpi") fun ratingMapTablet() = mapPage("rating_map_tablet") { until("Rating map")(); tap("Rating map") }
    @Test fun noRatingMapWhenSwitchedOff() = mapPage("rating_map_off", isOn = false) { until("Arrival")(); rule.onNodeWithText("Rating map").assertDoesNotExist() }
    @Test @Config(qualifiers = "w390dp-h1100dp-xhdpi") fun noRatingMapWithoutAnyScore() = mapPage("rating_map_none", hasScores = false) { until("Arrival")(); rule.onNodeWithText("Rating map").assertDoesNotExist() }
    private fun voted(scores: Map<Int, Double>) = scores.mapValues { com.pova.ui.data.EpisodeStill(null, "", it.value) }
    @Test fun scoresOfAnotherNumberingAreLeftOut() {
        fun season(count: Int, own: Double = 0.0) = List(count) { EpisodeItem("e$it", "x", 1, it + 1, thumbnail = null, overview = "", released = "", score = own) }
        assertEquals("fits", mapOf(1 to 8.0, 3 to 7.0), episodeScores(season(3), voted(mapOf(1 to 8.0, 2 to 0.0, 3 to 7.0))))
        assertEquals("60 against 24", emptyMap<Int, Double>(), episodeScores(season(60), voted((1..24).associateWith { 8.0 })))
        assertEquals("the add-on's own", mapOf(1 to 6.5, 2 to 6.5), episodeScores(season(2, 6.5), null))
        assertEquals("TMDB counts first", mapOf(1 to 8.0, 2 to 6.5), episodeScores(season(2, 6.5), voted(mapOf(1 to 8.0, 2 to 0.0))))
    }
    /** The frame stands level with the logos beside it. */
    @Test @Config(qualifiers = "w390dp-h200dp-xhdpi") fun scoresWithFrame() = screen("scores_with_frame") {
        ScoreLogos(listOf(ScoreSite.IMDB to "8.6", ScoreSite.TOMATOES to "94%"), "2024-05", Modifier.fillMaxSize().padding(18.dp))
    }
    @Test fun scoresAtFirst() = scoresPage("scores_at_first", true, all = false)
    @Test fun scoresFilm() = scoresPage("scores_film", false)
    @Test @Config(qualifiers = "w1280dp-h800dp-xhdpi") fun scoresTablet() = scoresPage("scores_tablet", false)
    /** The smallest phone with the biggest letters. */
    @Test @Config(qualifiers = "w320dp-h700dp-xhdpi", fontScale = 1.5f) fun scoresNarrow() = screen("scores_narrow") {
        ScoreLogos(ScoreSite.entries.map { site -> site to if (site.ordinal % 2 == 0) "8.6" else "100%" }, "2024-05", Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 60.dp))
    }
    @Test fun scoresFollowSettings() {
        val ratings = com.pova.ui.data.MdbListRatings(imdb = "8.6", tomatoes = "94%", metacritic = " ", trakt = "86%", avgScore = "85")
        rule.setContent {
            val s = rememberPovaAppState(storage())
            s.mdblistRtEnabled = false; s.mdblistTraktEnabled = true; s.mdblistMetacriticEnabled = true; s.mdblistAvgEnabled = true
            assertEquals(listOf(ScoreSite.IMDB to "8.6", ScoreSite.TRAKT to "86%", ScoreSite.AVERAGE to "85"), scoresToShow(ratings, s))
        }
    }
    /** Pictures are made soft where the app does that. Elsewhere tests leave them sharp, as always. */
    private var blurs = false
    // 1.0.9: tabs, watched episodes, spoilers, badges and season downloads
    private val valley = listOf("Arrival", "Two Lanterns", "The Long Path", "Cold Harbour", "Low Water", "Salt").let { names ->
        (1..2).flatMap { season -> names.mapIndexed { n, name ->
            EpisodeItem("s${season}e${n + 1}", name, season, n + 1, thumbnail = "art:" + listOf("forest", "harbour", "city", "reef")[n % 4], released = "202${3 + season}-05-0${n + 1}",
                overview = "Somebody has moved the lights along the shore, and the ranger is the only one who saw who it was. The village keeps quiet about it.")
        } }
    }
    private fun day(ahead: Long) = java.time.LocalDate.now().plusDays(ahead).toString()
    private fun showPage(name: String, prepare: (PovaAppState) -> Unit = {}, episodes: List<EpisodeItem> = valley, extras: com.pova.ui.data.TitleExtras = com.pova.ui.data.TitleExtras(similar = gallery.filter { !it.isSeries }.take(4)), act: (() -> Unit)? = null) {
        val show = pines.copy(description = "A ranger comes home to a valley where every map is wrong.")
        screen(name, { fill(it); it.details.extras = extras; prepare(it) }, act = act) { s ->
            ContentDetailsScreen(show, s)
            EpisodeOptions(s)
            androidx.compose.runtime.LaunchedEffect(Unit) {
                kotlinx.coroutines.delay(300)
                s.detailsMeta = com.pova.ui.data.FullMeta(show, emptyList(), episodes, castMembers = cast)
                s.details.isLoadingDetails = false
            }
        }
    }
    @Test @Config(qualifiers = "w390dp-h1100dp-xhdpi") fun tabsEpisodes() = showPage("tabs_episodes", { s -> s.markEpisodes(pines, valley.filter { it.season == 1 }.take(2), valley, true); s.toastMessage = null }) { until("Season 1")(); tap("Season 1"); rule.onNodeWithText("2 watched", substring = true).assertExists() }
    @Test @Config(qualifiers = "w390dp-h1100dp-xhdpi") fun tabsAlike() = showPage("tabs_alike", extras = com.pova.ui.data.TitleExtras(similar = (gallery.filter { !it.isSeries } + gallery.map { it.copy(id = it.id + "b", type = "movie", title = it.title + " II") }).distinctBy { it.id }.take(11))) { until("Season 1")(); tap("More like this"); rule.onNodeWithText("Season 1").assertDoesNotExist(); rule.onNodeWithText("Cast").assertDoesNotExist() }
    @Test @Config(qualifiers = "w390dp-h1400dp-xhdpi") fun tabsDetails() = showPage("tabs_details") { until("Season 1")(); tap("Details & cast"); rule.onNodeWithText("Cast").assertExists(); rule.onNodeWithText("Season 1").assertDoesNotExist() }
    @Test @Config(qualifiers = "w390dp-h1100dp-xhdpi") fun episodeMenu() = showPage("episode_menu") { until("Season 1")(); tap("Season 1"); rule.onAllNodesWithText(valley.first { it.season == 1 }.title)[0].performTouchInput { longClick() }; until("Mark watched")() }
    @Test @Config(qualifiers = "w390dp-h1100dp-xhdpi") fun episodeMenuSpoiler() = showPage("episode_menu_spoiler", { blurs = true; it.settings.hideSpoilers = true }) { until("Season 1")(); tap("Season 1"); rule.onAllNodesWithText(valley.first { it.season == 1 }.title)[0].performTouchInput { longClick() }; until("Mark watched")() }
    @Test @Config(qualifiers = "w390dp-h1100dp-xhdpi") fun spoilersHidden() = showPage("spoilers_hidden", { s -> blurs = true; s.settings.hideSpoilers = true; s.markEpisodes(pines, valley.filter { it.season == 1 }.take(1), valley, true); s.toastMessage = null }) { until("Season 1")(); tap("Season 1") }
    @Test @Config(qualifiers = "w390dp-h1100dp-xhdpi") fun seasonDownloads() = showPage("season_downloads") { until("Season 1")(); tap("Season 1"); rule.onNodeWithContentDescription("Download episodes").performClick(); until("Select none")(); tap(valley.filter { it.season == 1 }[1].title, last = true) }
    @Test fun badgeNewEpisode() = showPage("badge_new_episode", episodes = valley.filter { it.season == 1 }.mapIndexed { i, e -> e.copy(released = day((i - 3) * 7L - 2)) }) { until("New Episode")() }
    @Test fun badgeNewSeason() = showPage("badge_new_season", episodes = valley.filter { it.season in 1..2 }.map { e -> e.copy(released = day(if (e.season == 1) -300 else -1L + (e.episode - 1) * 7L)) }) { until("New Season")() }
    @Test fun badgeNext() = screen("badge_next") { androidx.compose.foundation.layout.Column(Modifier.padding(30.dp), androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
        val today = java.time.LocalDate.of(2026, 12, 31)
        listOf(
            com.pova.ui.data.ShowBadge(com.pova.ui.data.ShowBadge.Kind.NEW_EPISODE, 1, 1), com.pova.ui.data.ShowBadge(com.pova.ui.data.ShowBadge.Kind.NEW_SEASON, 2, 1),
            com.pova.ui.data.ShowBadge(com.pova.ui.data.ShowBadge.Kind.NEXT, 1, 1, "2026-12-31", 1_798_727_400_000L), com.pova.ui.data.ShowBadge(com.pova.ui.data.ShowBadge.Kind.NEXT, 1, 1, "2027-01-01", 1_798_813_800_000L),
            com.pova.ui.data.ShowBadge(com.pova.ui.data.ShowBadge.Kind.NEXT, 1, 1, "2027-01-08"),
        ).forEach { BadgePill(it, today = today) }
    } }
    /** Halfway from Episodes to Details & cast: the pill glides, and what is below comes in from its side. */
    @Test fun tabsGlide() = showPage("tabs_glide") {
        until("Season 1")()
        rule.onNodeWithText("Details & cast").performClick(); rule.mainClock.advanceTimeBy(112)
        rule.onRoot().captureRoboImage("src/test/screenshots/tabs_halfway.png", RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.005f)))
    }
    /** Each tab is found again where it was left, a new one begins at its top, and another title begins anew. */
    @Test fun tabsKeepTheirPlace() = showPage("tabs_back") {
        until("Season 1")()
        repeat(2) { rule.onRoot().performTouchInput { swipeUp(durationMillis = 700) }; rule.mainClock.advanceTimeBy(2_000); rule.waitForIdle() }
        val before = rule.onNodeWithText("Season 1").fetchSemanticsNode().positionInRoot
        tap("Details & cast"); rule.onNodeWithText("Cast").assertExists()
        repeat(2) { rule.onRoot().performTouchInput { swipeUp(durationMillis = 700) }; rule.mainClock.advanceTimeBy(2_000); rule.waitForIdle() }
        repeat(4) { rule.onRoot().performTouchInput { swipeDown(durationMillis = 700) }; rule.mainClock.advanceTimeBy(2_000); rule.waitForIdle() }
        tap("Episodes"); rule.waitForIdle()
        assertEquals(before.y, rule.onNodeWithText("Season 1").fetchSemanticsNode().positionInRoot.y, 2f)
    }
    // 1.0.9: moods, recommendations, what was opened last, and when a title ends
    /** Ten in the evening on the phone, wherever the test runs. */
    @org.junit.Before fun stopTheClock() { com.pova.ui.data.Clock.now = { java.time.LocalDateTime.of(2026, 5, 10, 22, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() } }
    @org.junit.After fun letTheClockRun() { com.pova.ui.data.Clock.now = System::currentTimeMillis }
    private fun onlyRow(s: PovaAppState, key: String) {
        fill(s); s.showHero = false
        s.library.continueWatching.clear();
        s.catalog.catalogRows.forEach { s.settings.toggleHomeRowVisible(it.key) }
        listOf("cw_row", "premiere_mosaic", "recent_row", "gilded_chart").filter { it != key }.forEach { s.settings.toggleHomeRowVisible(it) }
    }
    @Test fun recentlyViewed() = screen("recently_viewed", { s -> onlyRow(s, "recent_row"); listOf(3, 6, 1).forEach { s.library.noteOpened(gallery[it]) } }) { HomeScreen(it) }
    @Test fun otherPicks() = screen("other_picks", { s -> onlyRow(s, "premiere_mosaic"); s.library.toggleWatched(gallery[0]); s.toastMessage = null }, act = { until("Because you watched")() }) { HomeScreen(it) }
    @Test fun moods() = screen("moods", { fill(it) }, act = until("What are you in the mood for?")) { SearchScreen(it) }
    @Test @Config(qualifiers = "w390dp-h2360dp-xhdpi") fun seriesAllDetails() {
        val show = pines.copy(
            description = "A ranger comes home to a valley where every map is wrong, and where the trees remember who has walked below them. ".repeat(3).trim(),
            year = "2023-", genres = listOf("Mystery", "Drama"), advisories = listOf("Violence", "Language"), certification = "UA 16+", runtime = "45 min", awards = "4 wins & 9 nominations",
            lastEpisodeId = "s2e4", lastEpisodeLabel = "S2 · E4 · The Ferryman", positionMs = 1_600_000, durationMs = 2_700_000,
        )
        screen("series_all_details", { s ->
            fill(s)
            s.library.continueWatching[0] = show
            s.details.extras = com.pova.ui.data.TitleExtras(facts = com.pova.ui.data.TitleFacts(
                originalTitle = "Nordfuru", status = "Returning Series", released = "2023-10-06", countries = listOf("Norway"), language = "Norwegian", seasons = 2, episodes = 14,
                creators = listOf("Ines Dahl"), writers = listOf("Ines Dahl", "Tomas Berg"), networks = listOf("Lantern TV"), studios = listOf("Tidewater Films"),
            ))
        }) { s ->
            ContentDetailsScreen(show, s)
            androidx.compose.runtime.LaunchedEffect(Unit) {
                kotlinx.coroutines.delay(300)
                s.detailsMeta = com.pova.ui.data.FullMeta(show, emptyList(), pinesEpisodes, castMembers = cast, director = listOf("Mara Lind"))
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
    /** The player of a film as it stands over the picture. */
    @Composable private fun androidx.compose.foundation.layout.BoxScope.filmPlayer() {
        val icons = androidx.compose.material.icons.Icons.Rounded
        fun button(name: String, icon: androidx.compose.ui.graphics.vector.ImageVector) = com.pova.ui.player.PlayerButton(name, icon) {}
        Box(Modifier.fillMaxSize().background(com.pova.ui.player.PlayerShade))
        com.pova.ui.player.PlayerTop("Northern Pines", "S2 · E5", Modifier.padding(horizontal = 18.dp, vertical = 12.dp), onFacts = {}) {}
        com.pova.ui.player.PlayerCentre(true, Modifier.align(androidx.compose.ui.Alignment.Center), onStep = {}) {}
        androidx.compose.foundation.layout.Column(Modifier.align(androidx.compose.ui.Alignment.BottomCenter).padding(horizontal = 18.dp, vertical = 8.dp)) {
            com.pova.ui.player.PlayerTimeBar(1_104_000, 3_070_000, 1_260_000, null, { null }, {}, {}, {}, Modifier.padding(horizontal = 9.dp)) {}
            com.pova.ui.player.PlayerFoot(
                button("Mute", icons.GraphicEq), listOf(button("Next episode", icons.SkipNext), button("Audio & subtitles", icons.Subtitles), button("Settings", icons.Settings)),
                listOf(icons.Lock, icons.PictureInPictureAlt, icons.Cast, icons.Fullscreen).map { button("B", it) },
            )
        }
    }
    @Test @Config(qualifiers = "w844dp-h390dp-land-xhdpi") fun premiumPlayer() = shoot("premium_player") { drawnPlayer(true) { filmPlayer() } }
    @Test @Config(qualifiers = "w640dp-h360dp-land-xhdpi") fun playerSmallPhone() = shoot("player_small") { drawnPlayer(true) { filmPlayer() } }
    @Test @Config(qualifiers = "w640dp-h360dp-land-xhdpi") fun playerSmallHindi() = speaking(com.pova.ui.data.AppLanguage.HINDI) { shoot("player_small_hindi") { drawnPlayer(true) { filmPlayer() } } }
    private fun solidPlayer(name: String, look: PovaLook, seed: Color) = shoot(name) { PovaTheme(seed, look, null) { drawnPlayer(true) { filmPlayer() } } }
    @Test @Config(qualifiers = "w844dp-h390dp-land-xhdpi") fun solidMidnight() = solidPlayer("solid_midnight", PovaLook.MIDNIGHT, Color.White)
    @Test @Config(qualifiers = "w844dp-h390dp-land-xhdpi") fun solidArtwork() = solidPlayer("solid_artwork", PovaLook.ARTWORK, Color(0xFFE0A050))
    // The player itself, with a server that never answers: it goes on loading, and its buttons work.
    private fun press(name: String) { rule.onAllNodesWithText(name)[0].performTouchInput { click() }; rule.mainClock.advanceTimeBy(700) }
    private fun touch(name: String) { rule.onAllNodes(androidx.compose.ui.test.hasContentDescription(name)).run { get(fetchSemanticsNodes().lastIndex) }.performTouchInput { click() }; rule.mainClock.advanceTimeBy(700) }
    private fun shows(vararg names: String) = names.forEach { assertTrue("$it is missing", rule.onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty()) }
    private fun hides(vararg names: String) = names.forEach { assertTrue("$it is there", rule.onAllNodesWithText(it).fetchSemanticsNodes().isEmpty()) }
    private fun playing(name: String, live: Boolean = false, headers: Map<String,String> = emptyMap(), act: (PovaAppState) -> Unit = {}) {
        val silent = okhttp3.mockwebserver.MockWebServer().apply { start() }
        lateinit var app: PovaAppState
        try {
            screen(name, { state ->
                app = state
                if (live) liveTv(state) else {
                    fill(state)
                    state.streamResults.addAll(sources); state.streamItem = pines; state.playback.streamTargetVideoId = "s2e5"; state.playback.streamTargetLabel = "S2 E5 · Low Water"
                    state.detailsMeta = com.pova.ui.data.FullMeta(pines, emptyList(), pinesEpisodes.sortedWith(compareBy({ if (it.season == 0) 9 else it.season }, { it.episode })))
                }
            }, act = { rule.mainClock.advanceTimeBy(500); act(app); rule.mainClock.advanceTimeBy(500) }) { state ->
                val address = silent.url("/film.mp4").toString()
                val started = remember {
                    if (live) state.live.play(state.live.channels[2].copy(url = address))
                    else state.activePlayer = com.pova.ui.model.PlayerSession(pines, "s2e5", "S2 E5 · Low Water", com.pova.ui.data.StreamSource("Harbor", "x", address, "Harbor", headers = headers))
                    state.activePlayer!!.run { item.id + "|" + videoId }
                }
                com.pova.ui.player.PovaPlayerHost(state, started)
            }
        } finally { silent.shutdown() }
    }
    @Test @Config(qualifiers = "w806dp-h390dp-land-xhdpi")
    fun sleepTimer107() = playing("sleep_timer107") {
        press("Settings")
        press("Sleep timer")
        shows("Off","15 min","30 min","60 min","End of episode")
        press("End of episode")
    }

    @Test @Config(qualifiers = "w806dp-h440dp-land-xhdpi")
    fun headerWarning107() = playing("header_warning107", headers = mapOf("Referer" to "https://example.test")) {
        press("Settings")
        press("More options")
        press("Open in another player")
        shows("Stay in Pova","Open anyway")
        hides("https://example.test")
    }

    @Test @Config(qualifiers = "w390dp-h1420dp-xhdpi")
    fun integrations107() = settingsPage("integrations107","discovery")

    private fun player(name: String) = "player_$name"
    @Test @Config(qualifiers = "w806dp-h360dp-land-xhdpi") fun playerSettings() = playing(player("settings")) {
        press("Settings"); shows("Quality", "Source", "Harbor", "Speed", "Sleep timer")
        press("Speed"); press("1.5×"); touch("Back"); shows("Settings", "1.5×")
        press("Sleep timer"); press("30 min"); touch("Back"); shows("30 min")
        press("Source"); shows("S2 E5 · Low Water"); touch("Back")
    }
    @Test @Config(qualifiers = "w806dp-h360dp-land-xhdpi") fun playerAudio() = playing(player("audio")) {
        press("Audio & subtitles"); shows("Audio", "Subtitles", "Off", "Style", "Timing")
        val foot = rule.onNodeWithText("Timing").fetchSemanticsNode().boundsInRoot
        rule.onNodeWithText("Off").performTouchInput { swipe(center, center.copy(y = center.y - 400f), 200) }; rule.mainClock.advanceTimeBy(900)
        assertEquals("Style and Timing stay where they are", foot, rule.onNodeWithText("Timing").fetchSemanticsNode().boundsInRoot)
    }
    @Test @Config(qualifiers = "w806dp-h360dp-land-xhdpi") fun playerTiming() = playing(player("timing")) {
        press("Audio & subtitles"); press("Timing"); repeat(3) { press("Later") }; shows("+0.3 s"); press("Reset"); shows("0.0 s"); press("Earlier"); shows("-0.1 s")
    }
    @Test @Config(qualifiers = "w806dp-h360dp-land-xhdpi") fun playerStyle() = playing(player("style")) { app ->
        press("Audio & subtitles"); press("Style"); press("Serif")
        rule.onNodeWithText("Font").performTouchInput { swipe(center, center.copy(y = center.y - 900f), 200) }; rule.mainClock.advanceTimeBy(900)
        press("Solid"); press("Shadow")
        assertEquals(2 to 1, app.subtitleBgMode to app.subtitleEdgeMode)
    }
    @Test @Config(qualifiers = "w806dp-h360dp-land-xhdpi") fun playerEpisodes() = playing(player("episodes")) {
        press("S2 · E5"); shows("Episodes", "Playing now"); touch("Close"); hides("Playing now"); press("S2 · E5")
    }
    @Test @Config(qualifiers = "w806dp-h360dp-land-xhdpi") fun playerNext() = playing(player("next")) { app ->
        press("Next episode"); shows("Source"); assertEquals("s2e6", app.playback.streamTargetVideoId)
    }
    /** Live TV has the same player, with what a channel needs. */
    @Test @Config(qualifiers = "w806dp-h360dp-land-xhdpi") fun playerLive() = playing(player("live"), live = true) { app ->
        shows("Channels", "Audio & subtitles", "Settings", "The Long Way Round", "Saffron Sky"); hides("Next episode")
        val channel = app.live.channels[2]
        val saved = app.live.isFavourite(channel)
        touch("Favourite"); assertEquals(!saved, app.live.isFavourite(channel)); touch("Favourite"); assertEquals(saved, app.live.isFavourite(channel))
    }
    /** A phone with picture in picture has one button more: every name must still be whole. */
    @Test @Config(qualifiers = "w780dp-h360dp-land-xhdpi") fun playerLiveWithEveryButton() {
        org.robolectric.Shadows.shadowOf(ApplicationProvider.getApplicationContext<Context>().packageManager).setSystemFeature("android.software.picture_in_picture", true)
        playing(player("live_every_button"), live = true) { shows("Channels", "Audio & subtitles", "Settings") }
    }
    @Test @Config(qualifiers = "w806dp-h360dp-land-xhdpi") fun playerLiveChannels() = playing(player("live_channels"), live = true) { press("Channels"); until("Pip")(); shows("Sport One", "Watching now") }
    @Test @Config(qualifiers = "w806dp-h360dp-land-xhdpi") fun playerLiveAudio() = playing(player("live_audio"), live = true) { press("Audio & subtitles"); shows("Off", "Style", "Timing") }
    @Test @Config(qualifiers = "w806dp-h360dp-land-xhdpi") fun playerLiveSettings() = playing(player("live_settings"), live = true) { press("Settings"); shows("Quality", "Subtitles", "Sleep timer", "More options"); hides("Speed", "Source", "Episodes") }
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
    @Test fun toysEdit() = screen("toys_edit", { settle(it, "profiles"); faces(it); it.profiles[1] = it.profiles[1].copy(picture = "tiger") }) { SettingsScreen(it); ProfileEditor(it, it.profiles[1]) {} }
    @Test fun facesEdit() = screen("faces_edit", { settle(it, "profiles"); faces(it) }) { SettingsScreen(it); ProfileEditor(it, it.profiles[1]) {} }
    private fun account(state: PovaAppState, setter: String, value: Any) = state.account.javaClass.declaredMethods.first { it.name == setter }.run { isAccessible = true; invoke(state.account, value) }
    @Test fun accountLogIn() = screen("account_login", { settle(it) }) { AccountScreen(it) {} }
    @Test fun accountGoogle() = screen("account_google", { settle(it) }) { AccountScreen(it, hasGoogle = true) {} }
    @Test fun accountTyping() = screen("account_typing", { settle(it) }, act = { rule.onNodeWithContentDescription("Email").performClick(); rule.onNodeWithContentDescription("Email").performTextInput("asha@example.com") }) { AccountScreen(it, hasGoogle = true) {} }
    /** The icon and the edge of a field open it too. */
    @Test fun accountFieldOpensAtItsEdge() = screen("account_edge", { settle(it) }, act = {
        rule.onNodeWithContentDescription("Email").performTouchInput { click(androidx.compose.ui.geometry.Offset(-60f, centerY)) }
        rule.mainClock.advanceTimeBy(400)
        rule.onNode(androidx.compose.ui.test.isFocused() and androidx.compose.ui.test.hasContentDescription("Email")).assertExists()
    }) { AccountScreen(it) {} }
    @Test fun accountSignUp() = screen("account_signup", { settle(it) }, act = { rule.onNodeWithText("Sign up").performClick() }) { AccountScreen(it) {} }
    @Test fun accountProblem() = screen("account_problem", { settle(it) }, act = { rule.onAllNodesWithText("Log in")[1].performClick() }) { AccountScreen(it) {} }
    @Test @Config(qualifiers = "w360dp-h600dp-xhdpi") fun accountSmall() = screen("account_small", { settle(it) }) { AccountScreen(it) {} }
    @Test fun accountPageOut() = settingsPage("account_out", "login")
    @Test @Config(qualifiers = "w390dp-h1000dp-xhdpi") fun accountPageIn() = settingsPage("account_in", "login") { account(it, "setEmail", "asha@example.com"); account(it, "setLastSync", System.currentTimeMillis() - 300_000L) }
    @Test fun premiumProfileEdit() = screen("premium_profile_edit", { settle(it, "profiles") }) { SettingsScreen(it); ProfileEditor(it, it.profiles[1]) {} }
    @Test @Config(qualifiers = "w390dp-h1440dp-xhdpi") fun premiumSettings() = settingsPage("settings", null)
    @Test @Config(qualifiers = "w390dp-h1160dp-xhdpi") fun premiumAppearance() = settingsPage("appearance", "appearance")
    @Test @Config(qualifiers = "w390dp-h1160dp-xhdpi") fun premiumCustomColour() = screen("premium_custom_colour", { settle(it, "appearance") }, look = PovaLook.CUSTOM, seed = Color(0xFF3355FF)) { SettingsScreen(it) }
    @Test @Config(qualifiers = "w390dp-h1860dp-xhdpi") fun premiumLayout() = settingsPage("layout", "layout")
    @Test @Config(qualifiers = "w390dp-h1360dp-xhdpi") fun premiumHeroShows() = settingsPage("hero_shows", "hero") { it.heroTmdbFiltersRaw = "popular,in_theatres" }
    @Test @Config(qualifiers = "w390dp-h1000dp-xhdpi") fun premiumPlayback() = settingsPage("playback", "playback")
    @Test fun smartSortingSettings() = settingsPage("smart_sorting", "sorting")
    @Test fun addonHealthSettings() = settingsPage("addon_health", "health", act = {
        // The history lives as long as the process: without this the picture depends on the tests before it.
        repeat(10) { com.pova.ui.data.addonHealth.record("https://north.test", com.pova.ui.data.HealthSample(10, false, "catalog")) }
        rule.onNodeWithText("Test enabled add-ons").fetchSemanticsNode()
    })
    @Test fun premiumSubtitles() = settingsPage("subtitles", "subtitles")
    @Test @Config(qualifiers = "w390dp-h1100dp-xhdpi") fun premiumAddons() = settingsPage("addons", "discovery")
    @Test @Config(qualifiers = "w390dp-h1000dp-xhdpi") fun premiumAddon() = settingsPage("addon", "addon:https://north.test/manifest.json")
    @Test @Config(qualifiers = "w390dp-h1250dp-xhdpi")
    fun tmdbContentFilters() = settingsPage("tmdb_content_filters", "tmdbFilters") {
        it.settings.applyTmdbFilters(com.pova.ui.data.TmdbFilters(languages = setOf("te", "en"), include = setOf(28, 53),
            exclude = setOf(27), from = 2015, until = 2026, rating = 7.0, votes = 1000, hideWatched = true))
    }

    @Test @Config(qualifiers = "w390dp-h1500dp-xhdpi")
    fun tmdbOptionsHelp() = settingsPage("tmdb_options_help", "tmdb", act = {
        rule.onNodeWithText("Choose").performClick()
        rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithText("Show a ranked row of popular titles on Home.").assertExists()
    })

    @Test @Config(qualifiers = "w390dp-h1500dp-xhdpi")
    fun mdbOptionsHelp() = settingsPage("mdb_options_help", "mdblist", act = {
        rule.onNodeWithText("Choose").performClick()
        rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithText("Show the Rotten Tomatoes audience score.").assertExists()
    })

    @Test fun tmdbFilterPersistence() {
        val store = storage()
        fun settings() = com.pova.ui.model.SettingsViewModel(store, com.pova.ui.model.AppSession(store))
        val defaults = settings()
        assertFalse(defaults.tmdbFilters.active)
        val choice = com.pova.ui.data.TmdbFilters(languages = setOf("te"), rating = 7.5, hideWatched = true)
        defaults.applyTmdbFilters(choice)
        val reopened = settings()
        assertEquals(choice, reopened.tmdbFilters)
        reopened.applyTmdbFilters(com.pova.ui.data.TmdbFilters.none)
        assertFalse(settings().tmdbFilters.active)
        assertEquals("tmdb", settingsParent("tmdbFilters"))
    }

    @Test fun startupCheckOnlyOnceAfterReconnect() {
        val phone = storage()
        val session = com.pova.ui.model.AppSession(phone)
        val settings = com.pova.ui.model.SettingsViewModel(phone, session)
        var calls = 0
        val updates = com.pova.ui.model.UpdatesViewModel(settings, session) { _, _ -> calls++; null }
        runBlocking {
            session.isOffline = true
            updates.onLaunchNetwork(true, "1.0.6")
            assertEquals(0, calls)
            session.isOffline = false
            updates.onLaunchNetwork(false, "1.0.6")
            updates.onLaunchNetwork(true, "1.0.6")
            updates.onLaunchNetwork(false, "1.0.6")
            assertEquals(1, calls)
            assertEquals(null, session.toastMessage)
            updates.checkForUpdates("1.0.6", manual = true)
            assertEquals(2, calls)
        }
    }

    @Test fun updatePrompt106() = screen("update106", {
        it.availableUpdate = com.pova.ui.data.ReleaseInfo("v1.0.7", "Test", "", "https://example.test/release.apk", "release.apk")
    }) { state ->
        SettingsScreen(state)
        com.pova.ui.UpdatePrompt(state)
    }

    @Test fun omdbPage() = settingsPage("omdb", "omdb")

    @Test fun omdbKeyIsNotInBackup() {
        val phone = storage()
        phone.saveString("omdb_api_key", "private-omdb-secret")
        val export = runBlocking { phone.exportBackupJson() }
        assertFalse(export.contains("private-omdb-secret"))
        assertFalse(export.contains("omdb_api_key"))
    }

    @Test @Config(qualifiers = "w806dp-h390dp-land-xhdpi")
    fun playerAdvisory106() = screen("advisory106") {
        drawnPlayer(false) {
            com.pova.ui.player.ContentAdvisory(com.pova.ui.player.advisoryLines("TV-MA", listOf("Violence", "Language", "Smoking"), false),
                Modifier.align(androidx.compose.ui.Alignment.TopStart).padding(start = 24.dp, top = 24.dp))
        }
    }

    @Test @Config(qualifiers = "w806dp-h390dp-land-xhdpi")
    fun seekPreview106() = screen("seek106") {
        drawnPlayer(true) {
            com.pova.ui.player.SeekPreview(com.pova.ui.player.seekLabel(300_000, 332_000), Modifier.align(androidx.compose.ui.Alignment.Center))
        }
    }

    @Test @Config(qualifiers = "w390dp-h1050dp-xhdpi")
    fun failedSource106() = screen("failed_source106", {
        it.streamResults.addAll(sources.take(4))
        it.playback.failedSources.record(sources.first().url, androidx.media3.common.PlaybackException("Timeout", null, androidx.media3.common.PlaybackException.ERROR_CODE_TIMEOUT))
    }, act = {
        see("Timed out")
        rule.onNodeWithText("Ready now").assertDoesNotExist()
    }) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 40.dp)) {
            SourceList(it, LocalPovaColors.current.accent, false, Modifier.weight(1f)) {}
        }
    }

    @Test fun premiumExtras() = settingsPage("extras", "tmdb")
    @Test fun extrasRatings() = settingsPage("extras_ratings", "mdblist")
    @Test @Config(qualifiers = "w390dp-h1100dp-xhdpi") fun extrasWithAKey() = settingsPage("extras_key", "tmdb") { it.watchCountry = "IN"; it.storage.saveString("daily_token", "key") }
    /** The page with the TMDB switch, off and with a key. */
    private fun restart(name: String, act: () -> Unit = {}, done: (PovaAppState) -> Unit = {}, onRestart: (PovaAppState) -> Unit = {}) {
        var state: PovaAppState? = null
        screen(name, { settle(it, "tmdb"); it.storage.saveString("daily_token", "key"); it.tmdbMasterEnabled = false; state = it }, act = {
            assertFalse(state!!.shell.asksRestart)
            rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher("a switch") { it.config.contains(androidx.compose.ui.semantics.SemanticsActions.OnClick) && it.size == androidx.compose.ui.unit.IntSize(80, 46) })[0].performClick()
            rule.mainClock.advanceTimeBy(500)
            see("Restart pova?")
            act()
            rule.mainClock.advanceTimeBy(500)
        }) { s -> SettingsScreen(s); RestartQuestion(s) { onRestart(s) } }
        done(state!!)
    }
    @Test fun restartAsked() = restart("restart_question")
    @Test fun restartIgnored() = restart("restart_ignored", { rule.onNodeWithText("Ignore").performClick() }, {
        assertFalse(it.shell.asksRestart)
        assertTrue("TMDB stays on", it.tmdbMasterEnabled)
    }, { throw AssertionError("ignored, and started again all the same") })
    @Test fun restartChosen() {
        val saved = java.util.concurrent.CompletableFuture<Boolean>()
        restart("restart_chosen", {
            rule.onNodeWithText("Restart").performClick()
            val until = System.currentTimeMillis() + 10_000
            while (!saved.isDone && System.currentTimeMillis() < until) { rule.mainClock.advanceTimeBy(50); org.robolectric.shadows.ShadowLooper.idleMainLooper(); Thread.sleep(10) }
        }, onRestart = { saved.complete(it.storage.getBool("tmdb_master_on", false)) })
        assertTrue("TMDB was saved before", saved.getNow(false))
    }
    @Test fun restartOnlyWhenTmdbComesOn() = screen("restart_not_asked", { s ->
        settle(s, "tmdb")
        fun asked(on: Boolean, newKey: Boolean = false) = s.shell.run { setTmdb(s, on, newKey); asksRestart.also { asksRestart = false } }
        s.storage.saveString("daily_token", ""); assertFalse("no key", asked(true, newKey = true)); asked(false)
        s.storage.saveString("daily_token", "key"); assertTrue("switched on", asked(true))
        assertFalse("was on already", asked(true)); assertTrue("another key", asked(true, newKey = true)); assertFalse("switched off", asked(false))
    }) { SettingsScreen(it) }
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
        seed: Color = Color(0xFF48B861), act: (() -> Unit)? = null, font: com.pova.ui.theme.AppFont = com.pova.ui.theme.AppFont.ORIGINAL, content: @Composable () -> Unit,
    ) {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            PovaTheme(seed, look, glass, font = font) {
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

    @Test fun homeFull() = home(HeroStyle.FULL)
    @Test fun homeTopDeck() = home(HeroStyle.TOP_DECK)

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
        glass: Float? = 1f, seed: Color = Color(0xFF48B861), act: (() -> Unit)? = null, font: com.pova.ui.theme.AppFont = com.pova.ui.theme.AppFont.ORIGINAL, content: @Composable (PovaAppState) -> Unit,
    ) {
        val storage = storage()
        storage.saveString("app_font", font.name)
        storage.saveString("look", look.name)
        storage.saveBool("liquid_glass", glass != null)
        shoot(name, look, glass, seed, act, font) {
            val state = rememberPovaAppState(storage)
            remember { state.isOffline = true; prepare(state); true }
            Box(Modifier.fillMaxSize().pageBackdrop()) { content(state) }
        }
    }

    @Test fun library() = screen("library", { it.library.savedItems.addAll((1..4).map { n -> title("s$n") }) }) { LibraryScreen(it) }
    @Test fun settings() = screen("settings") { SettingsScreen(it) }
    @Test @Config(qualifiers = "w390dp-h1600dp-xhdpi") fun settingsWhole() = screen("settings_whole") { SettingsScreen(it) }
    @Test @Config(qualifiers = "w390dp-h1600dp-xhdpi") fun clearCacheAsks() = screen("settings_clear_cache", { it.settingsSubRoute = "storage" }, act = { rule.onAllNodesWithText("Clear")[0].performClick() }) { SettingsScreen(it) }
    // 1.0.9: storage, search, locked backups and fonts
    /** Halfway from one option to another: the pill glides, the other options fade, and nothing jumps aside. */
    @Test fun optionsGlide() = shoot("options_glide", act = {
        rule.onNodeWithText("Three").performClick(); rule.onNodeWithText("Large").performClick(); rule.mainClock.advanceTimeBy(96)
        rule.onRoot().captureRoboImage("src/test/screenshots/options_halfway.png", RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.005f)))
    }) {
        var part by remember { mutableStateOf("One") }
        var pill by remember { mutableStateOf("Small") }
        Column(Modifier.fillMaxSize().pageBackdrop().padding(20.dp), androidx.compose.foundation.layout.Arrangement.spacedBy(20.dp)) {
            com.pova.ui.components.SegmentTrack(listOf("One", "Two", "Three"), part, { it }) { part = it }
            GlassGroup({ ChoiceRow("Poster size", listOf("Small", "Medium", "Large"), pill, { it }) { pill = it } })
        }
    }
    @Test fun storagePage() = screen("storage", { it.settingsSubRoute = "storage" }) { SettingsScreen(it) }
    @Test fun settingsSearch() = screen("settings_search", act = { rule.onNode(hasSetTextAction()).performTextInput("speed") }) { SettingsScreen(it) }
    @Test @Config(qualifiers = "w390dp-h1050dp-xhdpi") fun backupLocked() = screen("backup_locked", { it.settingsSubRoute = "backup" }, act = {
        rule.onNodeWithText("Protect with a password").performClick(); rule.mainClock.advanceTimeBy(600)
        rule.onNodeWithText("Include API keys").performClick()
        rule.onAllNodes(hasSetTextAction())[0].performTextInput("a long password"); rule.onAllNodes(hasSetTextAction())[1].performTextInput("a long password")
    }) { SettingsScreen(it) }
    @Test fun backupAsksForItsPassword() = shoot("backup_password") { BackupPassword(wrong = true, busy = false, {}, {}) }
    @Test @Config(qualifiers = "w390dp-h1300dp-xhdpi") fun fontChoice() = screen("font_choice", { it.settingsSubRoute = "appearance" }, font = com.pova.ui.theme.AppFont.ROUNDED) { SettingsScreen(it) }
    @Test fun roundedHome() = screen("font_rounded_home", { fill(it) }, font = com.pova.ui.theme.AppFont.ROUNDED) { HomeScreen(it) }
    @Test fun roundedDetails() = screen("font_rounded_details", font = com.pova.ui.theme.AppFont.ROUNDED) { ContentDetailsScreen(title("m1", "A Quiet Harbour"), it) }
    @Test fun roundedTelugu() = speaking(com.pova.ui.data.AppLanguage.TELUGU) { screen("font_rounded_telugu", font = com.pova.ui.theme.AppFont.ROUNDED) { SettingsScreen(it) } }
    @Test fun googleSansSettings() = screen("font_google_settings", font = com.pova.ui.theme.AppFont.GOOGLE_SANS) { SettingsScreen(it) }
    /** The search only offers what is there, and leads to it. */
    @Test fun everySettingIsFoundOnItsPage() {
        lateinit var state: PovaAppState
        rule.mainClock.autoAdvance = false
        rule.setContent { PovaTheme(Color(0xFF48B861)) {
            state = rememberPovaAppState(storage()); remember { state.isOffline = true; state.settings.streamRules = state.settings.streamRules.copy(enabled = true); true }
            CompositionLocalProvider(LocalOverlays provides remember { Overlays() }) { SettingsScreen(state) }
        } }
        fun open(route: String?, title: String? = null) { rule.runOnUiThread { state.settings.sought = title; state.settingsSubRoute = route }; androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(700) }
        val missing = settingEntries.filter { !it.whole }.filter { entry ->
            open(null); open(entry.route, entry.title)
            rule.mainClock.advanceTimeBy(2_500)
            rule.onAllNodesWithText(entry.title).let { all -> all.fetchSemanticsNodes().indices.none { runCatching { all[it].assertIsDisplayed() }.isSuccess } }
        }
        assertEquals(emptyList<String>(), missing.map { "${it.route}: ${it.title}" })
        for (entry in settingEntries.filter { it.whole }) { open(null); open(entry.route) }
    }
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
    @Test fun christmasFull() = christmas("christmas_full", { fill(it, HeroStyle.FULL) }, PovaLook.AURORA) { HomeScreen(it) }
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

    /** Without names the dock is narrower, in the middle of the screen. */
    @Test fun dockWithoutNames() = shoot("dock_no_names") { namelessDock(false) }
    @Test fun dockWithoutNamesLive() = shoot("dock_no_names_live") { namelessDock(true) }
    @Composable private fun namelessDock(live: Boolean) =
        Box(Modifier.width(390.dp).background(Brush.horizontalGradient(listOf(Color(0xFFE04A6A), Color(0xFFE79A3C), Color(0xFF2FA7A0)))).padding(vertical = 24.dp), androidx.compose.ui.Alignment.Center) {
            PovaBottomBar(MainTab.HOME, showLabels = false, onSelect = {}, showLive = live)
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
            com.pova.ui.player.PlayerCentre(true, Modifier.align(androidx.compose.ui.Alignment.Center), steps = false, onStep = {}) {}
            androidx.compose.foundation.layout.Column(Modifier.align(androidx.compose.ui.Alignment.BottomCenter).padding(18.dp)) {
                LiveBadge()
                val icons = androidx.compose.material.icons.Icons.Rounded
                com.pova.ui.player.PlayerFoot(com.pova.ui.player.PlayerButton("Mute", icons.GraphicEq) {}, listOf(com.pova.ui.player.PlayerButton("Audio & subtitles", icons.Subtitles) {}, com.pova.ui.player.PlayerButton("Settings", icons.Settings) {}), emptyList())
            }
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
    private fun liveTv(state: PovaAppState, events: Map<String, com.pova.ui.data.EventKind> = emptyMap()) {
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
                        com.pova.ui.data.db.ProgrammeEntity("pl", names[n].first, start, start + minutes * 60_000L, title, "", null, events[title]?.name.orEmpty()).also { start = it.end }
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
    /** What is on now and worth hurrying for, and the channels of the last days. */
    @Test @Config(qualifiers = "w390dp-h1100dp-xhdpi") fun liveEvents() = screen("live_events", {
        liveTv(it, mapOf("Cup Final" to com.pova.ui.data.EventKind.SPORT, "Live Lounge" to com.pova.ui.data.EventKind.CONCERT))
        it.storage.saveString("live_recent|" + it.activeProfile.id, org.json.JSONArray(listOf(7, 5, 6, 1).map { n -> it.live.channels[n].key }).toString())
    }, act = until("Events now", "Cup Final", "Recently watched")) { LiveScreen(it) }
    @Test @Config(qualifiers = "w844dp-h390dp-land-xhdpi") fun channelTurn() = screen("channel_turn", { liveTv(it) }) { s ->
        drawnPlayer(false) { com.pova.ui.player.ChannelTurn(s.live.channels[1], 1, Modifier.align(androidx.compose.ui.Alignment.Center)) }
    }
    // 1.0.9: the panels of the player
    private fun playerPanel(name: String, title: String, inside: @Composable () -> Unit) = shoot(name) {
        drawnPlayer(false) { Box(Modifier.align(androidx.compose.ui.Alignment.CenterEnd).fillMaxWidth(0.47f).fillMaxHeight().padding(10.dp)) { com.pova.ui.player.PlayerPanel(title, Modifier, onBack = {}, onClose = {}) { inside() } } }
    }
    @Test @Config(qualifiers = "w844dp-h390dp-land-xhdpi") fun twoPointSync() = playerPanel("two_point_sync", "Subtitle timing") {
        com.pova.ui.player.PanelTiming(1_400, onShift = {})
        com.pova.ui.player.SyncPoints(183_000L to 500, 5_640_000L to 4_200) { }
    }
    @Test @Config(qualifiers = "w844dp-h500dp-land-xhdpi") fun streamInformation() = playerPanel("stream_information", "Stream information") {
        val video = androidx.media3.common.Format.Builder().setSampleMimeType("video/hevc").setWidth(3840).setHeight(1600).setFrameRate(23.976f)
            .setColorInfo(androidx.media3.common.ColorInfo.Builder().setColorTransfer(androidx.media3.common.C.COLOR_TRANSFER_ST2084).build()).build()
        val audio = androidx.media3.common.Format.Builder().setSampleMimeType("audio/eac3").setChannelCount(6).setAverageBitrate(768_000).build()
        com.pova.ui.player.StreamFacts(sources[0].copy(title = "Film 2160p 18.4 GB"), video, audio, 0f, 43_120, 12, 7_200_000L)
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
    @Test fun liveTelugu() = speaking(com.pova.ui.data.AppLanguage.TELUGU) { screen("live_telugu", { liveTv(it) }, act = until("Evening Report", "Cup Final", "The Long Way Round", "Into the Pines")) { LiveScreen(it) } }
    @Test @Config(qualifiers = "w844dp-h390dp-land-xhdpi") fun livePlayer() = screen("live_player", { liveTv(it) }, act = until("The Long Way Round")) { s ->
        drawnPlayer(true) {
            val channel = s.live.channels[2]
            remember { s.live.play(channel); s.activePlayer = null; true }
            Box(Modifier.fillMaxSize().background(com.pova.ui.player.PlayerShade))
            com.pova.ui.player.ChannelHead(s.live, channel, Modifier.padding(start = 70.dp, top = 12.dp))
            com.pova.ui.player.PlayerCentre(true, Modifier.align(androidx.compose.ui.Alignment.Center), channels = true, onStep = {}) {}
            val icons = androidx.compose.material.icons.Icons.Rounded
            fun button(name: String, icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color? = null) = com.pova.ui.player.PlayerButton(name, icon, tint = tint) {}
            androidx.compose.foundation.layout.Column(Modifier.align(androidx.compose.ui.Alignment.BottomCenter).padding(horizontal = 18.dp, vertical = 8.dp)) {
                com.pova.ui.player.ChannelNow(s.live, channel, Modifier.padding(horizontal = 9.dp))
                com.pova.ui.player.PlayerFoot(
                    button("Mute", icons.GraphicEq), listOf(button("Channels", icons.List), button("Audio & subtitles", icons.Subtitles), button("Settings", icons.Settings)),
                    listOf(button("Favourite", icons.Star, com.pova.ui.components.RatingGold)) + listOf(icons.Lock, icons.PictureInPictureAlt, icons.Cast, icons.Fullscreen).map { button("B", it) },
                )
            }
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
