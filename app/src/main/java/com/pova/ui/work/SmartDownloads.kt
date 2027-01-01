package com.pova.ui.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.pova.ui.PovaApp
import com.pova.ui.data.AddonRepository
import com.pova.ui.data.DownloadAbout
import com.pova.ui.data.FastDownloadStatus
import com.pova.ui.data.FastDownloadTask
import com.pova.ui.data.PovaDownloader
import com.pova.ui.data.StreamSource
import com.pova.ui.data.StreamDevice
import com.pova.ui.data.StreamRules
import com.pova.ui.data.choose
import com.pova.ui.data.from
import com.pova.ui.data.downloadExtension
import com.pova.ui.data.episodesOf
import com.pova.ui.data.label
import com.pova.ui.data.nextEpisode
import com.pova.ui.data.taste
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import com.pova.ui.data.InstalledAddon
import com.pova.ui.data.SourceTaste
import com.pova.ui.data.sourceFacts
import java.util.concurrent.TimeUnit

/** The finished download of this episode, if [profileId] has one. Films are kept: only episodes make room for the next. */
fun watchedDownload(tasks: List<FastDownloadTask>, profileId: String, videoId: String): FastDownloadTask? =
    tasks.firstOrNull { it.profileId == profileId && it.status == FastDownloadStatus.COMPLETED && it.about?.isEpisode == true && it.about.videoId == videoId }

/** Looks for a file of an episode that was only chosen by its name. False when no add-on has one that can be saved. */
internal suspend fun findSource(task: FastDownloadTask, storage: com.pova.ui.data.PovaStorage, device: StreamDevice): Boolean {
    val about = task.about ?: return false
    val sources = sourcesOf(storage.loadAddons(), about).filter { downloadExtension(it) != null }
    val source = StreamRules.read(storage).choose(sources, about.taste, device) ?: return false
    task.filePath = task.filePath.substringBeforeLast('.') + "." + (downloadExtension(source) ?: "mp4")
    task.url = source.url.orEmpty()
    task.headers = source.headers
    return true
}

private suspend fun sourcesOf(addons: List<InstalledAddon>, about: DownloadAbout): List<StreamSource> = kotlinx.coroutines.coroutineScope {
    addons.filter { it.enabled && !it.configurationRequired && it.supportsResource("stream") }.map { addon ->
        async {
            try {
                withTimeoutOrNull(25_000L) { AddonRepository.fetchStreams(addon, about.item.type, about.videoId) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Another add-on may still have it.
                null
            }.orEmpty()
        }
    }.awaitAll().flatten()
}

/** Asks the add-on for the same film or episode again and takes its new link. False when it has none. */
suspend fun freshLink(task: FastDownloadTask, addons: List<InstalledAddon>): Boolean {
    val about = task.about ?: return false
    val addon = addons.firstOrNull { it.enabled && (task.addonName.isEmpty() || it.name == task.addonName) && it.supportsResource("stream") } ?: return false
    val sources = try {
        withTimeoutOrNull(25_000L) { AddonRepository.fetchStreams(addon, about.item.type, about.videoId) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }.orEmpty().filter { downloadExtension(it) != null }
    val source = sameSource(task.url, about.taste, sources) ?: return false
    if (source.url == task.url) return false
    task.url = source.url.orEmpty()
    task.headers = source.headers
    return true
}

/** The source with the same file, or else one of the same kind. Another quality is never taken without asking. */
internal fun sameSource(url: String, taste: SourceTaste?, sources: List<StreamSource>): StreamSource? {
    fun file(address: String?) = address?.substringBefore('?')?.substringAfterLast('/')?.takeIf { '.' in it }
    val wanted = file(url)
    return sources.firstOrNull { wanted != null && file(it.url) == wanted }
        ?: sources.firstOrNull { taste != null && it.name == taste.name && sourceFacts(it).quality == taste.quality }
}

/** After a downloaded episode was watched, saves the one that follows, from the source most like the last. Waits for Wi-Fi. */
class SmartDownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = PovaApp.ready()
        val about = DownloadAbout.of(inputData.getString(ABOUT).orEmpty()) ?: return Result.success()
        val profile = inputData.getString(PROFILE).orEmpty()
        if (!app.storage.getBool("smart_downloads", false)) return Result.success()
        val addons = app.storage.loadAddons()
        val sources = mutableListOf<StreamSource>()
        val next = try {
            val next = nextEpisode(episodesOf(applicationContext, addons, about.item), about.videoId) ?: return Result.success()
            if (PovaDownloader.tasks.any { it.profileId == profile && it.about?.videoId == next.id }) return Result.success()
            for (addon in addons.filter { it.enabled && !it.configurationRequired && it.supportsResource("stream") }) {
                try {
                    sources += withTimeout(25_000L) { AddonRepository.fetchStreams(addon, about.item.type, next.id) }
                } catch (e: CancellationException) {
                    if (isStopped) throw e
                } catch (e: Exception) {
                    // Another add-on may still have it.
                }
            }
            next
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return again()
        }
        val source = StreamRules.read(app.storage).choose(
            sources.filter { downloadExtension(it) != null }, about.taste, StreamDevice.from(applicationContext).copy(mobile = false),
        ) ?: return again()
        withContext(Dispatchers.Main) {
            PovaDownloader.enqueue(
                applicationContext, "${about.item.title} ${next.label}", source.addonName, profile, source.url.orEmpty(), source.headers,
                downloadExtension(source) ?: "mp4", DownloadAbout(about.item, next.id, next.label, source.taste()),
            )
        }
        return Result.success()
    }

    private fun again() = if (runAttemptCount < 4) Result.retry() else Result.success()

    companion object {
        private const val ABOUT = "about"
        private const val PROFILE = "profile"

        fun start(context: Context, about: DownloadAbout, profileId: String) {
            val request = OneTimeWorkRequestBuilder<SmartDownloadWorker>()
                .setInputData(workDataOf(ABOUT to about.toJson(), PROFILE to profileId))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).setRequiresStorageNotLow(true).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 5, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork("smart_${profileId}_${about.item.id}", ExistingWorkPolicy.REPLACE, request)
        }
    }
}
