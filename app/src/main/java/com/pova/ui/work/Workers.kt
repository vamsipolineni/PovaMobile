package com.pova.ui.work

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.pova.ui.MainActivity
import com.pova.ui.PovaApp
import com.pova.ui.R
import com.pova.ui.data.AddonRepository
import com.pova.ui.data.CatalogRow
import com.pova.ui.data.DownloadEngine
import com.pova.ui.data.FastDownloadStatus
import com.pova.ui.data.FastDownloadTask
import com.pova.ui.data.PovaDownloader
import com.pova.ui.data.catalogRowTitle
import com.pova.ui.data.execute
import com.pova.ui.data.from
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

private const val DOWNLOAD_CHANNEL = "downloads"

/** One download, kept alive by a foreground notification. */
class DownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    private val taskId get() = inputData.getString(KEY_ID).orEmpty()

    override suspend fun doWork(): Result {
        val app = PovaApp.ready()
        val task = PovaDownloader.find(taskId) ?: return Result.success()
        if (task.status == FastDownloadStatus.PAUSED || task.status == FastDownloadStatus.COMPLETED) {
            PovaDownloader.finished(applicationContext, taskId)
            return Result.success()
        }
        promote(task)
        val result = transfer(app, task)
        // Not when Android only takes a break: then this one keeps its turn.
        PovaDownloader.finished(applicationContext, taskId)
        return result
    }

    private suspend fun transfer(app: PovaApp, task: FastDownloadTask): Result = coroutineScope {
            val updates = launch {
                val manager = applicationContext.getSystemService(NotificationManager::class.java)
                var shown = -1
                while (true) {
                    delay(1_000L)
                    if (task.percent == shown) continue
                    shown = task.percent
                    manager.notify(taskId.hashCode(), notification(task))
                }
            }
            try {
                if (task.url.isBlank() && !findSource(task, app.storage, com.pova.ui.data.StreamDevice.from(applicationContext))) {
                    task.status = FastDownloadStatus.FAILED
                    task.errorMessage = "No source for this episode. Try again later"
                    PovaDownloader.save(task)
                } else task.execute(DownloadEngine(), { freshLink(it, app.storage.loadAddons()) }) { PovaDownloader.save(task) }
                updates.cancel()
                if (task.status == FastDownloadStatus.COMPLETED || task.status == FastDownloadStatus.FAILED) {
                    val manager = applicationContext.getSystemService(NotificationManager::class.java)
                    if (manager.areNotificationsEnabled() && app.storage.getBool("download_alerts", true)) {
                        val open = PendingIntent.getActivity(applicationContext, 0,
                            com.pova.ui.AppLink.Downloads.intent(applicationContext), PendingIntent.FLAG_IMMUTABLE)
                        val alert = NotificationCompat.Builder(applicationContext, DOWNLOAD_CHANNEL)
                            .setSmallIcon(android.R.drawable.stat_sys_download_done)
                            .setContentTitle(task.title).setAutoCancel(true).setOnlyAlertOnce(true)
                            .setContentText(if (task.status == FastDownloadStatus.COMPLETED) "Download complete" else "Download failed")
                            .setContentIntent(open).build()
                        try { manager.notify("result", taskId.hashCode(), alert) } catch (_: SecurityException) { }
                    }
                }
                Result.success()
            } finally {
                updates.cancel()
            }
        }

    /** Android can refuse a foreground start from the background; the download then runs as ordinary work. */
    private suspend fun promote(task: FastDownloadTask) {
        try {
            setForeground(foregroundInfo(task))
        } catch (e: CancellationException) {
            throw e
        } catch (e: IllegalStateException) {
            android.util.Log.w("DownloadWorker", "Running without a notification", e)
        }
    }

    private fun foregroundInfo(task: FastDownloadTask): ForegroundInfo {
        val id = taskId.hashCode()
        return if (Build.VERSION.SDK_INT >= 29) {
            ForegroundInfo(id, notification(task), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(id, notification(task))
        }
    }

    private fun notification(task: FastDownloadTask): android.app.Notification {
        val context = applicationContext
        context.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(DOWNLOAD_CHANNEL, "Downloads", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE,
        )
        val pause = PendingIntent.getBroadcast(
            context, taskId.hashCode(), Intent(context, PauseDownloadReceiver::class.java).putExtra(KEY_ID, taskId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(context, DOWNLOAD_CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(task.title)
            .setContentText(if (task.totalBytes > 0L) "${task.percent}%" else context.getString(R.string.download_starting))
            .setProgress(100, task.percent, task.totalBytes <= 0L)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, context.getString(R.string.download_stop), pause)
            .build()
    }

    companion object {
        internal const val KEY_ID = "task_id"
        private fun name(id: String) = "download_$id"

        fun start(context: Context, id: String, onlyWifi: Boolean, again: Boolean) {
            val request = OneTimeWorkRequestBuilder<DownloadWorker>()
                .setInputData(workDataOf(KEY_ID to id))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(if (onlyWifi) NetworkType.UNMETERED else NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(name(id), if (again) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP, request)
        }

        fun cancel(context: Context, id: String) {
            WorkManager.getInstance(context).cancelUniqueWork(name(id))
        }
    }
}

/** The notification's Pause button: the same pause as in the app, so the download can be resumed there. */
class PauseDownloadReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        PovaDownloader.pause(context, intent.getStringExtra(DownloadWorker.KEY_ID) ?: return)
    }
}

/** Refreshes the saved Home rows on Wi-Fi, so the next launch opens on recent titles. */
class HomeRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val storage = PovaApp.ready().storage
        var failed = 0
        for (addon in storage.loadAddons().filter { it.enabled && !it.configurationRequired && it.isResourceEnabled("catalog") }) {
            for (catalog in addon.homeCatalogs.filter(addon::isCatalogEnabled)) {
                try {
                    val items = AddonRepository.fetchCatalog(addon, catalog)
                    if (items.isNotEmpty()) {
                        val row = CatalogRow(addon.rowKey(catalog), catalogRowTitle(addon.name, catalog.name, catalog.type), items)
                        storage.saveCachedRow(addon.baseUrl, row)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failed++
                }
            }
        }
        storage.flush()
        return if (failed > 0 && runAttemptCount < 2) Result.retry() else Result.success()
    }

    companion object {
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<HomeRefreshWorker>(12, TimeUnit.HOURS)
                .setInitialDelay(6, TimeUnit.HOURS)
                .setConstraints(
                    Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).setRequiresBatteryNotLow(true).build(),
                )
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork("home_refresh", ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
