package com.pova.ui.screens

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.InputStream

private val captionClient by lazy { OkHttpClient.Builder().followSslRedirects(false).build() }

// Add-on URLs and content URIs may have no extension. Inspect the subtitle itself.
internal fun captionSuffix(text: String): String {
    if (text.startsWith("WEBVTT") && "-->" in text) return ".vtt"
    if (text.contains("[Events]", ignoreCase = true)) {
        val events = text.lineSequence().dropWhile { !it.trim().equals("[Events]", ignoreCase = true) }
        if (events.any { it.startsWith("Dialogue:") }) return ".ass"
    }
    require("-->" in text)
    return ".srt"
}

internal suspend fun prepareOrbitCaption(context:Context,input:String, encoding: String = "UTF-8"):File = withContext(Dispatchers.IO) {
    fun read(stream: InputStream): String = stream.use {
        val bytes = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (true) {
            val n = it.read(buf)
            if (n < 0) break
            require(bytes.size() + n <= 12_000_000)
            bytes.write(buf, 0, n)
        }
        decodeCaption(bytes.toByteArray(), encoding).also { text -> require(text.length <= 4_000_000) }
    }
    val text=if(input.startsWith("https://")){
        captionClient.newCall(Request.Builder().url(input).build()).execute().use {
            if (it.code in listOf(408, 500, 502, 503, 504)) throw java.io.IOException("Temporary subtitle error")
            check(it.isSuccessful)
            read(it.body!!.byteStream())
        }
    } else {
        val uri=Uri.parse(input)
        require(uri.scheme=="content")
        read(requireNotNull(context.contentResolver.openInputStream(uri)))
    }
    val suffix = captionSuffix(text)
    val dir=File(context.cacheDir,"orbit-captions").apply{mkdirs()}
    dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(4)?.forEach { it.delete() }
    File.createTempFile("track",suffix,dir).apply { writeText(text) }
}

internal fun decodeCaption(bytes: ByteArray, fallback: String): String {
    fun starts(vararg prefix: Int) = prefix.indices.all { it < bytes.size && bytes[it].toInt() and 255 == prefix[it] }
    val charset = when {
        starts(0xef,0xbb,0xbf) -> Charsets.UTF_8
        starts(0xff,0xfe) -> Charsets.UTF_16LE
        starts(0xfe,0xff) -> Charsets.UTF_16BE
        else -> charset(fallback)
    }
    return String(bytes, charset).removePrefix("\uFEFF")
}

internal suspend fun <T> retryCaption(remote: Boolean, load: suspend () -> T): T {
    return try { load() } catch (e: java.io.IOException) {
        if (!remote || e is javax.net.ssl.SSLException || e is java.net.ProtocolException || e is java.io.FileNotFoundException) throw e
        kotlinx.coroutines.delay(800)
        load()
    }
}
