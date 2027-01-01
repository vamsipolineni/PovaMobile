package com.pova.ui.data

import android.content.Context
import android.os.Environment
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.pova.ui.PovaApp
import com.pova.ui.data.db.DownloadDao
import com.pova.ui.data.db.DownloadEntity
import com.pova.ui.work.DownloadWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLongArray

enum class FastDownloadStatus { QUEUED, RUNNING, PAUSED, COMPLETED, FAILED }

class FastDownloadTask(
    val id: String,
    val title: String,
    val addonName: String,
    val profileId: String,
    url: String,
    headers: Map<String, String>,
    filePath: String,
    initialStatus: FastDownloadStatus = FastDownloadStatus.QUEUED,
    initialTotal: Long = 0L,
    initialDownloaded: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
    @Volatile var plan: String = "",
    val about: DownloadAbout? = null,
) {
    /** Links from some add-ons run out; the download then goes on with a new one. */
    @Volatile var url = url
    @Volatile var headers = headers
    /** What kind of file it is shows only with its link. */
    @Volatile var filePath = filePath
    var status by mutableStateOf(initialStatus)
    var totalBytes by mutableLongStateOf(initialTotal)
    var downloadedBytes by mutableLongStateOf(initialDownloaded)
    var speedBytesPerSec by mutableLongStateOf(0L)
    var errorMessage by mutableStateOf("")
    var activeThreads by mutableIntStateOf(0)

    val percent: Int
        get() = if (totalBytes > 0L) ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100) else 0

    val etaSeconds: Long
        get() {
            val rem = (totalBytes - downloadedBytes).coerceAtLeast(0L)
            return if (totalBytes > 0L && speedBytesPerSec > 0L) rem / speedBytesPerSec else -1L
        }
}

/** The download list the UI shows. [DownloadWorker] does the transfers, so they outlive the app's screens. */
object PovaDownloader {
    private const val LEGACY_PREFS = "pova_fast_downloads"

    val tasks = mutableStateListOf<FastDownloadTask>()
    private lateinit var dao: DownloadDao
    private val removed = ConcurrentHashMap.newKeySet<String>()

    suspend fun load(context: Context, downloads: DownloadDao) {
        dao = downloads
        importLegacy(context)
        val saved = dao.all().map { it.toTask() }
        withContext(Dispatchers.Main) {
            tasks.clear()
            tasks.addAll(saved)
            pump(context.applicationContext)
        }
    }

    /** How many files may come at the same time, and whether only over Wi-Fi. Read anew each time, so a change counts at once. */
    internal var most: () -> Int = { 3 }
    internal var onlyWifi: () -> Boolean = { false }
    /** Those that have been handed to Android. The others wait for their turn. */
    private val handed = mutableStateListOf<String>()
    fun waitsForTurn(task: FastDownloadTask) = task.status == FastDownloadStatus.QUEUED && task.id !in handed

    /** Starts what waits, the oldest first, as long as there is room. */
    private fun pump(app: Context, again: Boolean = false) {
        for (id in nextDownloads(tasks, handed, most())) {
            handed.add(id)
            DownloadWorker.start(app, id, onlyWifi(), again)
        }
    }

    /** A worker has nothing more to do for [taskId]: the next one may begin. */
    internal suspend fun finished(context: Context, taskId: String) = withContext(Dispatchers.Main) {
        handed.remove(taskId)
        pump(context.applicationContext)
    }

    /** After "Wi-Fi only" or the number at once was changed. What runs already goes on from where it is. */
    fun rulesChanged(context: Context) {
        val app = context.applicationContext
        val open = handed.toList()
        handed.clear()
        open.forEach { id ->
            DownloadWorker.cancel(app, id)
            find(id)?.let { if (it.status == FastDownloadStatus.RUNNING) it.status = FastDownloadStatus.QUEUED }
        }
        pump(app, again = true)
    }

    /** Several episodes, in their order. Their links are looked for when it is their turn, because links run out. */
    fun enqueueEpisodes(context: Context, episodes: List<DownloadAbout>, profileId: String): Int {
        val fresh = episodes.filter { about -> tasks.none { it.profileId == profileId && it.status != FastDownloadStatus.FAILED && it.about?.sameVideo(about) == true } }
        fresh.forEach { about ->
            enqueue(context, (if (about.item.title in about.label) about.label else "${about.item.title} ${about.label}").take(96), about.taste?.addonName.orEmpty(), profileId, "", emptyMap(), "mkv", about)
        }
        return fresh.size
    }

    fun find(id: String): FastDownloadTask? = tasks.firstOrNull { it.id == id }

    fun enqueue(
        context: Context,
        title: String,
        addonName: String,
        profileId: String,
        url: String,
        headers: Map<String, String>,
        ext: String,
        about: DownloadAbout? = null,
    ): FastDownloadTask {
        val failed = if (about == null) emptyList() else tasks.filter {
            it.profileId == profileId && it.status == FastDownloadStatus.FAILED && it.about?.sameVideo(about) == true
        }
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir
        dir.mkdirs()
        val safeName = title.take(72).map { if (it.isLetterOrDigit() || it == ' ') it else '_' }.joinToString("").trim()
            .ifBlank { "video" }
        // Two in one moment keep their order.
        val now = maxOf(System.currentTimeMillis(), (tasks.maxOfOrNull { it.createdAt } ?: 0L) + 1)
        val task = FastDownloadTask(
            id = "fd_${now}_${(1000..9999).random()}",
            title = title,
            addonName = addonName,
            profileId = profileId,
            url = url,
            headers = headers,
            filePath = File(dir, "$safeName-$now-${java.util.UUID.randomUUID()}.$ext").absolutePath,
            createdAt = now,
            about = about,
        )
        failed.forEach { remove(context, it.id) }
        tasks.add(0, task)
        begin(context, task)
        return task
    }

    fun pause(context: Context, taskId: String) {
        val task = find(taskId) ?: return
        if (task.status != FastDownloadStatus.RUNNING && task.status != FastDownloadStatus.QUEUED) return
        task.status = FastDownloadStatus.PAUSED
        task.speedBytesPerSec = 0L
        task.activeThreads = 0
        DownloadWorker.cancel(context, taskId)
        handed.remove(taskId)
        pump(context.applicationContext)
        PovaApp.scope.launch { save(task) }
    }

    fun resume(context: Context, taskId: String) {
        val task = find(taskId) ?: return
        if (task.status == FastDownloadStatus.RUNNING || task.status == FastDownloadStatus.COMPLETED) return
        begin(context, task)
    }

    fun remove(context: Context, taskId: String) {
        val task = find(taskId) ?: return
        removed.add(taskId)
        DownloadWorker.cancel(context, taskId)
        tasks.remove(task)
        handed.remove(taskId)
        pump(context.applicationContext)
        PovaApp.scope.launch {
            dao.delete(taskId)
            File(task.filePath).delete()
        }
    }

    private fun begin(context: Context, task: FastDownloadTask) {
        task.status = FastDownloadStatus.QUEUED
        task.errorMessage = ""
        val app = context.applicationContext
        PovaApp.scope.launch {
            // Saved first: the worker may start in a new process and finds the task in the database.
            save(task)
            withContext(Dispatchers.Main) { if (task.status == FastDownloadStatus.QUEUED && task.id !in removed) pump(app, again = true) }
        }
    }

    suspend fun save(task: FastDownloadTask) {
        if (task.id !in removed) dao.save(task.toEntity())
    }

    private fun FastDownloadTask.toEntity() = DownloadEntity(
        id, title, addonName, profileId, url, JSONObject(headers).toString(), filePath, status.name,
        totalBytes, downloadedBytes, plan, createdAt, about?.toJson().orEmpty(),
    )

    private fun DownloadEntity.toTask() = FastDownloadTask(
        id = id, title = title, addonName = addonName, profileId = profileId, url = url,
        headers = headerMap(JSONObject(headers)), filePath = filePath,
        // A transfer cut off with the process is queued again; WorkManager restarts its worker.
        initialStatus = when (val s = runCatching { FastDownloadStatus.valueOf(status) }.getOrDefault(FastDownloadStatus.FAILED)) {
            FastDownloadStatus.RUNNING -> FastDownloadStatus.QUEUED
            else -> s
        },
        initialTotal = totalBytes, initialDownloaded = downloadedBytes, createdAt = createdAt, plan = plan, about = DownloadAbout.of(about),
    )

    private fun headerMap(json: JSONObject) = json.keys().asSequence().associateWith { json.optString(it) }

    private suspend fun importLegacy(context: Context) {
        val prefs = context.getSharedPreferences(LEGACY_PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString("tasks_json", null) ?: return
        val list = runCatching { JSONArray(raw) }.getOrDefault(JSONArray())
        for (i in 0 until list.length()) {
            val o = list.optJSONObject(i) ?: continue
            val status = o.optString("status").let { if (it == "RUNNING" || it == "QUEUED") "PAUSED" else it }
            dao.save(
                DownloadEntity(
                    o.optString("id"), o.optString("title"), o.optString("addonName"), o.optString("profileId"),
                    o.optString("url"), (o.optJSONObject("headers") ?: JSONObject()).toString(), o.optString("filePath"),
                    status, o.optLong("totalBytes"), o.optLong("downloadedBytes"), "", System.currentTimeMillis() - i,
                ),
            )
        }
        prefs.edit().clear().commit()
    }
}

/** Which of the waiting ones may start now. [handed] are on their way already. */
internal fun nextDownloads(tasks: List<FastDownloadTask>, handed: Collection<String>, most: Int): List<String> {
    val room = most.coerceIn(1, 3) - tasks.count { it.id in handed }
    if (room <= 0) return emptyList()
    return tasks.filter { it.status == FastDownloadStatus.QUEUED && it.id !in handed }.sortedBy { it.createdAt }.take(room).map { it.id }
}

/** Transfers one file: six ranges at once where the server allows it, continuing from the saved plan. */
class DownloadEngine(
    private val client: OkHttpClient = defaultClient,
    private val retryDelayMs: Long = 1_500L,
    private val freeSpace: (File) -> Long = { it.usableSpace },
) {
    /** The phone has [missing] bytes too few. */
    class StorageFull(val missing: Long) : IOException("Storage full")
    private class SourceChanged : IOException("The file changed on the server. Resume to start again.")
    class HttpError(val code: Int) : IOException("HTTP $code") {
        /** The server knows the file and does not want to give it, mostly because the link has run out or too many connections are open. */
        val isRefusal get() = code == 401 || code == 403 || code == 410
        val isPermanent get() = code in 400..499 && code != 408 && code != 429
    }

    suspend fun run(task: FastDownloadTask, save: suspend () -> Unit) = withContext(Dispatchers.IO) {
        val calls = ConcurrentHashMap.newKeySet<Call>()
        coroutineScope {
            // Closing the sockets is what makes a pause take effect at once.
            val closer = launch {
                try { awaitCancellation() } finally { calls.forEach { it.cancel() } }
            }
            try {
                val (total, ranges) = probe(task, calls)
                val file = File(task.filePath).apply { parentFile?.mkdirs() }
                if (ranges && total > 0L) {
                    task.totalBytes = total
                    val known = if (file.length() == total) DownloadPlan.decode(task.plan, total) else null
                    ranged(task, file, total, known, calls, save)
                } else {
                    whole(task, file, calls, save)
                }
            } finally {
                closer.cancel()
            }
        }
    }

    private fun request(task: FastDownloadTask, range: String?) = Request.Builder().url(task.url).apply {
        // Some servers only answer the kind of client that the link was made for, so this says the same as the player.
        header("User-Agent", System.getProperty("http.agent") ?: "Dalvik/2.1.0 (Linux; U; Android)")
        header("Accept", "*/*")
        task.headers.forEach { (k, v) -> header(k, v) }
        header("Accept-Encoding", "identity")
        range?.let { header("Range", it) }
    }.build()

    private inline fun <T> call(task: FastDownloadTask, range: String?, calls: MutableSet<Call>, block: (Response) -> T): T {
        val call = client.newCall(request(task, range))
        calls.add(call)
        try {
            return call.execute().use(block)
        } finally {
            calls.remove(call)
        }
    }

    /** Asks for one byte: the answer shows both the full size and whether ranges work. */
    private fun probe(task: FastDownloadTask, calls: MutableSet<Call>): Pair<Long, Boolean> {
        try {
            return ask(task, "bytes=0-0", calls)
        } catch (e: HttpError) {
            if (!e.isRefusal && e.code != 416) throw e
        }
        // Some servers refuse a question for one byte, but give the whole file to a player.
        return try { ask(task, "bytes=0-", calls) } catch (e: HttpError) { ask(task, null, calls) }
    }

    private fun ask(task: FastDownloadTask, range: String?, calls: MutableSet<Call>): Pair<Long, Boolean> =
        call(task, range, calls) { resp ->
            if (!resp.isSuccessful) throw HttpError(resp.code)
            val total = resp.header("Content-Range").orEmpty().substringAfter('/', "").toLongOrNull() ?: -1L
            if (resp.code == 206 && total > 0L) total to true else (resp.body?.contentLength() ?: -1L) to false
        }

    private suspend fun ranged(
        task: FastDownloadTask, file: File, total: Long, known: List<DownloadPart>?, calls: MutableSet<Call>, save: suspend () -> Unit,
    ) = coroutineScope {
        val parts = known ?: DownloadPlan.split(total, if (total >= MIN_PARALLEL_BYTES) CONNECTIONS else 1)
        // The file gets its full length at once, but takes up only what has arrived.
        checkSpace(file, total - (known?.let(DownloadPlan::received) ?: 0L))
        RandomAccessFile(file, "rw").use { it.setLength(total) }
        val next = AtomicLongArray(parts.size).apply { parts.forEachIndexed { i, p -> set(i, p.next) } }
        fun snapshot() = parts.mapIndexed { i, p -> p.copy(next = next.get(i)) }
        fun publish() = snapshot().let { task.plan = DownloadPlan.encode(it); task.downloadedBytes = DownloadPlan.received(it) }
        publish()
        task.activeThreads = parts.count { !it.isDone }
        val meter = launch { meter(task, save) { publish() } }
        val lanes = Lanes()
        try {
            coroutineScope {
                parts.forEachIndexed { i, part ->
                    if (!part.isDone) launch { fetchPart(task, file, part.end, i, next, total, calls, lanes) }
                }
            }
        } finally {
            meter.cancel()
            publish()
        }
    }

    private fun checkSpace(file: File, needed: Long) {
        val free = freeSpace(file.absoluteFile.parentFile ?: return)
        if (needed + SPARE_BYTES > free) throw StorageFull(needed + SPARE_BYTES - free)
    }

    /** Several connections at once, or one after the other for a server that refuses more than one. */
    private class Lanes {
        val busy = java.util.concurrent.atomic.AtomicInteger()
        @Volatile var single = false
        private val turn = Mutex()

        suspend fun use(block: () -> Unit) {
            suspend fun go() {
                busy.incrementAndGet()
                try { block() } finally { busy.decrementAndGet() }
            }
            if (!single) go() else turn.withLock {
                while (busy.get() > 0) delay(20)
                go()
            }
        }
    }

    private suspend fun fetchPart(
        task: FastDownloadTask, file: File, end: Long, index: Int, next: AtomicLongArray, total: Long, calls: MutableSet<Call>, lanes: Lanes,
    ) = coroutineScope {
        var failures = 0
        while (next.get(index) <= end) {
            val from = next.get(index)
            val alone = lanes.single
            try {
                lanes.use { call(task, "bytes=$from-$end", calls) { resp ->
                    if (!resp.isSuccessful) throw HttpError(resp.code)
                    val range = resp.header("Content-Range").orEmpty()
                    if (resp.code != 206 || !range.startsWith("bytes $from-") || !range.endsWith("/$total")) throw SourceChanged()
                    val input = resp.body?.byteStream() ?: throw IOException("Empty stream")
                    RandomAccessFile(file, "rw").use { out ->
                        out.seek(from)
                        val buffer = ByteArray(64 * 1024)
                        while (next.get(index) <= end) {
                            ensureActive()
                            val want = minOf(buffer.size.toLong(), end - next.get(index) + 1).toInt()
                            val read = input.read(buffer, 0, want)
                            if (read < 0) throw IOException("Connection closed early")
                            out.write(buffer, 0, read)
                            next.addAndGet(index, read.toLong())
                        }
                    }
                } }
            } catch (e: IOException) {
                ensureActive()
                if (e is SourceChanged) task.plan = ""
                if (e is HttpError && (e.isRefusal || e.code == 429 || e.code == 503) && !alone) {
                    lanes.single = true
                    continue
                }
                if (e is SourceChanged || (e is HttpError && e.isPermanent)) throw e
                failures = if (next.get(index) > from) 1 else failures + 1
                if (failures > MAX_FAILURES) throw e
                delay(retryDelayMs * failures)
            }
        }
    }

    /** For servers without ranges: one stream, from the start each time. */
    private suspend fun whole(task: FastDownloadTask, file: File, calls: MutableSet<Call>, save: suspend () -> Unit) = coroutineScope {
        task.plan = ""
        task.downloadedBytes = 0L
        task.activeThreads = 1
        val received = java.util.concurrent.atomic.AtomicLong()
        val meter = launch { meter(task, save) { task.downloadedBytes = received.get() } }
        try {
            call(task, null, calls) { resp ->
                if (!resp.isSuccessful) throw HttpError(resp.code)
                val body = resp.body ?: throw IOException("Empty stream")
                val expected = body.contentLength()
                task.totalBytes = expected.coerceAtLeast(0L)
                if (expected > 0L) checkSpace(file, expected)
                file.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    val input = body.byteStream()
                    while (true) {
                        ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        out.write(buffer, 0, read)
                        received.addAndGet(read.toLong())
                    }
                }
                if (expected >= 0L && received.get() != expected) throw IOException("Connection closed early")
            }
            task.totalBytes = received.get()
        } finally {
            meter.cancel()
            task.downloadedBytes = received.get()
        }
    }

    private suspend fun meter(task: FastDownloadTask, save: suspend () -> Unit, publish: () -> Unit) {
        var last = task.downloadedBytes
        var ticks = 0
        while (true) {
            delay(500L)
            publish()
            val rate = (task.downloadedBytes - last).coerceAtLeast(0L) * 2
            task.speedBytesPerSec = if (task.speedBytesPerSec == 0L) rate else (task.speedBytesPerSec * 2 + rate) / 3
            last = task.downloadedBytes
            if (++ticks % 4 == 0) save()
        }
    }

    companion object {
        private const val CONNECTIONS = 6
        private const val MIN_PARALLEL_BYTES = 2L * 1024L * 1024L
        private const val MAX_FAILURES = 5
        /** A phone without any room left stops working well. */
        private const val SPARE_BYTES = 100L * 1024L * 1024L
        private val defaultClient by lazy {
            OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(45, TimeUnit.SECONDS).build()
        }
    }
}

/** Runs [task] to its end and records the outcome. Returns false when the system stopped it part-way. */
suspend fun FastDownloadTask.execute(engine: DownloadEngine, newLink: suspend (FastDownloadTask) -> Boolean = { false }, save: suspend () -> Unit): Boolean {
    status = FastDownloadStatus.RUNNING
    errorMessage = ""
    var finished = true
    try {
        try {
            engine.run(this, save)
        } catch (e: DownloadEngine.HttpError) {
            if (!e.isRefusal && e.code != 404) throw e
            if (!newLink(this)) throw e
            // A refreshed URL is not proof of byte-identical content.
            plan = ""
            downloadedBytes = 0L
            totalBytes = 0L
            save()
            engine.run(this, save)
        }
        status = FastDownloadStatus.COMPLETED
    } catch (e: CancellationException) {
        finished = false
        // The user's pause already set PAUSED; anything else is the system, and WorkManager will be back.
        if (status == FastDownloadStatus.RUNNING) status = FastDownloadStatus.QUEUED
        throw e
    } catch (e: DownloadEngine.HttpError) {
        status = FastDownloadStatus.FAILED
        errorMessage = when {
            e.code == 410 -> "Link unavailable (410). Try another source"
            e.isRefusal -> "The server refused this link (${e.code}). Try another source"
            e.code == 404 -> "The file is gone (404). Try another source"
            else -> "The server did not answer (${e.code}). Try again later"
        }
    } catch (e: Exception) {
        status = FastDownloadStatus.FAILED
        errorMessage = downloadFailure(e)
    } finally {
        speedBytesPerSec = 0L
        activeThreads = 0
        withContext(NonCancellable) { save() }
    }
    return finished
}

internal fun downloadFailure(error: Exception): String = when (error) {
    is DownloadEngine.StorageFull -> "Not enough space. Free up ${(error.missing + 1_048_575L) / 1_048_576L} MB"
    is java.net.SocketTimeoutException -> "Connection timed out. Try again"
    is java.net.UnknownHostException, is java.net.ConnectException, is java.net.NoRouteToHostException ->
        "Could not connect. Check your network"
    is java.io.FileNotFoundException -> "Check storage access and space"
    else -> "Download interrupted. Try again"
}
