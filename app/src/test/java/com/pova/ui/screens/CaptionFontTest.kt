package com.pova.ui.screens

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class CaptionFontTest {
    private fun checkHeader(data: ByteArray): Boolean {
        val file = File.createTempFile("font", ".tmp")
        return try { runCatching { copyFont(data.inputStream(), file) }.isSuccess } finally { file.delete() }
    }
    @Test fun recognizesSfntHeaders() {
        assertTrue(checkHeader("OTTO".toByteArray()))
        assertTrue(checkHeader(byteArrayOf(0, 1, 0, 0)))
    }
    @Test fun rejectsNonFonts() {
        assertFalse(checkHeader(byteArrayOf()))
        assertFalse(checkHeader("WEBVTT".toByteArray()))
    }
    @Test fun shortHeadersFailValidation() {
        for (length in 0..3) {
            val file = File.createTempFile("header", ".tmp")
            try {
                assertThrows(IllegalArgumentException::class.java) { copyFont(ByteArray(length).inputStream(), file) }
            } finally { file.delete() }
        }
    }
}
