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

    /** What can be emptied by itself. */
    enum class Kind { PICTURES, DETAILS, SUBTITLES, OTHER }

    private fun places(context: Context, kind: Kind): List<File> = when (kind) {
        Kind.PICTURES -> listOf(File(context.cacheDir, "artwork"))
        Kind.DETAILS -> listOf(File(context.cacheDir, "answers"), facts(context))
        Kind.SUBTITLES -> listOf(File(context.cacheDir, "orbit-captions"))
        Kind.OTHER -> context.cacheDir.listFiles().orEmpty().filter { it.name !in setOf("artwork", "answers", "orbit-captions") }
    }

    suspend fun sizes(context: Context): Map<Kind, Long> = withContext(Dispatchers.IO) {
        Kind.entries.associateWith { kind -> runCatching { places(context, kind).sumOf { it.bytes() } }.getOrDefault(0L) }
    }

    /** [playing]: subtitles of the last day may be on the screen, so they stay. */
    suspend fun clear(context: Context, kind: Kind, playing: Boolean = false, now: Long = System.currentTimeMillis()) = withContext(Dispatchers.IO) {
        // The caches that are in use are emptied by their owners: taking their files away would confuse them.
        when (kind) {
            Kind.PICTURES -> { runCatching { context.imageLoader.memoryCache?.clear() }; runCatching { context.imageLoader.diskCache?.clear() } }
            Kind.DETAILS -> { runCatching { Online.clear() }; runCatching { CinemetaEnricher.clear(context) } }
            Kind.SUBTITLES -> removeFiles(places(context, kind), if (playing) now - DAY_MS else Long.MAX_VALUE)
            // Files of today may be in use: an update being installed, a picture being shared.
            Kind.OTHER -> removeFiles(listOf("updates", "shared").map { File(context.cacheDir, it) }, now - DAY_MS)
        }
    }
    private fun removeFiles(places: List<File>, before: Long) = places.forEach { place ->
        runCatching { place.walkBottomUp().filter { it.isFile && it.lastModified() < before }.forEach { it.delete() } }
    }

    suspend fun size(context: Context): Long = withContext(Dispatchers.IO) {
        runCatching { context.cacheDir.bytes() + facts(context).length() }.getOrDefault(0L)
    }

    suspend fun clear(context: Context, now: Long = System.currentTimeMillis()) = Kind.entries.forEach { clear(context, it, playing = true, now = now) }

    /** Films and episodes that were downloaded. */
    suspend fun downloads(context: Context): Long = withContext(Dispatchers.IO) {
        runCatching { (context.getExternalFilesDir(android.os.Environment.DIRECTORY_MOVIES) ?: return@withContext 0L).bytes() }.getOrDefault(0L)
    }

    fun label(bytes: Long): String = when {
        bytes < 100_000L -> "0 MB"
        bytes < 10_000_000L -> String.format(Locale.US, "%.1f MB", bytes / 1_000_000.0)
        else -> "${bytes / 1_000_000L} MB"
    }
}
