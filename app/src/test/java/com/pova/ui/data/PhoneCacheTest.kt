package com.pova.ui.data

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import coil3.disk.DiskCache
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toOkioPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class PhoneCacheTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private fun file(path: String, bytes: Int, folder: File = context.cacheDir) = File(folder, path).apply { parentFile!!.mkdirs(); writeBytes(ByteArray(bytes)) }

    @Test fun onlyWhatCanBeFetchedAgainGoes() = runBlocking {
        val artwork = DiskCache.Builder().directory(File(context.cacheDir, "artwork").toOkioPath()).maxSizeBytes(50_000_000).build()
        coil3.SingletonImageLoader.setUnsafe(coil3.ImageLoader.Builder(context).diskCache(artwork).build())
        artwork.openEditor("poster")!!.apply { artwork.fileSystem.write(data) { write(ByteArray(3_000_000)) }; artwork.fileSystem.write(metadata) { writeUtf8("x") }; commit() }
        val facts = context.getSharedPreferences(CinemetaEnricher.PREFS_NAME, Context.MODE_PRIVATE).apply { edit().putString("movie:king:2026", "{}").commit() }
        val old = file("updates/old.apk", 1_000).apply { setLastModified(System.currentTimeMillis() - 3 * 24 * 3_600_000L) }
        val fresh = file("updates/new.apk", 1_000)
        // What belongs to the user.
        val settings = context.getSharedPreferences("pova_prefs", Context.MODE_PRIVATE).apply { edit().putString("daily_token", "key").commit() }
        val photo = file("profile_photos/me.jpg", 10, context.noBackupFilesDir)
        val film = file("film.mp4", 10, context.filesDir)

        assertTrue(PhoneCache.size(context) > 3_000_000)
        PhoneCache.clear(context)

        assertNull(artwork.openSnapshot("poster"))
        assertTrue(facts.all.isEmpty())
        assertFalse(old.exists())
        assertTrue("an update may just be installing", fresh.exists())
        assertEquals("key", settings.getString("daily_token", ""))
        assertTrue(photo.exists() && film.exists())
        assertTrue("${PhoneCache.size(context)}", PhoneCache.size(context) < 100_000)
        // It still works afterwards.
        assertTrue(artwork.openEditor("next") != null)
    }

    @Test fun sizesAreEasyToRead() = assertEquals(listOf("0 MB", "3.4 MB", "128 MB"), listOf(20L, 3_400_000L, 128_400_000L).map(PhoneCache::label))
}
