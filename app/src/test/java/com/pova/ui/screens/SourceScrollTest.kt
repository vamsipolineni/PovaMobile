package com.pova.ui.screens

import android.app.Application
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.pova.ui.components.LocalOverlays
import com.pova.ui.components.OverlayHost
import com.pova.ui.components.Overlays
import com.pova.ui.data.CatalogItem
import com.pova.ui.data.PovaStorage
import com.pova.ui.data.StreamSource
import com.pova.ui.data.db.PovaDatabase
import com.pova.ui.model.PovaAppState
import com.pova.ui.model.rememberPovaAppState
import com.pova.ui.theme.PovaLook
import com.pova.ui.theme.PovaTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The source list under a finger. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class SourceScrollTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private lateinit var state: PovaAppState

    private fun source(n: Int, quality: String = "720p") =
        StreamSource(name = "Vault", title = "$quality ${100 + n} MB", url = "https://x.test/$quality$n.mkv", addonName = "Vault")

    @Before fun open() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val storage = PovaStorage(context, Room.inMemoryDatabaseBuilder(context, PovaDatabase::class.java).build(), CoroutineScope(Dispatchers.IO))
        runBlocking { storage.hydrate() }
        rule.setContent {
            PovaTheme(Color(0xFF48B861), PovaLook.ARTWORK, 1f) {
                val overlays = remember { Overlays() }
                CompositionLocalProvider(LocalOverlays provides overlays) {
                    state = rememberPovaAppState(storage)
                    remember {
                        // Without a connection the sheet shows exactly these sources.
                        state.isOffline = true
                        state.streamItem = CatalogItem("tt1", "movie", "Saffron Sky", null, null, description = "", year = "", rating = "", genres = emptyList(), addonName = "T", addonBaseUrl = "https://x.test")
                        state.streamResults.addAll((0 until 40).map { source(it) })
                        state.showStreamPicker = true
                        state
                    }
                    if (state.showStreamPicker) SourceSheet(state)
                    OverlayHost(overlays)
                }
            }
        }
        rule.waitForIdle()
    }

    /** After other tests of the whole app nobody passes changes on any more, so this does it. */
    private fun arrive(sources: List<StreamSource>) = rule.runOnIdle {
        state.streamResults.addAll(sources)
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
    }

    private val list get() = rule.onNode(hasScrollToIndexAction(), useUnmergedTree = true)
    private fun top(text: String) = rule.onNodeWithText(text).fetchSemanticsNode().boundsInRoot.top

    @Test fun scrollsToTheEndAndBack() {
        repeat(12) { list.performTouchInput { swipeUp() } }
        rule.onNodeWithText("139 MB").assertIsDisplayed()
        rule.onNodeWithText("Hold a source to see the name of its file.").assertIsDisplayed()
        // Going back up only scrolls, however fast. The sheet closes with a new pull from the top.
        var pulls = 0
        while (rule.onAllNodesWithText("Top pick").fetchSemanticsNodes().none { it.boundsInRoot.height > 0f } && pulls++ < 20) {
            list.performTouchInput { swipeDown(durationMillis = 120) }
            rule.waitForIdle()
            assertTrue("the sheet closed while scrolling, swipe $pulls", state.showStreamPicker)
        }
        assertTrue("it took $pulls swipes", pulls in 1..19)
        list.performTouchInput { swipeDown() }
        rule.waitForIdle()
        if (state.showStreamPicker) { list.performTouchInput { swipeDown() }; rule.waitForIdle() }
        assertFalse("a pull from the top closes the sheet", state.showStreamPicker)
    }

    @Test fun scrollingBackToTheTopDoesNotCloseTheSheet() {
        list.performTouchInput { swipe(Offset(centerX, top + 700f), Offset(centerX, top + 500f), 600) }
        list.performTouchInput { swipe(Offset(centerX, top + 200f), Offset(centerX, bottom - 40f), 600) }
        rule.waitForIdle()
        assertTrue("one pull scrolled back and closed the sheet too", state.showStreamPicker)
        list.performTouchInput { swipe(Offset(centerX, top + 200f), Offset(centerX, bottom - 40f), 600) }
        rule.waitForIdle()
        assertFalse("a new pull closes it", state.showStreamPicker)
    }

    @Test fun staysInPlaceWhenBetterSourcesArrive() {
        repeat(2) { list.performTouchInput { swipe(Offset(centerX, bottom - 40f), Offset(centerX, top + 300f), 900) } }
        val shown = (0 until 40).map { "${100 + it} MB" }.first { text ->
            rule.onAllNodes(androidx.compose.ui.test.hasText(text)).fetchSemanticsNodes().any { it.boundsInRoot.top > 700f }
        }
        val before = top(shown)
        arrive((0 until 6).map { source(it, "4K") })
        rule.waitForIdle()
        assertEquals("the row under the finger moved", before, top(shown), 1f)
    }

    @Test fun choicesSlideSidewaysWithoutMovingTheList() {
        arrive(listOf(source(1, "4K"), source(2, "1080p"), source(3, "480p")))
        rule.waitForIdle()
        val before = top("Top pick")
        val row = rule.onNode(androidx.compose.ui.test.hasScrollAction() and androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.HorizontalScrollAxisRange), useUnmergedTree = true)
        row.performTouchInput { swipe(Offset(right - 20f, centerY), Offset(left + 20f, centerY), 300) }
        rule.onNodeWithText("Best first").assertIsDisplayed()
        assertEquals(before, top("Top pick"), 1f)
    }
}
