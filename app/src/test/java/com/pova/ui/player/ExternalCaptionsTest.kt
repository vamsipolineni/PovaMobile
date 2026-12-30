package com.pova.ui.player

import android.app.Application
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class ExternalCaptionsTest {
    private fun parse(ext: String, text: String) = runBlocking {
        val file = File.createTempFile("test", ".$ext")
        try { file.writeText(text); parseExternal(file, "test", null, "Test") } finally { file.delete() }
    }
    private fun ExternalCaptions.text(time: Long) = at(index(time)).map { it.text.toString() }
    @Test fun seekAndSwitch() {
        val first = parse("srt","1\n00:00:01,000 --> 00:00:03,000\nHello\n\n")
        val next = parse("vtt","WEBVTT\n\n00:00:01.000 --> 00:00:03.000\nHola\n\n")
        assertEquals(listOf("Hello"), first.text(1000))
        assertEquals(listOf("Hola"), next.text(1000))
        assertTrue(next.text(3000).isEmpty())
        assertTrue(next.text(999).isEmpty())
        assertEquals(listOf("Hola"), next.text(2999))
    }
    @Test fun assTiming() {
        val track = parse("ass","[Script Info]\nScriptType: v4.00+\n[Events]\nFormat: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\nDialogue: 0,0:00:01.00,0:00:04.00,Default,,0,0,0,,Hello\n")
        assertEquals(listOf("Hello"), track.text(1200))
        assertTrue(track.text(4000).isEmpty())
    }
    @Test fun emptyRejected() { assertTrue(runCatching { parse("vtt","WEBVTT\n\n") }.isFailure) }
}
