package com.pova.ui.data

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.pova.ui.data.db.PovaDatabase
import com.pova.ui.model.AccountViewModel
import com.pova.ui.model.AppSession
import com.pova.ui.model.LibraryViewModel
import com.pova.ui.model.ProfilesViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Accounts, against a local server that answers as Firebase's documentation says. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class AccountTest {
    @get:Rule val files = TemporaryFolder()
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val server = MockWebServer()
    private val asked = java.util.Collections.synchronizedList(mutableListOf<String>())
    private var stored: String? = null
    private var version = 0
    private var writes = 0
    /** Runs once between a device's reading and its writing. */
    @Volatile private var meanwhile: (() -> Unit)? = null
    private var refreshAnswer = 200

    @Before fun start() {
        server.dispatcher = object : Dispatcher() {
            private fun fail(code: Int, why: String) = MockResponse().setResponseCode(code).setBody("""{"error":{"code":$code,"message":"$why"}}""")
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path!!
                asked += request.method + " " + path
                val body = request.body.readUtf8()
                fun entered() = """{"idToken":"T1","refreshToken":"R1","expiresIn":"3600","localId":"U1","email":"asha@example.com"}"""
                return when {
                    "signUp" in path -> if ("taken@" in body) fail(400, "EMAIL_EXISTS") else MockResponse().setBody(entered())
                    "signInWithPassword" in path -> if ("\"right-one\"" in body) MockResponse().setBody(entered()) else fail(400, "INVALID_LOGIN_CREDENTIALS")
                    "signInWithIdp" in path -> if ("id_token=good" in body && "providerId=google.com" in body) MockResponse().setBody(entered()) else fail(400, "INVALID_IDP_RESPONSE : Bad token")
                    "sendOobCode" in path -> fail(400, "EMAIL_NOT_FOUND")
                    "accounts:delete" in path -> MockResponse().setBody("{}")
                    path.startsWith("/token") -> if (refreshAnswer == 200) MockResponse().setBody("""{"id_token":"T2","refresh_token":"R2","expires_in":"3600"}""") else fail(400, "TOKEN_EXPIRED")
                    request.getHeader("Authorization")?.startsWith("Bearer T") != true -> fail(403, "PERMISSION_DENIED")
                    request.method == "GET" -> {
                        val text = stored
                        val answer = if (text == null) fail(404, "NOT_FOUND")
                        else MockResponse().setBody(JSONObject().put("updateTime", "v$version").put("fields", JSONObject().put("data", JSONObject().put("stringValue", text))).toString())
                        meanwhile?.also { meanwhile = null }?.invoke()
                        answer
                    }
                    request.method == "PATCH" -> {
                        val only = path.substringAfter("currentDocument.")
                        if (only != if (stored == null) "exists=false" else "updateTime=v$version") return fail(400, "the stored version does not match the required base version")
                        store(JSONObject(body).getJSONObject("fields").getJSONObject("data").getString("stringValue"))
                        writes++
                        MockResponse().setBody("{}")
                    }
                    request.method == "DELETE" -> { stored = null; MockResponse().setBody("{}") }
                    else -> fail(404, "NOT_FOUND")
                }
            }
        }
        server.start()
    }
    @After fun stop() = server.shutdown()
    private fun store(text: String) { stored = text; version++ }

    private inner class Device(name: String) {
        /** Each device has settings of its own. */
        val own = object : android.content.ContextWrapper(context) {
            override fun getSharedPreferences(called: String, mode: Int) = super.getSharedPreferences("$name-$called", mode)
        }
        val storage = PovaStorage(own, Room.inMemoryDatabaseBuilder(context, PovaDatabase::class.java).build(), CoroutineScope(Dispatchers.IO)).also { it.saveString("profiles_json", ""); it.saveString("own_lists", "[]") }
        val session = AppSession(storage)
        val profiles = ProfilesViewModel(storage, session)
        val library = LibraryViewModel(storage, profiles, session)
        val folder = files.newFolder(name)
        val base = server.url("").toString().trimEnd('/')
        fun open() = PovaAccount(folder, "K", "P", base, base, base)
        val account = open()
        val model = AccountViewModel(storage, library, profiles, session, account)
        fun logIn() = runBlocking { account.logIn(" asha@example.com ", "right-one") }
        fun sync() = runBlocking { model.quietly() }
        val saved get() = library.savedItems.map { it.id }
        val progress get() = library.continueWatching.map { it.id to it.positionMs }
    }

    /** The same person, however they log in. Without a password, Google's window is what protects deleting. */
    @Test fun googleOpensTheAccountToo() {
        val phone = Device("phone"); val tv = Device("tv")
        tv.logIn(); tv.library.toggleSaved(title("tt1")); tv.sync()
        runBlocking { phone.account.logInWithGoogle(GoogleLogin("asha@example.com", "good")) }
        phone.sync()
        assertEquals(listOf("tt1"), phone.saved)
        assertTrue(phone.open().isGoogle); assertFalse(tv.account.isGoogle)

        fun why(block: suspend () -> Unit) = runBlocking { try { block(); "" } catch (e: AccountError) { e.reason } }
        assertEquals("INVALID_IDP_RESPONSE", why { Device("other").account.logInWithGoogle(GoogleLogin("asha@example.com", "bad")) })
        val before = asked.size
        assertEquals("OTHER_ACCOUNT", why { phone.account.delete(GoogleLogin("ravi@example.com", "good")) })
        assertEquals("Nothing may be asked for another account", before, asked.size)
        assertTrue(stored != null)
        assertEquals("", why { phone.account.delete(GoogleLogin("Asha@example.com", "good")) })
        assertEquals(null, stored); assertFalse(phone.account.isLoggedIn)
    }

    @Test fun twoDevicesEndUpTheSame() {
        val phone = Device("phone"); val tv = Device("tv")
        phone.logIn(); tv.logIn()
        phone.library.toggleSaved(title("tt1")); phone.library.toggleSaved(title("tt2"))
        phone.profiles.save(phone.profiles.profiles[0], "Asha", androidx.compose.ui.graphics.Color.Red, false, "fox")
        val list = phone.library.createList("Rainy days")!!
        phone.library.toggleInList(list, title("tt9"))
        tv.library.toggleSaved(title("tt3"))
        phone.sync(); tv.sync(); phone.sync()
        assertEquals(listOf("tt3", "tt2", "tt1"), phone.saved)
        assertEquals(phone.saved, tv.saved)
        assertEquals("Asha" to "fox", tv.profiles.activeProfile.name to tv.profiles.activeProfile.picture)
        assertEquals(listOf("tt9"), tv.library.itemsOf(tv.library.lists.single()).map { it.id })

        // Removing and going on watching travel too, each from its own side.
        phone.library.toggleSaved(title("tt2"))
        tv.library.updateContinueWatching(title("tt1"), null, null, 60_000, 600_000)
        tv.library.deleteList(tv.library.lists.single())
        phone.sync(); tv.sync(); phone.sync()
        assertEquals(listOf("tt3", "tt1"), tv.saved)
        assertEquals(listOf("tt1" to 60_000L), phone.progress)
        assertTrue(phone.library.lists.isEmpty())

        val before = writes
        phone.sync(); tv.sync()
        assertEquals("nothing changed, so nothing is written", before, writes)
    }

    private val red = androidx.compose.ui.graphics.Color.Red
    private fun Device.has(name: String) = library.of(profiles.profiles.first { it.name == name }.id)
    private fun Device.watchAs(name: String) { profiles.activeProfile = profiles.profiles.first { it.name == name } }

    @Test fun everyProfileKeepsItsOwnOnAllDevices() {
        val phone = Device("phone"); val tv = Device("tv")
        phone.logIn(); tv.logIn()
        phone.library.toggleSaved(title("tt1"))
        phone.profiles.save(null, "Ravi", red, false)
        assertEquals("starts empty", OwnLibrary(), phone.has("Ravi"))
        phone.library.toggleSaved(title("tt2")); phone.library.toggleWatched(title("tt3"))
        phone.library.toggleInList(phone.library.createList("Mine")!!, title("tt4"))
        phone.sync(); tv.sync()
        for (device in listOf(phone, tv)) {
            assertEquals(listOf("tt1"), device.has("Profile 1").saved.map { it.id })
            assertTrue(device.has("Profile 1").lists.isEmpty() && device.has("Profile 1").watched.isEmpty())
            assertEquals(listOf("tt2"), device.has("Ravi").saved.map { it.id })
            assertEquals(listOf("movie:tt3"), device.has("Ravi").watched)
            assertEquals(listOf("tt4"), device.has("Ravi").titles.values.single().map { it.id })
        }
        val before = writes
        phone.sync(); tv.sync()
        assertEquals("nothing changed, so nothing is written", before, writes)

        // A device with 1.0.0 knows one library, and leaves out the rest when it writes.
        store(keptFrom(stored!!).filterKeys { '@' !in it && it != PER_PERSON }.mapValues { (kind, rows) ->
            if (kind != "profiles") rows else Kept().apply { rows.forEach { (id, facts) -> put(id, facts - "main") } }
        }.toJson())
        tv.sync(); phone.sync(); tv.sync()
        for (device in listOf(phone, tv)) {
            assertEquals("not lost", listOf("tt2"), device.has("Ravi").saved.map { it.id })
            assertEquals(listOf("tt1"), device.has("Profile 1").saved.map { it.id })
        }

        // The first profile goes on the phone, while Ravi watches on the television.
        tv.watchAs("Ravi")
        tv.library.toggleSaved(title("tt5"))
        phone.profiles.deleteProfile(phone.profiles.profiles.first { it.name == "Profile 1" })
        phone.sync(); tv.sync(); phone.sync()
        for (device in listOf(phone, tv)) {
            assertEquals(listOf("Ravi"), device.profiles.profiles.map { it.name })
            assertEquals(listOf("tt5", "tt2"), device.has("Ravi").saved.map { it.id })
            assertEquals("also after a restart", listOf("tt5", "tt2"), device.storage.libraryOf(device.profiles.profiles.single().id).saved.map { it.id })
            assertEquals(listOf("tt4"), device.has("Ravi").titles.values.single().map { it.id })
        }

        // A new device, which has only its own "Profile 1", gets Ravi's things for Ravi.
        val other = Device("tablet")
        other.logIn(); other.sync()
        assertEquals(listOf("tt5", "tt2"), other.has("Ravi").saved.map { it.id })
        assertTrue(other.has("Profile 1").saved.isEmpty())
        phone.sync()
        assertEquals(listOf("tt5", "tt2"), phone.has("Ravi").saved.map { it.id })
    }

    @Test fun aFasterDeviceIsNotOverwritten() {
        val phone = Device("phone"); val tv = Device("tv")
        phone.logIn(); tv.logIn()
        phone.sync(); tv.sync()
        phone.library.toggleSaved(title("tt1")); tv.library.toggleSaved(title("tt2"))
        meanwhile = { tv.sync() }
        phone.sync()
        assertEquals(setOf("tt1", "tt2"), phone.saved.toSet())
        tv.sync()
        assertEquals(phone.saved, tv.saved)
    }

    @Test fun whatHappensDuringASyncIsKept() {
        val phone = Device("phone")
        phone.logIn(); phone.sync()
        phone.library.toggleSaved(title("tt1"))
        meanwhile = { phone.library.toggleSaved(title("tt2")) }
        phone.sync()
        assertEquals(setOf("tt1", "tt2"), phone.saved.toSet())
        phone.sync()
        assertTrue("tt2" in stored!!)
    }

    @Test fun onlyWhatBelongsThereGoesOnline() {
        val phone = Device("phone")
        phone.logIn()
        phone.library.toggleSaved(title("tt1").copy(addonBaseUrl = "https://addon.test/secretkey"))
        phone.profiles.save(phone.profiles.profiles[0], "Asha", androidx.compose.ui.graphics.Color.Red, false, "photo:12")
        phone.sync()
        assertFalse("secretkey" in stored!!)
        assertFalse("photo:12" in stored!!)
        phone.sync()
        assertEquals("the photo stays here", "photo:12", phone.profiles.profiles[0].picture)
        assertEquals("https://addon.test/secretkey", phone.library.savedItems[0].addonBaseUrl)
        val backup = runBlocking { phone.storage.exportBackupJson() }
        assertFalse("asha@example.com" in backup || "R1" in backup)
        assertFalse("the password is not kept", files.root.walk().filter { it.isFile }.any { "right-one" in it.readText() })
    }

    @Test fun staysLoggedInUntilTheLoginEnds() {
        val phone = Device("phone")
        phone.logIn()
        val later = phone.open()
        assertEquals("asha@example.com", later.email)
        runBlocking { later.sync({ emptyMap() }, {}) }
        assertTrue(asked.any { it.startsWith("POST /token") })
        refreshAnswer = 400
        val model = AccountViewModel(phone.storage, phone.library, phone.profiles, phone.session, phone.open())
        runBlocking { model.quietly() }
        assertEquals(null, model.email)
        assertEquals("Please log in again", phone.session.toastMessage)
    }

    @Test fun deletingNeedsThePasswordAndRemovesEverythingOnline() {
        val phone = Device("phone")
        phone.logIn(); phone.library.toggleSaved(title("tt1")); phone.sync()
        val wrong = runCatching { runBlocking { phone.account.delete("wrong") } }.exceptionOrNull() as AccountError
        assertEquals("INVALID_LOGIN_CREDENTIALS", wrong.reason)
        assertTrue(phone.account.isLoggedIn && stored != null)
        runBlocking { phone.account.delete("right-one") }
        assertEquals(null, stored)
        assertTrue(asked.last().startsWith("POST /accounts:delete"))
        assertFalse(phone.account.isLoggedIn || phone.open().isLoggedIn)
        assertEquals("what is here stays", listOf("tt1"), phone.saved)
    }

    @Test fun nobodyLearnsWhoHasAnAccount() = runBlocking { Device("phone").account.sendPasswordEmail("nobody@example.com", "en") }

    @Test fun withoutAProjectThereAreNoAccounts() {
        assertFalse(PovaAccount(files.root, "", "").isReady)
    }
}
