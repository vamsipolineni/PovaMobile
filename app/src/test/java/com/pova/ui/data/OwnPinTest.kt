package com.pova.ui.data

import android.app.Application
import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.pova.ui.data.db.PovaDatabase
import com.pova.ui.model.AppSession
import com.pova.ui.model.ProfilesViewModel
import com.pova.ui.work.started
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Every person can have a PIN, and pova remembers who watched last. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class OwnPinTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, PovaDatabase::class.java).allowMainThreadQueries().build()
    private val storage = PovaStorage(context, db, CoroutineScope(Dispatchers.IO)).also { runBlocking { it.hydrate() } }
    private fun app() = ProfilesViewModel(storage, AppSession(storage))
    private fun ProfilesViewModel.named(name: String) = profiles.first { it.name == name }
    private fun three() = app().apply {
        save(profiles.first(), "Asha", Color.Red, false)
        profiles.add(com.pova.ui.model.UserProfile("p2", "Ravi", "R", Color.Blue))
        profiles.add(com.pova.ui.model.UserProfile("p3", "Meena", "M", Color.Green))
        persistProfiles()
    }

    @Test fun everybodyHasTheirOwn() {
        val people = three()
        people.lock(people.named("Asha"), "1111")
        people.lock(people.named("Ravi"), "2222")
        assertTrue(PinLock(storage, "p1").opens("1111") && PinLock(storage, "p2").opens("2222"))
        assertFalse(PinLock(storage, "p1").opens("2222"))
        assertFalse("the one for grown-ups is another", PinLock(storage).isSet)
        val again = app()
        assertEquals(listOf(true, true, false), again.profiles.map(again::isLocked))
        assertFalse("not in a backup", runBlocking { storage.exportBackupJson() }.contains("kids_pin"))
        again.lock(again.named("Asha"), null)
        assertEquals(listOf(false, true, false), app().run { profiles.map(::isLocked) })
    }

    @Test fun guessingOneTakesTimeAndLeavesTheOthersAlone() {
        val people = three()
        people.profiles.take(2).forEach { people.lock(it, "4821") }
        repeat(5) { PinLock(storage, "p1").opens("0000") }
        assertFalse(PinLock(storage, "p1").opens("4821"))
        assertTrue(PinLock(storage, "p2").opens("4821"))
    }

    @Test fun thePinGoesWithTheProfile() {
        val people = three()
        people.lock(people.named("Ravi"), "2222")
        people.deleteProfile(people.named("Ravi"))
        assertFalse(PinLock(storage, "p2").isSet)
    }

    @Test fun povaKnowsWhoWasLast() {
        three().run { activeProfile = named("Ravi") }
        assertEquals("Ravi", app().activeProfile.name)
        assertEquals("p2", storage.lastPerson)
        assertTrue(app().opensItself)
        app().opensItself = false
        assertFalse(app().opensItself)
    }

    @Test fun nobodyLandsInALockedProfileWithoutAQuestion() {
        var asked = 0
        val people = three()
        people.onLocked = { asked++ }
        people.lock(people.named("Asha"), "1111")
        people.activeProfile = people.named("Meena")
        people.deleteProfile(people.named("Meena"))
        assertEquals("somebody without a PIN is next", "Ravi" to 0, people.activeProfile.name to asked)
        people.deleteProfile(people.named("Ravi"))
        assertEquals("only one with a PIN is left", "Asha" to 1, people.activeProfile.name to asked)
    }

    @Test fun theHomeScreenDoesNotShowWhatALockedOneWatches() {
        val people = three()
        storage.saveCatalogItems(PovaStorage.PROGRESS, listOf(title("tt1").copy(addonBaseUrl = "", positionMs = 60_000, durationMs = 600_000)))
        assertEquals(1, started(storage).size)
        people.lock(people.activeProfile, "1111")
        assertEquals(0, started(storage).size)
    }
}
