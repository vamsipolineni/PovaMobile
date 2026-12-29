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

internal suspend fun prepareOrbitCaption(context:Context,input:String):File = withContext(Dispatchers.IO) {
    fun read(stream:InputStream):String = stream.bufferedReader().use { reader ->
        val result=StringBuilder()
        val buf=CharArray(4096)
        while(true){
            val count=reader.read(buf)
            if(count<0) break
            require(result.length+count<=4_000_000)
            result.append(buf,0,count)
        }
        result.toString().removePrefix("\uFEFF")
    }
    val text=if(input.startsWith("https://")){
        captionClient.newCall(Request.Builder().url(input).build()).execute().use {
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
