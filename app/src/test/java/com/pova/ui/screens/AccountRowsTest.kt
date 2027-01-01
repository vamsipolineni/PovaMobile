package com.pova.ui.screens

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import com.pova.ui.data.PovaStorage
import com.pova.ui.data.db.PovaDatabase
import com.pova.ui.model.MainTab
import com.pova.ui.model.PovaAppState
import com.pova.ui.model.rememberPovaAppState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Every row of the account page opens the thing it names. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34], qualifiers = "w390dp-h1400dp-xhdpi")
class AccountRowsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun rowsOpenWhatTheyName() {
        lateinit var state: PovaAppState
        val storage = PovaStorage(rule.activity, Room.inMemoryDatabaseBuilder(rule.activity, PovaDatabase::class.java).build(), CoroutineScope(Dispatchers.IO))
        runBlocking { storage.hydrate() }
        rule.setContent { state = rememberPovaAppState(storage); Column { AccountPage(state) } }
        fun tap(row: String): Triple<MainTab, String?, String> {
            rule.runOnUiThread { state.currentTab = MainTab.SETTINGS; state.settingsSubRoute = "login"; state.librarySubTab = "Lists" }
            rule.onNodeWithText(row).performClick()
            return Triple(state.currentTab, state.settingsSubRoute, state.librarySubTab)
        }
        assertEquals(Triple(MainTab.SETTINGS, "profiles", "Lists"), tap("Profiles"))
        assertEquals(Triple(MainTab.LIBRARY, null, "Saved"), tap("Your library"))
        assertEquals(Triple(MainTab.SETTINGS, "discovery", "Lists"), tap("Add-ons"))
        assertEquals(Triple(MainTab.SETTINGS, "profiles", "Lists"), tap("Photos and PINs"))
        assertEquals(Triple(MainTab.LIBRARY, null, "Downloads"), tap("Downloads"))
    }
}
