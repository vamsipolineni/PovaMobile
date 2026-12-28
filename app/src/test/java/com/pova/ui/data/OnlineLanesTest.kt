package com.pova.ui.data

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** TMDB answers a page that somebody opened before the rows of Home and the filters of Discover. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class OnlineLanesTest {
    private val server = MockWebServer()
    private val asked = AtomicInteger()

    @Before fun start() {
        Online.start(ApplicationProvider.getApplicationContext())
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                asked.incrementAndGet()
                return MockResponse().setBody("""{"ok":true}""").setHeadersDelay(400, TimeUnit.MILLISECONDS)
            }
        }
        server.start()
    }

    @After fun stop() = server.shutdown()

    @Test fun anOpenPageDoesNotWaitForTheRows() = runBlocking {
        val rows = launch(Online.InBackground) { repeat(40) { n -> launch { Online.json(server.url("/row/$n").toString()) } } }
        delay(300)
        val from = System.nanoTime()
        assertEquals(true, Online.json(server.url("/page").toString())?.optBoolean("ok"))
        val took = (System.nanoTime() - from) / 1_000_000
        rows.cancel()
        // Behind the forty rows it would be several seconds.
        assertTrue("took $took ms", took < 1_500)
    }

    @Test fun theSameQuestionIsSentOnce() = runBlocking {
        val url = server.url("/same").toString()
        val answers = List(5) { async { Online.json(url)?.optBoolean("ok") } }.awaitAll()
        assertEquals(List(5) { true }, answers)
        assertEquals(1, asked.get())
    }
}
