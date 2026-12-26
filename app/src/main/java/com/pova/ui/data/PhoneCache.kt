package com.pova.ui.data

import android.content.Context
import coil3.imageLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/**
 * What pova keeps only to be faster: pictures, logos and answers from the internet. All of it can be fetched again.
 * Settings, add-ons, keys, the library, watch progress and downloads are kept elsewhere and are never touched here.
 */
object PhoneCache {
    private const val DAY_MS = 24 * 3_600_000L

    private fun File.bytes(): Long = walkBottomUp().filter { it.isFile }.sumOf { it.length() }
    private fun facts(context: Context) = File(context.applicationInfo.dataDir, "shared_prefs/${CinemetaEnricher.PREFS_NAME}.xml")

    suspend fun size(context: Context): Long = withContext(Dispatchers.IO) {
        runCatching { context.cacheDir.bytes() + facts(context).length() }.getOrDefault(0L)
    }

    suspend fun clear(context: Context, now: Long = System.currentTimeMillis()) = withContext(Dispatchers.IO) {
        // The two that are in use are emptied by their owners: taking their files away would confuse them.
        runCatching { context.imageLoader.memoryCache?.clear() }
        runCatching { context.imageLoader.diskCache?.clear() }
        runCatching { Online.clear() }
        runCatching { CinemetaEnricher.clear(context) }
        // Files of today may be in use: an update being installed, subtitles, a picture being shared.
        for (name in listOf("updates", "orbit-captions", "shared")) runCatching {
            File(context.cacheDir, name).walkBottomUp().filter { it.isFile && now - it.lastModified() > DAY_MS }.forEach { it.delete() }
        }
    }

    fun label(bytes: Long): String = when {
        bytes < 100_000L -> "0 MB"
        bytes < 10_000_000L -> String.format(Locale.US, "%.1f MB", bytes / 1_000_000.0)
        else -> "${bytes / 1_000_000L} MB"
    }
}
