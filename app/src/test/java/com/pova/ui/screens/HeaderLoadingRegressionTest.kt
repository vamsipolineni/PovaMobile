package com.pova.ui.screens

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.pova.ui.components.FactLine
import com.pova.ui.components.LocalOverlays
import com.pova.ui.components.Overlays
import com.pova.ui.data.*
import com.pova.ui.data.db.PovaDatabase
import com.pova.ui.model.PovaAppState
import com.pova.ui.model.rememberPovaAppState
import com.pova.ui.theme.PovaLook
import com.pova.ui.theme.PovaTheme
import kotlinx.coroutines.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = "w390dp-h1600dp-xhdpi")
class HeaderLoadingRegressionTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, PovaDatabase::class.java).build()
    private val scope = CoroutineScope(Dispatchers.IO)
    private val storage = PovaStorage(context, db, scope)
    private lateinit var state: PovaAppState
    private val film = CatalogItem("local1", "movie", "North Pier", null, null,
        description = "", year = "2025", rating = "", genres = listOf("Action", "Comedy"),
        addonName = "Fixture", addonBaseUrl = "https://fixture.test")
    private val series = film.copy(id = "local2", type = "series")

    @After fun closeStorage() {
        scope.cancel()
        db.close()
    }

    // Keep selectedDetails unset, as in the loading screenshots. Only the test publishes
    // metadata so the intermediate states don't depend on a provider or wall time.
    private fun render(initialHero: CatalogItem = film, content: @Composable (PovaAppState) -> Unit) {
        runBlocking { storage.hydrate() }
        rule.mainClock.autoAdvance = false
        rule.setContent {
            PovaTheme(Color(0xFF48B861), PovaLook.ARTWORK, 1f) {
                val app = rememberPovaAppState(storage)
                remember(app) {
                    state = app
                    app.isOffline = true
                    app.isLoadingDetails = true
                    app.catalog.heroItems.add(initialHero)
                    Overlays()
                }.let { overlays ->
                    CompositionLocalProvider(LocalOverlays provides overlays) { content(app) }
                }
            }
        }
        settle()
    }

    private fun settle() {
        rule.mainClock.advanceTimeBy(700)
        rule.waitForIdle()
    }

    private fun update(change: () -> Unit) {
        rule.runOnIdle {
            change()
            androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        }
        settle()
    }

    @Test fun heroAndDetailsRetainOrderWhenMetadataIsReversed() {
        var details by mutableStateOf(false)
        render { if (details) ContentDetailsScreen(film, it) else Hero(it, Color.Blue) {} }
        val label = "Action · Comedy"
        rule.onAllNodesWithText(label, substring = true).onFirst().assertExists()
        update {
            state.detailsMeta = FullMeta(film.copy(genres = film.genres.reversed()), emptyList(), emptyList())
            details = true
        }
        rule.onNodeWithText("Cast").assertIsDisplayed()
        rule.onNodeWithText(label, substring = true).assertIsDisplayed()
        rule.onNodeWithText("Comedy · Action", substring = true).assertDoesNotExist()
    }

    @Test fun duplicatesAndPlaceholderGenresDoNotUseTheSecondSlot() {
        render { }
        val input = film.copy(genres = listOf(" Action ", "action", "N/A", "", "null", "Comedy", "Drama"))
        assertEquals(film.genres, state.catalog.headerGenres(input))
    }

    @Test fun detailsSupplyTheMissingSecondGenreToTheHero() {
        val single = film.copy(genres = listOf("Action"))
        // Start on the incomplete page, then deliver metadata in a later frame.
        val showDetails = mutableStateOf(true)
        render(single) { if (showDetails.value) ContentDetailsScreen(single, it) else Hero(it, Color.Blue) {} }
        rule.onNodeWithText("2025 · Action").assertIsDisplayed()
        rule.onNodeWithText("Cast").assertIsDisplayed()
        update {
            state.detailsMeta = FullMeta(film.copy(genres = listOf("Comedy")), emptyList(), emptyList())
        }
        rule.onNodeWithText("Action · Comedy", substring = true).assertIsDisplayed()
        assertEquals(film.genres, rule.runOnIdle { state.catalog.headerGenres(single) })
        update { showDetails.value = false }
        settle()
        rule.onNodeWithText("Cast").assertDoesNotExist()
        rule.onNodeWithText("2025 · Action · Comedy").assertIsDisplayed()
        assertEquals(listOf("Action"), single.genres)
    }

    @Test fun narrowHeaderKeepsFirstGenreWithoutEllipsis() {
        val compact = "2025 · Action"
        render {
            FactLine("$compact · Science Fiction", null, Modifier.width(122.dp), 14.sp, compactFacts = compact)
        }
        val layouts = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(compact).assertIsDisplayed().performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertFalse(layouts.single().hasVisualOverflow)
        assertFalse(layouts.single().isLineEllipsized(0))
    }

    private fun storyPlaceholder() = rule.onNodeWithContentDescription("Loading details", substring = true)

    @Test fun partialMetadataPreservesFactsAndOnlyReplacesTheMissingStory() {
        render { ContentDetailsScreen(film, it) }
        rule.onNodeWithText("2025 · Action · Comedy").assertIsDisplayed()
        storyPlaceholder().assertIsDisplayed()
        update { state.detailsMeta = FullMeta(film.copy(description = "Known story"), emptyList(), emptyList()) }
        rule.onNodeWithText("Known story").assertIsDisplayed()
        storyPlaceholder().assertDoesNotExist()
        rule.onNodeWithText("Cast").assertIsDisplayed()
    }

    @Test fun delayedEpisodesAndCastFillTheirOwnSlots() {
        render { ContentDetailsScreen(series, it) }
        val cast = rule.onNodeWithText("Cast")
        cast.assertIsDisplayed()
        val before = cast.fetchSemanticsNode().boundsInRoot.top
        rule.onNodeWithText("Arrival", useUnmergedTree = true).assertDoesNotExist()
        val episode = EpisodeItem("s1e1", "Arrival", 1, 1, thumbnail = null, overview = "", released = "")
        val page = FullMeta(series, emptyList(), listOf(episode))
        update { state.detailsMeta = page }
        rule.onNodeWithText("Arrival", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithText("E1", useUnmergedTree = true).assertIsDisplayed()
        // Three placeholder rows collapse to a single episode while the cast still waits.
        assertTrue(before > cast.fetchSemanticsNode().boundsInRoot.top)
        rule.onNodeWithText("Iris Lane").assertDoesNotExist()
        update { state.detailsMeta = page.copy(cast = listOf("Iris Lane")) }
        rule.onNodeWithText("Iris Lane", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithText("Arrival", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test fun terminalEmptyResponseRemovesShimmerAndRetryCanComplete() {
        render { ContentDetailsScreen(series, it) }
        storyPlaceholder().assertIsDisplayed()
        update { state.isLoadingDetails = false }
        storyPlaceholder().assertDoesNotExist()
        rule.onNodeWithText("Cast").assertDoesNotExist()
        update { state.isLoadingDetails = true }
        storyPlaceholder().assertIsDisplayed()
        update {
            state.detailsMeta = FullMeta(series.copy(description = "Resolved"), emptyList(), emptyList())
            state.isLoadingDetails = false
        }
        settle()
        storyPlaceholder().assertDoesNotExist()
        rule.onNodeWithText("Resolved").assertIsDisplayed()
        rule.onNodeWithText("Cast").assertDoesNotExist()
    }

    @Test fun movieAndSeriesUseSame500DpHeaderAndFactsPosition() {
        var title by mutableStateOf(film)
        var height = 0.dp
        render {
            height = pageArtHeight()
            ContentDetailsScreen(title, it)
        }
        fun factsTop() = rule.onNodeWithText("2025 · Action · Comedy").fetchSemanticsNode().boundsInRoot.top
        assertEquals(500.dp, height)
        val filmTop = factsTop()
        update { title = series }
        assertEquals(500.dp, height)
        assertEquals(filmTop, factsTop(), 1f)
    }

    @Test fun smallScreensCapArtworkAt78PercentWith260DpFloor() {
        val heights = mutableMapOf<Int, Float>()
        render {
            for (height in listOf(500, 300)) {
                val config = Configuration(LocalConfiguration.current).apply { screenHeightDp = height }
                CompositionLocalProvider(LocalConfiguration provides config) {
                    val measured = pageArtHeight()
                    SideEffect { heights[height] = measured.value }
                }
            }
        }
        assertEquals(390f, heights.getValue(500), 0.01f)
        assertEquals(260f, heights.getValue(300), 0.01f)
    }
}
