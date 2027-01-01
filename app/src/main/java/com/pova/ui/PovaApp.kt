package com.pova.ui

import android.app.Application
import androidx.work.Configuration
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.allowRgb565
import coil3.request.crossfade
import com.pova.ui.data.PovaDownloader
import com.pova.ui.data.PovaStorage
import com.pova.ui.data.db.PovaDatabase
import com.pova.ui.work.EpisodeAlertWorker
import com.pova.ui.work.HomeRefreshWorker
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class PovaApp : Application(), SingletonImageLoader.Factory, Configuration.Provider {
    lateinit var storage: PovaStorage
        private set
    private lateinit var loading: Deferred<Unit>

    /** WorkManager starts when first used, not while the app launches. */
    override val workManagerConfiguration get() = Configuration.Builder().build()

    override fun onCreate() {
        super.onCreate()
        instance = this
        com.pova.ui.data.Online.start(this)
        val db = PovaDatabase.open(this)
        storage = PovaStorage(this, db, scope)
        loading = scope.async {
            storage.hydrate()
            val language = storage.getString("language", "")
            com.pova.ui.data.AppLanguage.entries.firstOrNull { it.code == language }?.let { com.pova.ui.data.Lang.use(this@PovaApp, it) }
            PovaDownloader.most = { storage.getString("downloads_at_once", "3").toIntOrNull() ?: 3 }
            PovaDownloader.onlyWifi = { storage.getBool("downloads_wifi_only", false) }
            PovaDownloader.load(this@PovaApp, db.downloads())
            HomeRefreshWorker.schedule(this@PovaApp)
            EpisodeAlertWorker.schedule(this@PovaApp)
        }
    }

    /** Artwork has its own connections and a disk cache that survives restarts. */
    override fun newImageLoader(context: PlatformContext): ImageLoader {
        val http = OkHttpClient.Builder()
            .dns(com.pova.ui.data.TmdbDns.shared)
            .dispatcher(Dispatcher().apply { maxRequests = 24; maxRequestsPerHost = 10 })
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .addInterceptor(com.pova.ui.components.PatientPictures())
            .build()
        val weak = com.pova.ui.components.isWeakPhone(this)
        return ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { http })) }
            .memoryCache { MemoryCache.Builder().maxSizePercent(context, if (weak) 0.12 else 0.22).build() }
            .diskCache { DiskCache.Builder().directory(cacheDir.resolve("artwork")).maxSizeBytes(256L * 1024 * 1024).build() }
            .crossfade(if (weak) 0 else 180)
            // Two bytes a pixel instead of four, for pictures without see-through parts.
            .allowRgb565(weak)
            .build()
    }

    companion object {
        val scope = CoroutineScope(
            SupervisorJob() + Dispatchers.IO +
                // Work in the background, such as the widget or a download that cannot be written down, must not close the app.
                CoroutineExceptionHandler { _, e -> android.util.Log.e("PovaApp", "Background work failed", e) },
        )
        private lateinit var instance: PovaApp

        /** The app, once the saved library is in memory. */
        suspend fun ready(): PovaApp = instance.also { it.loading.await() }
    }
}
