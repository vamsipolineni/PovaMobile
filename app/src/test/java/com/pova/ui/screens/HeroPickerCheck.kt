package com.pova.ui.screens

import android.app.Application
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.pova.ui.data.*
import com.pova.ui.data.db.PovaDatabase
import com.pova.ui.model.*
import com.pova.ui.theme.*
import kotlinx.coroutines.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34], qualifiers = "w390dp-h1600dp-xhdpi")
class HeroPickerCheck {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, PovaDatabase::class.java).build()
    private val scope = CoroutineScope(Dispatchers.IO)
    private val storage = PovaStorage(context, db, scope)
    private lateinit var state: PovaAppState
    private var page by mutableIntStateOf(0)

    @Before fun openPicker() {
        runBlocking { storage.hydrate() }
        rule.setContent {
            PovaTheme(Color.Green, PovaLook.ARTWORK, 1f) {
                val s = rememberPovaAppState(storage)
                remember(s) {
                    state = s
                    for (key in listOf("Alpha","Beta","Gamma")) {
                        s.catalog.catalogRows.add(CatalogRow(key, key, (1..5).map {
                            CatalogItem("$key$it","movie","$key$it",null,null,description="",year="",rating="",genres=emptyList(),addonName="Test",addonBaseUrl="https://example.test")
                        }))
                    }
                    true
                }
                key(page) { Column(Modifier.verticalScroll(rememberScrollState())) { HeroChoice(s) } }
            }
        }
        rule.waitForIdle()
        tap("Or use up to two add-on rows")
    }

    private fun tap(label: String) {
        rule.onNodeWithText(label).performScrollTo().performClick()
        rule.waitForIdle()
    }

    @After fun closePicker() {
        scope.cancel()
        db.close()
    }

    @Test fun savesBothRowsAndRestoresChecksInSelectionOrder() {
        tap("Beta")
        tap("Alpha")
        rule.onAllNodesWithContentDescription("Chosen", useUnmergedTree=true).assertCountEquals(2)
        assertTrue(state.heroSourceRowKeys.isEmpty())
        tap("Use these · 2 of 2")
        assertEquals("Beta,Alpha",storage.getString("hero_source_keys",""))
        assertEquals("Beta · Alpha",heroChoiceNames(state))
        rule.onNodeWithText("Beta").assertDoesNotExist()
        rule.runOnIdle { page++ }
        rule.onNodeWithText("Beta").assertDoesNotExist()
        rule.onNodeWithText("Use these · 2 of 2").assertExists()
        tap("Or use up to two add-on rows")
        rule.onAllNodesWithContentDescription("Chosen", useUnmergedTree = true).assertCountEquals(2)
        tap("Or use up to two add-on rows")
        rule.runOnIdle { page++ }
        rule.onNodeWithText("Alpha").assertDoesNotExist()
        rule.onNodeWithText("Use these · 2 of 2").assertExists()
        val restored = SettingsViewModel(storage, AppSession(storage))
        assertEquals(listOf("Beta", "Alpha"), restored.heroSourceRowKeys.toList())
    }

    @Test fun alternatesRowsAndRemovesOverlappingTitles() {
        rule.runOnIdle {
            val rows = state.catalog.catalogRows
            val first = rows[0].items.first()
            rows[1] = rows[1].copy(items = listOf(first) + rows[1].items.drop(1))
        }
        tap("Alpha")
        tap("Beta")
        tap("Use these · 2 of 2")
        assertEquals(listOf("Alpha1", "Alpha2", "Beta2", "Alpha3", "Beta3", "Alpha4", "Beta4"),
            state.heroItems.map { it.id })
    }

    @Test fun thirdChoiceReplacesOldestAndTappingAgainDeselects() {
        tap("Beta")
        tap("Alpha")
        tap("Gamma")
        tap("Use these · 2 of 2")
        assertEquals(listOf("Alpha","Gamma"),state.heroSourceRowKeys.toList())
        tap("Or use up to two add-on rows")
        tap("Alpha")
        tap("Use these · 1 of 2")
        assertEquals(listOf("Gamma"),state.heroSourceRowKeys.toList())
        assertEquals(5,state.heroItems.size)
    }
}
