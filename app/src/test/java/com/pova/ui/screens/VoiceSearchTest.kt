package com.pova.ui.screens

import android.app.Activity
import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import com.pova.ui.data.InstalledAddon
import com.pova.ui.data.PovaStorage
import com.pova.ui.data.db.PovaDatabase
import com.pova.ui.model.PovaAppState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import com.pova.ui.model.rememberPovaAppState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The microphone in the search field. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class VoiceSearchTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private lateinit var state: PovaAppState

    private fun open(canListen: Boolean) {
        if (canListen) shadowOf(rule.activity.packageManager).run {
            val window = ComponentName("speech", "speech.Window")
            addActivityIfNotPresent(window)
            addIntentFilterForActivity(window, IntentFilter(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply { addCategory(Intent.CATEGORY_DEFAULT) })
        }
        val storage = PovaStorage(rule.activity, Room.inMemoryDatabaseBuilder(rule.activity, PovaDatabase::class.java).build(), CoroutineScope(Dispatchers.IO))
        runBlocking { storage.hydrate() }
        storage.saveAddons(listOf(InstalledAddon("a", "Test", "", "http://localhost:1/manifest.json", "http://localhost:1", "1", listOf("movie"), listOf("catalog"), emptyList())))
        rule.mainClock.autoAdvance = false
        rule.setContent {
            state = rememberPovaAppState(storage)
            remember { state.isOffline = false; true }
            SearchScreen(state)
        }
        rule.mainClock.advanceTimeBy(500)
    }

    @Test fun whatIsSaidIsSearched() {
        open(canListen = true)
        rule.onNodeWithContentDescription("Search by voice").assertIsDisplayed().performClick()
        rule.mainClock.advanceTimeBy(100)
        val asked = shadowOf(rule.activity).nextStartedActivityForResult
        assertEquals(RecognizerIntent.ACTION_RECOGNIZE_SPEECH, asked.intent.action)
        assertEquals("Say the name of a film or series", asked.intent.getStringExtra(RecognizerIntent.EXTRA_PROMPT))
        shadowOf(rule.activity).receiveResult(asked.intent, Activity.RESULT_OK, Intent().putStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS, arrayListOf("Baahubali.")))
        rule.mainClock.advanceTimeBy(100)
        assertEquals("Baahubali", state.searchQuery)
        repeat(5) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); rule.mainClock.advanceTimeBy(100) }
        rule.onNodeWithContentDescription("Clear").assertIsDisplayed()
    }

    /** With the microphone allowed, pova listens in its own window, and the one of the phone stays closed. */
    @Test fun povaListensInItsOwnWindow() {
        val service = ComponentName("speech", "speech.Service")
        shadowOf(rule.activity.packageManager).run {
            addServiceIfNotPresent(service)
            addIntentFilterForService(service, IntentFilter(android.speech.RecognitionService.SERVICE_INTERFACE))
        }
        shadowOf(rule.activity.application).grantPermissions(android.Manifest.permission.RECORD_AUDIO)
        open(canListen = true)
        fun settle() = repeat(8) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); rule.mainClock.advanceTimeBy(100) }
        fun words(text: String) = android.os.Bundle().apply { putStringArrayList(android.speech.SpeechRecognizer.RESULTS_RECOGNITION, arrayListOf(text)) }
        rule.onNodeWithContentDescription("Search by voice").performClick()
        settle()
        rule.onNodeWithText("Listening…").assertIsDisplayed()
        val ears = shadowOf(org.robolectric.shadows.ShadowSpeechRecognizer.getLatestSpeechRecognizer())
        ears.triggerOnError(android.speech.SpeechRecognizer.ERROR_NO_MATCH); settle()
        rule.onNodeWithText("Nothing was heard.").assertIsDisplayed()
        rule.onNodeWithContentDescription("Try again").performClick(); settle()
        ears.triggerOnPartialResults(words("Baahu")); settle()
        rule.onNodeWithText("Baahu").assertIsDisplayed()
        ears.triggerOnResults(words("Baahubali.")); settle()
        assertEquals("Baahubali", state.searchQuery)
        rule.onNodeWithText("Listening…").assertDoesNotExist()
        assertNull(shadowOf(rule.activity).nextStartedActivityForResult)
    }

    @Test fun sayingNothingChangesNothing() {
        open(canListen = true)
        rule.onNodeWithContentDescription("Search by voice").performClick()
        rule.mainClock.advanceTimeBy(100)
        shadowOf(rule.activity).receiveResult(shadowOf(rule.activity).nextStartedActivityForResult.intent, Activity.RESULT_CANCELED, null)
        rule.mainClock.advanceTimeBy(100)
        assertEquals("", state.searchQuery)
    }

    @Test fun aPhoneThatCannotListenHasNoMicrophone() {
        open(canListen = false)
        rule.onNodeWithContentDescription("Search by voice").assertDoesNotExist()
    }

    @Test fun onlyTheWordsAreTaken() {
        assertEquals("RRR", Spoken.heard(listOf(" ", " RRR. ")))
        assertNull(Spoken.heard(emptyList())); assertNull(Spoken.heard(null)); assertNull(Spoken.heard(listOf(".")))
    }
}
