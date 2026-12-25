package com.pova.ui

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The real application and activity, from a first start to Home after the launch animation. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class LaunchTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun aFirstStartReachesHome() {
        rule.mainClock.autoAdvance = false
        val deadline = System.currentTimeMillis() + 30_000
        // The dock of the phone names its icons; the side bar of the television has words.
        fun shown() = rule.onAllNodes(hasContentDescription("Library") or hasText("Library")).fetchSemanticsNodes().isNotEmpty()
        while (!shown() && System.currentTimeMillis() < deadline) {
            rule.mainClock.advanceTimeBy(200)
            Thread.sleep(20)
        }
        assertTrue("Home never appeared", shown())
    }
}
