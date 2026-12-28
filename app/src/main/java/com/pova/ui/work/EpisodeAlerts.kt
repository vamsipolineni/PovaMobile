package com.pova.ui.work

import android.annotation.SuppressLint
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.pova.ui.AppLink
import com.pova.ui.PovaApp
import com.pova.ui.R
import com.pova.ui.data.CatalogItem
import com.pova.ui.data.EpisodeItem
import com.pova.ui.data.PovaStorage
import com.pova.ui.data.isShow
import com.pova.ui.data.releasedSince
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeout
import java.time.LocalDate
import java.util.concurrent.TimeUnit

private const val CHANNEL = "new_episodes"
private const val CHECKED = "episode_alerts_checked"
private const val MOST_SHOWS = 60

/** What to announce for one show, given the day it was last checked. The first check only takes note. */
fun episodesToAnnounce(episodes: List<EpisodeItem>, lastChecked: String?, today: String): List<EpisodeItem> =
    if (lastChecked == null) emptyList() else releasedSince(episodes, lastChecked, today)

/** Looks twice a day for new episodes of saved shows, unless the battery is low. */
class EpisodeAlertWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val storage = PovaApp.ready().storage
        if (!storage.getBool("episode_alerts", true)) return Result.success()
        val today = LocalDate.now().toString()
        val checked = storage.checkedDays()
        val shows = storage.savedByAnyone().filter { it.isShow }.take(MOST_SHOWS)
        val kept = mutableMapOf<String, String>()
        for (show in shows) {
            val key = show.alertKey
            val before = checked[key]
            before?.let { kept[key] = it }
            val episodes = try {
                withTimeout(20_000L) { com.pova.ui.data.episodesOf(applicationContext, storage.loadAddons(), show) }
            } catch (e: CancellationException) {
                if (isStopped) throw e
                continue
            } catch (e: Exception) {
                continue
            }
            // Nothing came back: ask again next time instead of skipping these days.
            if (episodes.isEmpty()) continue
            val fresh = episodesToAnnounce(episodes, before, today)
            if (fresh.isNotEmpty()) announce(applicationContext, show, fresh)
            kept[key] = today
        }
        storage.saveString(CHECKED, kept.entries.joinToString("\n") { it.key + "\t" + it.value })
        return Result.success()
    }

    companion object {
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<EpisodeAlertWorker>(12, TimeUnit.HOURS)
                .setInitialDelay(30, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).setRequiresBatteryNotLow(true).build())
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork("episode_alerts", ExistingPeriodicWorkPolicy.UPDATE, request)
        }
    }
}

private val CatalogItem.alertKey get() = "$type:$id"

private fun PovaStorage.checkedDays(): Map<String, String> = getString(CHECKED, "").lines()
    .filter { '\t' in it }.associate { it.substringBeforeLast('\t') to it.substringAfterLast('\t') }

private const val NOTIFY = "android.permission.POST_NOTIFICATIONS"

fun canNotify(context: Context) = Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(NOTIFY) == PackageManager.PERMISSION_GRANTED

/** Android 13 and later show notifications only after asking. */
fun askToNotify(activity: Activity?) {
    if (activity != null && Build.VERSION.SDK_INT >= 33 && !canNotify(activity)) activity.requestPermissions(arrayOf(NOTIFY), 0)
}

@SuppressLint("MissingPermission")
internal fun announce(context: Context, show: CatalogItem, fresh: List<EpisodeItem>) {
    if (!canNotify(context)) return
    context.getSystemService(NotificationManager::class.java).createNotificationChannel(
        NotificationChannel(CHANNEL, context.getString(R.string.alerts_channel), NotificationManager.IMPORTANCE_DEFAULT),
    )
    val latest = fresh.last()
    val text = if (fresh.size == 1) {
        listOf(com.pova.ui.data.Lang.t("Season ${latest.season} · Episode ${latest.episode}"), latest.title).filter { it.isNotBlank() }.joinToString(" · ")
    } else {
        com.pova.ui.data.Lang.t(context.getString(R.string.alerts_several, fresh.size))
    }
    val id = show.alertKey.hashCode()
    val open = PendingIntent.getActivity(
        context, id, AppLink.Open(show.type, show.id).intent(context),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
    NotificationManagerCompat.from(context).notify(
        id,
        NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_pova)
            .setContentTitle(show.title)
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build(),
    )
}
