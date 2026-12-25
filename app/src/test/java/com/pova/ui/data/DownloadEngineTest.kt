package com.pova.ui.data

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.random.Random

class DownloadEngineTest {
    @get:Rule val folder = TemporaryFolder()
    private val server = MockWebServer()
    private val content = Random(7).nextBytes(3_000_000)
    private val served = AtomicLong()

    @Before fun start() = server.start()
    @After fun stop() = server.shutdown()

    private fun ranges(cutFirst: Int = 0) = object : Dispatcher() {
        val cuts = AtomicInteger(cutFirst)
        override fun dispatch(request: RecordedRequest): MockResponse {
            val (from, to) = request.getHeader("Range")!!.removePrefix("bytes=").split('-').map { it.toInt() }
            val body = content.copyOfRange(from, to + 1)
            if (body.size > 1) served.addAndGet(body.size.toLong())
            return MockResponse().setResponseCode(206)
                .setHeader("Content-Range", "bytes $from-$to/${content.size}")
                .setBody(Buffer().write(body)).apply {
                    if (body.size > 1 && cuts.getAndDecrement() > 0) socketPolicy = SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY
                }
        }
    }

    private fun task(plan: String = "", file: File = folder.newFile()) = FastDownloadTask(
        "t", "Title", "Addon", "p1", server.url("/v.mp4").toString(), mapOf("Referer" to "https://ref"), file.path, plan = plan,
    )

    private fun run(task: FastDownloadTask) = runBlocking { task.execute(DownloadEngine(OkHttpClient(), retryDelayMs = 1)) {} }

    @Test fun downloadsInPartsAndSendsTheSourcesHeaders() {
        server.dispatcher = ranges()
        val task = task()
        run(task)
        assertEquals(task.errorMessage, FastDownloadStatus.COMPLETED, task.status)
        assertArrayEquals(content, File(task.filePath).readBytes())
        assertEquals("https://ref", server.takeRequest().getHeader("Referer"))
        assertEquals(7, server.requestCount)
    }

    @Test fun resumingFetchesOnlyWhatIsMissing() {
        server.dispatcher = ranges()
        val file = folder.newFile()
        val half = content.size / 2
        file.writeBytes(content.copyOf(half) + ByteArray(content.size - half))
        val plan = DownloadPlan.split(content.size.toLong(), 2).mapIndexed { i, p -> if (i == 0) p.copy(next = p.end + 1) else p }
        run(task(DownloadPlan.encode(plan), file))
        assertArrayEquals(content, file.readBytes())
        assertEquals((content.size - half).toLong(), served.get())
    }

    @Test fun aDroppedConnectionContinues() {
        server.dispatcher = ranges(cutFirst = 3)
        val task = task()
        run(task)
        assertEquals(task.errorMessage, FastDownloadStatus.COMPLETED, task.status)
        assertArrayEquals(content, File(task.filePath).readBytes())
    }

    @Test fun serversWithoutRangesStillWork() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = MockResponse().setBody(Buffer().write(content))
        }
        val task = task()
        run(task)
        assertEquals(FastDownloadStatus.COMPLETED, task.status)
        assertArrayEquals(content, File(task.filePath).readBytes())
    }

    @Test fun aMissingFileFailsAtOnce() {
        server.enqueue(MockResponse().setResponseCode(404))
        val task = task()
        run(task)
        assertEquals(FastDownloadStatus.FAILED, task.status)
        assertTrue(task.errorMessage.contains("404"))
        assertEquals(1, server.requestCount)
    }

    @Test fun aServerThatAllowsOneConnectionIsAskedOneAfterTheOther() {
        val open = AtomicInteger()
        val plain = ranges()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (request.getHeader("Range") == "bytes=0-0") return plain.dispatch(request)
                val busy = open.incrementAndGet()
                Thread.sleep(40)
                open.decrementAndGet()
                return if (busy > 1) MockResponse().setResponseCode(403) else plain.dispatch(request)
            }
        }
        val task = task()
        run(task)
        assertEquals(task.errorMessage, FastDownloadStatus.COMPLETED, task.status)
        assertArrayEquals(content, File(task.filePath).readBytes())
    }

    @Test fun aServerThatRefusesOneByteStillGivesTheFile() {
        val plain = ranges()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = when (val range = request.getHeader("Range")) {
                "bytes=0-0" -> MockResponse().setResponseCode(403)
                "bytes=0-" -> MockResponse().setResponseCode(206).setHeader("Content-Range", "bytes 0-${content.size - 1}/${content.size}").setBody(Buffer().write(content))
                else -> plain.dispatch(request).also { requireNotNull(range) }
            }
        }
        val task = task()
        run(task)
        assertEquals(task.errorMessage, FastDownloadStatus.COMPLETED, task.status)
        assertArrayEquals(content, File(task.filePath).readBytes())
        assertTrue(server.takeRequest().getHeader("User-Agent")!!.startsWith("okhttp").not())
    }

    @Test fun aLinkThatRanOutIsReplacedAndTheDownloadGoesOn() {
        val plain = ranges()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = if ("new" in request.path!!) plain.dispatch(request) else MockResponse().setResponseCode(403)
        }
        val task = task()
        runBlocking { task.execute(DownloadEngine(OkHttpClient(), retryDelayMs = 1), { it.url = server.url("/new.mp4").toString(); true }) {} }
        assertEquals(task.errorMessage, FastDownloadStatus.COMPLETED, task.status)
        val refused = task()
        run(refused)
        assertEquals(FastDownloadStatus.FAILED, refused.status)
        assertTrue(refused.errorMessage, "403" in refused.errorMessage && "another source" in refused.errorMessage)
    }

    @Test fun aNewLinkIsOnlyTakenForTheSameKindOfFile() {
        fun source(name: String, title: String, url: String) = StreamSource(name, title, url, "Addon")
        val taste = SourceTaste("Addon", "Addon 1080p", SourceQuality.FULL_HD)
        val other = source("Addon 4K", "Film 2160p", "https://a/x/other.mkv?t=2")
        val same = source("Whatever", "Film 1080p", "https://b/y/film.mkv?t=2")
        assertEquals(same, com.pova.ui.work.sameSource("https://a/x/film.mkv?t=1", taste, listOf(other, same)))
        assertEquals(null, com.pova.ui.work.sameSource("https://a/x/film.mkv?t=1", taste, listOf(other)))
    }
}
