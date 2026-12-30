package com.pova.ui.screens

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import java.io.File
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun copyFont(input: InputStream, target: File) {
    target.outputStream().buffered().use { out ->
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            require(total <= 20 * 1024 * 1024)
            out.write(buf, 0, n)
        }
    }
    require(target.length() >= 4L) { "Incomplete font header" }
    target.inputStream().use {
        val tag = java.io.DataInputStream(it).readInt()
        require(tag == 0x00010000 || tag == 0x4F54544F || tag == 0x74727565)
    }
}

private fun destination(context: Context, profile: String) =
    File(context.noBackupFilesDir, "caption-" + java.util.UUID.nameUUIDFromBytes(profile.toByteArray()) + ".font")

internal suspend fun changeCaptionFont(context: Context, profile: String, uri: Uri?) = withContext(Dispatchers.IO) {
    val target = destination(context, profile)
    if (uri == null) {
        check(!target.exists() || target.delete())
    } else {
        val temp = File.createTempFile("caption", ".tmp", context.noBackupFilesDir)
        try {
            requireNotNull(context.contentResolver.openInputStream(uri)).use { copyFont(it, temp) }
            requireNotNull(Typeface.Builder(temp).build())
            java.nio.file.Files.move(temp.toPath(), target.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
            Unit
        } finally { temp.delete() }
    }
}

@Composable
internal fun captionTypeface(profile: String, revision: Int = 0): Typeface? {
    val context = LocalContext.current
    var face by remember(profile) { mutableStateOf<Typeface?>(null) }
    LaunchedEffect(profile, revision) {
        face = withContext(Dispatchers.IO) {
            val file = destination(context, profile)
            if (file.isFile) runCatching { Typeface.Builder(file).build() }.getOrNull() else null
        }
    }
    return face
}
