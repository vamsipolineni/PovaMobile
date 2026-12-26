package com.pova.ui

import android.content.pm.PackageManager
import android.view.KeyEvent
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.github.takahirom.roborazzi.captureRoboImage
import com.pova.ui.data.AddonCatalog
import com.pova.ui.data.InstalledAddon
import kotlinx.coroutines.async
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/** The real application on a television, used with nothing but the keys of a remote. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-television-xhdpi")
class TvRemoteTest {
    @get:Rule val rule = createEmptyComposeRule()
    @get:Rule val test = org.junit.rules.TestName()
    private val server = MockWebServer()
    private lateinit var scenario: ActivityScenario<MainActivity>

    @Before fun start() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val film = { n: Int -> """{"id":"tt$n","type":"movie","name":"Film $n","releaseInfo":"2024","description":"About film $n.","genres":["Drama"]}""" }
                val path = request.path!!
                val body = when {
                    path.startsWith("/catalog") -> """{"metas":[${(1..12).joinToString { film(it) }}]}"""
                    path.startsWith("/meta") -> """{"meta":${film(path.filter(Char::isDigit).toInt())}}"""
                    path.startsWith("/stream") -> """{"streams":[{"name":"Test 1080p","title":"Film.1080p.mkv","url":"${server.url("/v.mp4")}"}]}"""
                    else -> return MockResponse().setResponseCode(404)
                }
                return MockResponse().setHeader("Content-Type", "application/json").setBody(body)
            }
        }
        server.start()
        val context = ApplicationProvider.getApplicationContext<PovaApp>()
        shadowOf(context.packageManager).setSystemFeature(PackageManager.FEATURE_LEANBACK, true)
        val base = server.url("/").toString().trimEnd('/')
        // Loading needs the main thread now and then, so it cannot simply be blocked here.
        val ready = PovaApp.scope.async { PovaApp.ready() }
        while (!ready.isCompleted) { ShadowLooper.idleMainLooper(); Thread.sleep(5) }
        context.storage.saveString("hero_style", if (test.methodName.startsWith("three")) "THREE" else "WIDE")
        if (test.methodName.startsWith("account")) {
            val net = context.getSystemService(android.net.ConnectivityManager::class.java)
            val able = org.robolectric.shadows.ShadowNetworkCapabilities.newInstance()
            listOf(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET, android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED).forEach { shadowOf(able).addCapability(it) }
            shadowOf(net).setNetworkCapabilities(net.activeNetwork, able)
        }
        context.storage.saveBool("account_asked", !test.methodName.startsWith("account"))
        context.storage.saveAddons(
            listOf(
                InstalledAddon(
                    "a", "Test", "", "$base/manifest.json", base, "1", listOf("movie"), listOf("catalog", "meta", "stream"),
                    listOf(AddonCatalog("movie", "top", "Top"), AddonCatalog("movie", "new", "New")),
                ),
            ),
        )
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        rule.mainClock.autoAdvance = false
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    @After fun stop() {
        scenario.close()
        server.shutdown()
    }

    private fun pass(ms: Long) = repeat((ms / 100).toInt()) { rule.mainClock.advanceTimeBy(100); Thread.sleep(8) }

    private fun press(key: Int, times: Int = 1) = repeat(times) {
        scenario.onActivity {
            it.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
            it.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
        }
        pass(500)
        println("KEY $key -> ${focused()}")
    }

    private fun words(node: SemanticsNode): List<String> =
        node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
            node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() + node.children.flatMap(::words)

    private fun focused(): String =
        rule.onAllNodes(isFocused(), useUnmergedTree = true).fetchSemanticsNodes().joinToString("|") { words(it).joinToString(",") + " @" + it.boundsInRoot }

    private fun shows(text: String) = rule.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()

    private fun waitFor(text: String) {
        val end = System.currentTimeMillis() + 20_000
        while (!shows(text) && System.currentTimeMillis() < end) pass(200)
        assertTrue("\"$text\" never appeared; the remote is on: ${focused()}", shows(text))
    }

    private fun shot(name: String) = System.getProperty("tv.shots")?.let { rule.onAllNodes(isRoot())[0].captureRoboImage("$it/$name.png") }

    private fun on(text: String) {
        // Pictures and answers come on threads of their own, so on a busy machine this can take a moment.
        val end = System.currentTimeMillis() + 8_000
        while (text !in focused() && System.currentTimeMillis() < end) pass(100)
        assertTrue("The remote should be on \"$text\" but is on: ${focused()}", text in focused())
    }

    @Test fun homeDetailsAndOptionsWorkWithARemote() {
        waitFor("Film 1"); pass(1500); on("Home"); shot("1")
        press(KeyEvent.KEYCODE_DPAD_RIGHT); on("Film 1"); shot("2")
        press(KeyEvent.KEYCODE_DPAD_DOWN); on("Film"); shot("3")
        press(KeyEvent.KEYCODE_DPAD_RIGHT, 2); shot("4")
        // The film, not the exact place: a card may come back a pixel or two further on.
        val film = focused().substringBefore(" @").substringBefore(',')
        press(KeyEvent.KEYCODE_DPAD_CENTER); pass(1500); on("Play"); shot("5")
        press(KeyEvent.KEYCODE_DPAD_DOWN); on("Watched"); shot("6")
        press(KeyEvent.KEYCODE_DPAD_LEFT); on("Lists")
        press(KeyEvent.KEYCODE_DPAD_CENTER); pass(900); shot("7"); println("LISTS ${focused()}")
        press(KeyEvent.KEYCODE_BACK); pass(600); println("LISTS CLOSED ${focused()}"); shot("8")
        press(KeyEvent.KEYCODE_BACK); pass(1500); on(film)
        press(KeyEvent.KEYCODE_MENU); pass(800); on("Play"); shot("9")
        press(KeyEvent.KEYCODE_DPAD_DOWN); on("Save")
        press(KeyEvent.KEYCODE_BACK); pass(800); assertTrue("The options stayed open", !shows("Share")); on(film); shot("10")
    }

    @Test fun threeForTonightWorksWithARemote() {
        waitFor("Film 1"); pass(1000)
        if ("Play" !in focused()) press(KeyEvent.KEYCODE_DPAD_RIGHT)
        on("Play"); shot("32"); println("LARGE ${focused()}")
        press(KeyEvent.KEYCODE_DPAD_RIGHT); shot("33"); val small = focused(); println("SMALL $small")
        press(KeyEvent.KEYCODE_DPAD_CENTER); pass(700); shot("34")
        on(small.substringBefore(',')); println("NOW LARGE ${focused()}")
        assertTrue("The small card did not grow", "Play" in focused())
    }

    /** Only in a build with firebase.properties: without it there are no accounts. */
    @Test fun accountPageWorksWithARemote() {
        org.junit.Assume.assumeTrue(BuildConfig.FIREBASE_KEY.isNotBlank())
        waitFor("Welcome back"); pass(800); shot("40"); println("FIRST ${focused()}")
        press(KeyEvent.KEYCODE_DPAD_UP, 6); press(KeyEvent.KEYCODE_DPAD_LEFT); on("Sign up")
        press(KeyEvent.KEYCODE_DPAD_CENTER); waitFor("Create your account")
        press(KeyEvent.KEYCODE_DPAD_DOWN); on("Email"); shot("41")
        press(KeyEvent.KEYCODE_DPAD_DOWN); on("Password")
        press(KeyEvent.KEYCODE_DPAD_RIGHT); on("Show password"); press(KeyEvent.KEYCODE_DPAD_CENTER); on("Hide password")
        press(KeyEvent.KEYCODE_DPAD_DOWN); on("Sign up"); press(KeyEvent.KEYCODE_DPAD_CENTER); waitFor("Check your email address"); shot("42")
        press(KeyEvent.KEYCODE_DPAD_DOWN); on("Use without an account")
        press(KeyEvent.KEYCODE_DPAD_CENTER); waitFor("Film 1"); pass(800)
        assertTrue("The page did not close", !shows("Create your account"))
    }

    @Test fun everyTabCanBeReachedAndLeft() {
        waitFor("Film 1"); pass(1500); on("Home")
        press(KeyEvent.KEYCODE_DPAD_DOWN); on("Search"); press(KeyEvent.KEYCODE_DPAD_CENTER); pass(800)
        press(KeyEvent.KEYCODE_DPAD_RIGHT); println("SEARCH ${focused()}"); shot("20"); press(KeyEvent.KEYCODE_DPAD_DOWN, 2); shot("21"); press(KeyEvent.KEYCODE_DPAD_LEFT, 4)
        shot("22"); println("LEFT ${focused()}")
        press(KeyEvent.KEYCODE_DPAD_DOWN, 4); on("Settings"); press(KeyEvent.KEYCODE_DPAD_UP); on("Library"); press(KeyEvent.KEYCODE_DPAD_CENTER); pass(800)
        press(KeyEvent.KEYCODE_DPAD_RIGHT); shot("23"); press(KeyEvent.KEYCODE_DPAD_LEFT, 4); println("LEFT ${focused()}")
        press(KeyEvent.KEYCODE_DPAD_DOWN, 4); on("Settings"); press(KeyEvent.KEYCODE_DPAD_CENTER); pass(800)
        press(KeyEvent.KEYCODE_DPAD_RIGHT); on("Playback"); shot("24")
        press(KeyEvent.KEYCODE_DPAD_CENTER); pass(900); println("SUB ${focused()}"); shot("25")
        press(KeyEvent.KEYCODE_DPAD_DOWN, 2); on("Skip intro"); shot("26")
        press(KeyEvent.KEYCODE_BACK); pass(900); on("Settings"); shot("27")
    }
}
