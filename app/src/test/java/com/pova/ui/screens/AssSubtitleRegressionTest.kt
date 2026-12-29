package com.pova.ui.screens

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.extractor.text.DefaultSubtitleParserFactory
import androidx.media3.extractor.text.SubtitleParser
import androidx.test.core.app.ApplicationProvider
import com.pova.ui.data.AddonRepository
import com.pova.ui.data.InstalledAddon
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class AssSubtitleRegressionTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val ass = """[Script Info]
ScriptType: v4.00+
[Events]
Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
Dialogue: 0,0:00:01.00,0:00:04.00,Default,,0,0,0,,At the harbour"""

    private fun document(text: String): String {
        val uri = Uri.parse("content://test/subtitle/123")
        shadowOf(context.contentResolver).registerInputStream(uri, text.byteInputStream())
        return uri.toString()
    }

    @Test fun importedAssReachesMedia3WithTextAndTiming() = runBlocking {
        val file = prepareOrbitCaption(context, document("\uFEFF" + ass))
        assertEquals("ass", file.extension)
        val parser = DefaultSubtitleParserFactory().create(Format.Builder().setSampleMimeType(MimeTypes.TEXT_SSA).build())
        val lines = mutableListOf<String>()
        parser.parse(file.readBytes(), SubtitleParser.OutputOptions.allCues()) { group ->
            assertEquals(1_000_000L, group.startTimeUs)
            assertEquals(3_000_000L, group.durationUs)
            group.cues.forEach { lines.add(it.text.toString()) }
        }
        assertEquals(listOf("At the harbour"), lines)
    }

    @Test fun extensionlessAddonTrackUsesBodyForDetection() = runBlocking {
        MockWebServer().use { server ->
            server.start()
            val base = server.url("/").toString().trimEnd('/')
            val addon = InstalledAddon("a", "Test", "", "$base/manifest.json", base, "1",
                listOf("movie"), listOf("subtitles"), emptyList())
            val url = "https://captions.test/track/42?lang=en"
            server.enqueue(MockResponse().setBody("""{"subtitles":[{"lang":"eng","url":"$url"}]}"""))
            val track = AddonRepository.fetchCaptions(addon, "movie", "tt42").single()
            assertEquals(url, track.second)
            // Use the same body detector as the HTTPS loader, without contacting a provider.
            val bodies = mapOf(url to ass.replace("\n", "\r\n"))
            assertEquals(".ass", captionSuffix(bodies.getValue(track.second)))
        }
    }

    @Test fun invalidDocumentIsRejectedBeforeCreatingACachedTrack() {
        val dir = context.cacheDir.resolve("orbit-captions")
        val before = dir.list().orEmpty().toSet()
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { prepareOrbitCaption(context, document("[Events]\nNo dialogue here")) }
        }
        assertEquals(before, dir.list().orEmpty().toSet())
    }
}
