package com.pova.ui.components

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.pova.ui.theme.PovaTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The snow has to end by itself and to be out of the way of a finger. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class FallingSnowTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val snow = Snowfall()
    private val list = LazyListState()
    private var isHome by mutableStateOf(true)
    private var pageMade = 0
    private lateinit var scope: CoroutineScope

    private fun open(wanted: Boolean = true, light: Boolean = false, hero: Boolean = true) {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            scope = rememberCoroutineScope()
            PovaTheme(Color.Red, light = light) { CompositionLocalProvider(LocalChristmas provides Christmas(isHere = true, isWanted = wanted)) {
                Box(Modifier.fillMaxSize()) {
                    LazyColumn(Modifier.fillMaxSize(), list) {
                        if (hero) item(key = "home-hero") { SideEffect { pageMade++ }; Box(Modifier.fillMaxWidth().height(500.dp)) }
                        items(20) { Box(Modifier.fillMaxWidth().height(200.dp)) }
                    }
                    FallingSnow(isHome, list, snow)
                }
            } }
        }
        pass(1_500)
    }
    private fun go(home: Boolean) { rule.runOnUiThread { isHome = home; androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications() } }
    private fun pass(ms: Long) = rule.mainClock.advanceTimeBy(ms)

    @Test fun fallsForTenSecondsAndEnds() {
        open()
        assertTrue(snow.isFalling)
        pass(7_000)
        assertEquals(1f, snow.strength, 0f)
        pass(1_500)
        assertTrue("it gets less, ${snow.strength}", snow.strength in 0.1f..0.95f)
        pass(2_000)
        assertFalse(snow.isFalling)
        val end = snow.seconds
        pass(3_000)
        assertEquals("nothing goes on unseen", end, snow.seconds, 0f)
        assertEquals("the page is not made again for it", 1, pageMade)
    }

    @Test fun makesWayForAFinger() {
        open()
        rule.runOnUiThread { scope.launch { list.scroll { scrollBy(40f); kotlinx.coroutines.delay(2_000) } } }
        pass(400)
        assertFalse(snow.isFalling)
    }

    @Test fun aShortTouchEndsItToo() {
        open()
        rule.runOnUiThread { scope.launch { list.scroll { scrollBy(40f); kotlinx.coroutines.delay(60) } } }
        pass(600)
        assertFalse(snow.isFalling)
    }

    @Test fun isGoneOnAnotherPageAndDoesNotStartOverAtOnce() {
        open()
        go(false); pass(100)
        assertFalse(snow.isFalling)
        go(true); pass(3_000)
        assertFalse("a minute has to pass", snow.isFalling)
        go(false); pass(61_000)
        go(true); pass(3_000)
        assertTrue(snow.isFalling)
    }

    @Test fun staysAwayWithoutChristmas() { open(wanted = false); assertFalse(snow.isFalling) }
    @Test fun staysAwayWithLightEffects() { open(light = true); assertFalse(snow.isFalling) }
    @Test fun staysAwayWithoutABigPicture() { open(hero = false); assertFalse(snow.isFalling) }
}
