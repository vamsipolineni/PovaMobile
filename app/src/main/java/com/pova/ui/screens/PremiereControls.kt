package com.pova.ui.screens

import com.pova.ui.components.untilSeen
import com.pova.ui.components.pane
import com.pova.ui.components.accentFill
import com.pova.ui.theme.PovaShape
import com.pova.ui.theme.PovaSpace
import com.pova.ui.theme.PovaTextSize
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.pova.ui.data.FastDownloadStatus
import com.pova.ui.data.PovaDownloader
import com.pova.ui.data.StreamSource
import com.pova.ui.data.taste
import com.pova.ui.model.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.withPermit
import android.app.DownloadManager
import android.content.Context
import com.pova.ui.components.GlassQuestion
import android.net.Uri

private val povaArtworkSwatchCache = android.util.LruCache<String, Color>(80)

/** [now] is what the page fades to, by drawing alone. [settled] follows once the page stands: it builds everything anew. */
internal class ArtworkTint(val now: Color, val settled: Color)

/** The colour of the artwork in view. The theme animates towards it. */
@Composable
internal fun contentAccent(state: PovaAppState): ArtworkTint {
    val context = LocalContext.current
    val details = state.selectedDetails?.let { selected ->
        state.detailsMeta?.item?.takeIf { it.id == selected.id } ?: selected
    }
    val item = state.streamItem?.takeIf { state.showStreamPicker } ?: details
        ?: state.heroItems.getOrNull(state.heroIndex) ?: state.continueWatching.firstOrNull()
    val art = state.details.art.takeIf { details != null }
    val images = remember(item?.id, item?.imdbKey, item?.backgroundUrl, item?.posterUrl, art, details != null, state.showStreamPicker) {
        if (item == null) emptyList()
        else buildList {
            addAll(item.pagePictures(art))
            item.posterUrl?.takeIf { it.isNotBlank() }?.let { add(it) }
        }.distinct()
    }
    // Pre-warm all hero card swatches so swiping changes theme colors instantaneously
    val heroSnapshot = state.heroItems.toList()
    // By picture, not by film: a film gets a better one while Home is open. The next film first.
    LaunchedEffect(heroSnapshot.map { it.heroArt("background") }) {
        val next = state.heroIndex + 1
        heroSnapshot.indices.map { heroSnapshot[(next + it) % heroSnapshot.size] }.forEach { hero ->
            val candidates = (hero.heroArt("background") + listOfNotNull(hero.posterUrl)).filter { it.isNotBlank() }.distinct()
            for (url in candidates) {
                if (povaArtworkSwatchCache.get(url) != null) break
                val color = extractHeroAmbientColor(context, url)?.let { premiereTint(it) } ?: continue
                povaArtworkSwatchCache.put(url, color)
                break
            }
        }
    }
    val neutral = Color(0xFFD0D2D6)
    var tint by remember { mutableStateOf(neutral) }
    val onPage = details != null || state.showStreamPicker
    val coloured = remember { arrayOfNulls<String>(1) }
    LaunchedEffect(images) {
        if (images.isEmpty()) return@LaunchedEffect
        val title = "${item?.type}:${item?.id}"
        suspend fun colourOf(url: String): Color? = povaArtworkSwatchCache.get(url)
            ?: extractHeroAmbientColor(context, url)?.let { premiereTint(it) }?.also { povaArtworkSwatchCache.put(url, it) }
        // The large picture may still have to be downloaded. The poster was just on the screen, so its colour comes with the page.
        val poster = item?.posterUrl?.takeIf { onPage && coloured[0] != title && it.isNotBlank() && povaArtworkSwatchCache.get(images.first()) == null }
        val meanwhile = if (poster == null) null else launch { colourOf(poster)?.let { tint = it; coloured[0] = title } }
        for (url in images) {
            val found = colourOf(url) ?: continue
            ensureActive()
            meanwhile?.cancel()
            tint = found
            coloured[0] = title
            return@LaunchedEffect
        }
        // Better no colour than that of the film before.
        meanwhile?.cancel()
        tint = neutral
        coloured[0] = title
    }
    var settled by remember { mutableStateOf(tint) }
    LaunchedEffect(tint, onPage) {
        if (onPage) delay(com.pova.ui.theme.ARTWORK_FADE_MS + 60L)
        settled = tint
    }
    return ArtworkTint(tint, if (onPage) settled else tint)
}

/** The main colour of a picture. Few are worked out at once: rows are scrolled while this happens. */
@Composable
internal fun pictureColour(url: String?): State<Color> {
    val context = LocalContext.current
    val known = url?.let(povaPictureColours::get)
    val colour = remember(url) { mutableStateOf(known ?: Color(0xFF33463B)) }
    LaunchedEffect(url) {
        if (url.isNullOrBlank() || known != null) return@LaunchedEffect
        val found = colourPlaces.withPermit { extractHeroAmbientColor(context, url) } ?: return@LaunchedEffect
        povaPictureColours.put(url, found)
        colour.value = found
    }
    return colour
}

internal val povaPictureColours = android.util.LruCache<String, Color>(400)
private val colourPlaces = kotlinx.coroutines.sync.Semaphore(2)

@Composable
internal fun RippleProgress(progress:Float,tint:Color,id:String) {
    val fill=remember(id){Animatable(0f)}
    LaunchedEffect(progress,id){fill.animateTo(progress.coerceIn(0f,1f),tween(820,easing=FastOutSlowInEasing))}
    Canvas(Modifier.fillMaxWidth().height(15.dp).padding(horizontal=PovaSpace.small)){
        val start=Offset(0f,center.y)
        val tip=Offset(size.width*fill.value,center.y)
        drawLine(Color.White.copy(.23f),start,Offset(size.width,center.y),4.dp.toPx(),StrokeCap.Round)
        drawLine(Brush.horizontalGradient(listOf(tint.copy(.62f),tint,Color.White),endX=tip.x.coerceAtLeast(1f)),
            start,tip,4.dp.toPx(),StrokeCap.Round)
        drawCircle(tint.copy(.32f),7.dp.toPx(),tip)
        // Rings that never stop would keep the screen drawing.
        drawCircle(tint.copy(.45f),8.5.dp.toPx(),tip,style=Stroke(1.2.dp.toPx()))
        drawCircle(Color.White,3.7.dp.toPx(),tip)
    }
}

internal fun enqueueVideo(context: Context, state: PovaAppState, source: StreamSource): Boolean {
    val url = source.url ?: return false
    val suffix = com.pova.ui.data.downloadExtension(source) ?: run {
        state.toastMessage = "Choose a direct video file to download"
        return false
    }
    val item = state.streamItem
    val video = state.streamTargetVideoId
    val label = state.streamTargetLabel
    // An episode's own name says little in a list of downloads.
    val title = (if (item != null && item.isSeries && item.title !in label) "${item.title} $label" else label).take(96)
    val about = if (item == null || video == null) null else com.pova.ui.data.DownloadAbout(item, video, label, source.taste())
    askForDownloadNotice(context)
    return runCatching {
        PovaDownloader.enqueue(
            context = context,
            title = title,
            addonName = source.addonName,
            profileId = state.activeProfile.id,
            url = url,
            headers = source.headers,
            ext = suffix,
            about = about,
        )
    }.onSuccess {
        state.toastMessage = if (PovaDownloader.onlyWifi()) "Added. Downloads wait for Wi-Fi" else "Fast download started (up to 6x)"
    }.onFailure {
        state.toastMessage = "Download unavailable"
    }.isSuccess
}

private fun formatEta(seconds: Long): String = when {
    seconds < 0L -> ""
    seconds < 60L -> "${seconds}s left"
    seconds < 3600L -> "${seconds / 60}m ${seconds % 60}s left"
    else -> "${seconds / 3600}h ${(seconds % 3600) / 60}m left"
}

private data class LocalDownload(val id: Long, val name: String, val status: Int, val percent: Int, val sizeLabel: String)

private fun formatDownloadBytes(bytes: Long): String = when {
    bytes >= 1_073_741_824L -> String.format(java.util.Locale.US, "%.1f GB", bytes / 1_073_741_824.0)
    bytes >= 1_048_576L -> "${bytes / 1_048_576L} MB"
    bytes > 0L -> "${(bytes / 1024L).coerceAtLeast(1)} KB"
    else -> ""
}

private fun downloadNote(task: com.pova.ui.data.FastDownloadTask): String {
    val size = when {
        task.totalBytes > 0L -> "${formatDownloadBytes(task.downloadedBytes)} / ${formatDownloadBytes(task.totalBytes)}"
        task.downloadedBytes > 0L -> formatDownloadBytes(task.downloadedBytes)
        else -> ""
    }
    val running = task.status == FastDownloadStatus.RUNNING
    val what = when (task.status) {
        FastDownloadStatus.FAILED -> task.errorMessage.ifBlank { "Failed" }
        FastDownloadStatus.PAUSED -> "Paused · ${task.percent}%"
        FastDownloadStatus.QUEUED -> if (PovaDownloader.waitsForTurn(task)) "Waiting its turn" else if (PovaDownloader.onlyWifi()) "Waiting for Wi-Fi" else "Starting…"
        else -> "${task.percent}%"
    }
    val speed = if (running && task.speedBytesPerSec > 0L) "${formatDownloadBytes(task.speedBytesPerSec)}/s" else ""
    return listOf(what, size, speed, if (running) formatEta(task.etaSeconds) else "").filter { it.isNotBlank() }.joinToString(" · ")
}

/** The film that is coming in now. */
@Composable
private fun CurrentDownload(task: com.pova.ui.data.FastDownloadTask, onCancel: () -> Unit) {
    val context = LocalContext.current
    val item = task.about?.item
    val running = task.status == FastDownloadStatus.RUNNING || task.status == FastDownloadStatus.QUEUED
    com.pova.ui.components.BigCard(
        item?.backgroundUrl ?: item?.posterUrl, task.title, Modifier.widthIn(max = 620.dp), facts = downloadNote(task), progress = task.percent / 100f, artHeight = 180.dp,
        // An episode's number is only in the title, so that stays in words.
        logos = remember(item, task.title) { if (item == null || task.about.isEpisode) emptyList() else item.heroArt("logo") },
    ) {
        com.pova.ui.components.MainButton(
            if (running) "Pause" else if (task.status == FastDownloadStatus.FAILED) "Try again" else "Resume", Modifier.weight(1f),
            icon = if (running) Icons.Rounded.Pause else if (task.status == FastDownloadStatus.FAILED) Icons.Rounded.Refresh else Icons.Rounded.PlayArrow,
        ) { if (running) PovaDownloader.pause(context, task.id) else PovaDownloader.resume(context, task.id) }
        com.pova.ui.components.RoundButton(Icons.Rounded.Close, "Cancel download", size = 48.dp, onClick = onCancel)
    }
}

@Composable
private fun DownloadLine(
    item: com.pova.ui.data.CatalogItem?, name: String, note: String, progress: Float?, onDelete: () -> Unit,
    button: androidx.compose.ui.graphics.vector.ImageVector? = Icons.Rounded.PlayArrow, label: String = "Play", main: Boolean = true, onClick: () -> Unit,
) {
    val c = com.pova.ui.theme.LocalPovaColors.current
    Row(
        Modifier.fillMaxWidth().clickable(enabled = button != null, onClick = onClick).padding(PovaSpace.medium),
        Arrangement.spacedBy(PovaSpace.small), Alignment.CenterVertically,
    ) {
        val picture = item?.backgroundUrl ?: item?.posterUrl
        if (picture != null) com.pova.ui.components.RealPosterImage(picture, name, Modifier.size(76.dp, 50.dp).clip(PovaShape.small))
        else Box(Modifier.size(50.dp).clip(PovaShape.small).background(Color.White.copy(alpha = 0.10f)), Alignment.Center) {
            Icon(Icons.Rounded.Movie, null, tint = c.accent, modifier = Modifier.size(22.dp))
        }
        Column(Modifier.weight(1f).padding(start = PovaSpace.hair), Arrangement.spacedBy(PovaSpace.micro)) {
            androidx.compose.material3.Text(name, color = Color.White, fontSize = PovaTextSize.body, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(note, color = Color.White.copy(alpha = 0.68f), fontSize = PovaTextSize.small, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (progress != null) com.pova.ui.components.ProgressLine(progress, Modifier.padding(top = 3.dp))
        }
        com.pova.ui.components.RoundButton(Icons.Rounded.DeleteOutline, "Delete download", tint = Color.White.copy(alpha = 0.72f), size = 38.dp, onClick = onDelete)
        if (button != null) Box(
            Modifier.size(38.dp).clip(CircleShape).then(if (main) Modifier.accentFill() else Modifier.pane(CircleShape)).clickable(onClick = onClick),
            Alignment.Center,
        ) { Icon(button, label, tint = if (main) c.onAccent else Color.White, modifier = Modifier.size(21.dp)) }
    }
}

@Composable
internal fun DownloadShelf(state: PovaAppState) {
    val context = LocalContext.current
    val c = com.pova.ui.theme.LocalPovaColors.current
    val fastDownloads = PovaDownloader.tasks.filter { it.profileId == state.activeProfile.id }
    val manager = remember { context.getSystemService(DownloadManager::class.java) }
    var downloads by remember(state.activeProfile.id) { mutableStateOf(emptyList<LocalDownload>()) }
    var refreshTick by remember { mutableIntStateOf(0) }

    fun cancelDownload(id: Long) {
        runCatching { manager.remove(id) }
        val prefs = context.getSharedPreferences("pova_downloads", Context.MODE_PRIVATE)
        val updated = prefs.getStringSet(state.activeProfile.id, emptySet()).orEmpty() - id.toString()
        prefs.edit().putStringSet(state.activeProfile.id, updated).apply()
        downloads = downloads.filterNot { it.id == id }
        refreshTick++
        state.toastMessage = "Download removed"
    }

    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(state.activeProfile.id, refreshTick) {
        while (isActive) {
            val ids = context.getSharedPreferences("pova_downloads", Context.MODE_PRIVATE)
                .getStringSet(state.activeProfile.id, emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }
            if (ids.isEmpty()) {
                downloads = emptyList()
                break
            }
            downloads = withContext(Dispatchers.IO) {
                runCatching {
                    manager.query(DownloadManager.Query().setFilterById(*ids.toLongArray())).use { cursor ->
                        fun number(name: String) = cursor.getLong(cursor.getColumnIndexOrThrow(name))
                        buildList {
                            while (cursor.moveToNext()) {
                                val bytes = number(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                                val total = number(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                                val progress = if (total > 0) ((100L * bytes) / total).toInt().coerceIn(0, 100) else 0
                                val sizeLbl = formatDownloadBytes(if (total > 0) total else bytes)
                                add(
                                    LocalDownload(
                                        number(DownloadManager.COLUMN_ID),
                                        cursor.getString(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TITLE)).orEmpty(),
                                        number(DownloadManager.COLUMN_STATUS).toInt(),
                                        progress,
                                        sizeLbl,
                                    ),
                                )
                            }
                        }
                    }
                }.getOrDefault(emptyList())
            }
            if (downloads.isNotEmpty() && downloads.all {
                    it.status == DownloadManager.STATUS_SUCCESSFUL || it.status == DownloadManager.STATUS_FAILED
                }) break
            delay(2000)
            lifecycle.untilSeen()
        }
    }
    var pendingRemoveTask by remember { mutableStateOf<com.pova.ui.data.FastDownloadTask?>(null) }
    var pendingRemoveLegacy by remember { mutableStateOf<LocalDownload?>(null) }
    fun openLegacy(entry: LocalDownload) = runCatching {
        val uri = requireNotNull(manager.getUriForDownloadedFile(entry.id))
        context.startActivity(
            android.content.Intent(android.content.Intent.ACTION_VIEW).setDataAndType(uri, "video/*").addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION),
        )
    }.onFailure { state.toastMessage = "Could not open this download" }

    val files = PovaDownloader.tasks.map { it.filePath to it.status }
    var space by remember { mutableStateOf("") }
    LaunchedEffect(files, refreshTick, downloads) {
        space = withContext(Dispatchers.IO) {
            val dir = context.getExternalFilesDir(android.os.Environment.DIRECTORY_MOVIES) ?: context.filesDir
            val used = files.distinctBy { it.first }.sumOf { java.io.File(it.first).length() }
            val available = runCatching { android.os.StatFs(dir.absolutePath).availableBytes }.getOrNull()
                ?: return@withContext ""
            val free = formatDownloadBytes(available).ifBlank { "0 KB" }
            "$free free  ·  ${formatDownloadBytes(used).ifBlank { "0 KB" }} used by Pova downloads"
        }
    }
    if (space.isNotEmpty()) Text(space, Modifier.padding(vertical = 8.dp), color = Color.White.copy(alpha = .72f), fontSize = PovaTextSize.small)
    if (fastDownloads.isEmpty() && downloads.isEmpty()) {
        com.pova.ui.components.EmptyMessageCard(
            "Your offline collection", "Tap Download beside any direct video source to watch offline anytime.", "",
            actionLabel = "Browse Titles", onAction = { state.currentTab = MainTab.SEARCH },
        )
    } else LazyColumn(verticalArrangement = Arrangement.spacedBy(PovaSpace.medium), contentPadding = PaddingValues(bottom = PovaSpace.dock)) {
        val waiting = fastDownloads.filter { it.status != FastDownloadStatus.COMPLETED }
        val current = waiting.firstOrNull { it.status == FastDownloadStatus.RUNNING } ?: waiting.firstOrNull()
        val ready = fastDownloads.filter { it.status == FastDownloadStatus.COMPLETED }
        if (current != null) item(key = "current:" + current.id) { CurrentDownload(current) { pendingRemoveTask = current } }
        val others = waiting.filter { it !== current }
        if (others.isNotEmpty()) item(key = "others") {
            Column(Modifier.fillMaxWidth().pane(PovaShape.card)) {
                others.forEachIndexed { index, task ->
                    if (index > 0) com.pova.ui.components.RowLine()
                    val running = task.status == FastDownloadStatus.RUNNING || task.status == FastDownloadStatus.QUEUED
                    DownloadLine(
                        task.about?.item, task.title, downloadNote(task), null, onDelete = { pendingRemoveTask = task },
                        button = if (running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, label = if (running) "Pause" else "Resume", main = false,
                    ) { if (running) PovaDownloader.pause(context, task.id) else PovaDownloader.resume(context, task.id) }
                }
            }
        }
        waiting.filter { it.status == FastDownloadStatus.FAILED && it.about != null }.forEach { task ->
            item(key = "alternate:" + task.id) {
                val about = requireNotNull(task.about)
                androidx.compose.material3.TextButton(onClick = {
                    if (state.mayWatch(about.item)) state.openStreamPicker(about.item, about.videoId, about.label)
                }) { Text(if (waiting.size == 1) "Choose another source" else "Choose another source · " + task.title) }
            }
        }
        if (ready.isNotEmpty()) {
            item(key = "ready title") {
                Row(Modifier.fillMaxWidth().padding(top = PovaSpace.small), verticalAlignment = Alignment.CenterVertically) {
                    com.pova.ui.components.SerifTitle("Ready to watch", Modifier.weight(1f))
                    Text(formatDownloadBytes(ready.sumOf { it.totalBytes }), color = c.accent, fontSize = PovaTextSize.small, fontWeight = FontWeight.Bold)
                }
            }
            item(key = "ready") {
                Column(Modifier.fillMaxWidth().pane(PovaShape.card)) {
                    ready.forEachIndexed { index, task ->
                        if (index > 0) com.pova.ui.components.RowLine()
                        DownloadLine(task.about?.item, task.title, formatDownloadBytes(task.totalBytes), null, onDelete = { pendingRemoveTask = task }) {
                            if (java.io.File(task.filePath).length() > 0L) state.playDownload(task) else state.toastMessage = "This file is no longer on the device"
                        }
                    }
                }
            }
        }
        // Saved by an older pova, through Android's own downloader.
        if (downloads.isNotEmpty()) item(key = "older") {
            Column(Modifier.fillMaxWidth().pane(PovaShape.card)) {
                downloads.forEachIndexed { index, entry ->
                    if (index > 0) com.pova.ui.components.RowLine()
                    val done = entry.status == DownloadManager.STATUS_SUCCESSFUL
                    val note = when {
                        done -> "Ready to play"
                        entry.status == DownloadManager.STATUS_FAILED -> "Download failed"
                        entry.status == DownloadManager.STATUS_PAUSED -> "Paused · ${entry.percent}%"
                        else -> "Downloading · ${entry.percent}%"
                    } + if (entry.sizeLabel.isBlank()) "" else " · ${entry.sizeLabel}"
                    DownloadLine(
                        null, entry.name, note, if (done || entry.status == DownloadManager.STATUS_FAILED) null else entry.percent / 100f,
                        onDelete = { pendingRemoveLegacy = entry }, button = if (done) Icons.Rounded.PlayArrow else null,
                    ) { openLegacy(entry) }
                }
            }
        }
    }
    pendingRemoveTask?.let { target ->
        GlassQuestion(
            "Delete download?", "Remove \"${target.title}\" and delete its downloaded file from your device?", "Delete",
            onConfirm = {
                PovaDownloader.remove(context, target.id)
                state.toastMessage = "Download deleted"
                pendingRemoveTask = null
            },
            onDismiss = { pendingRemoveTask = null },
        )
    }
    pendingRemoveLegacy?.let { target ->
        val isActive = target.status == DownloadManager.STATUS_RUNNING ||
            target.status == DownloadManager.STATUS_PENDING ||
            target.status == DownloadManager.STATUS_PAUSED
        GlassQuestion(
            if (isActive) "Cancel download?" else "Delete download?",
            if (isActive) "Stop downloading \"${target.name}\" and remove its partial file?"
            else "Remove \"${target.name}\" and delete its downloaded file from your device?",
            if (isActive) "Stop & Remove" else "Delete",
            onConfirm = { cancelDownload(target.id); pendingRemoveLegacy = null },
            onDismiss = { pendingRemoveLegacy = null },
        )
    }
}

/** Android 13 shows download progress only after asking. Downloads run either way. */
internal fun askForDownloadNotice(context: Context) {
    val permission = "android.permission.POST_NOTIFICATIONS"
    val activity = context as? android.app.Activity ?: return
    if (android.os.Build.VERSION.SDK_INT >= 33 &&
        activity.checkSelfPermission(permission) != android.content.pm.PackageManager.PERMISSION_GRANTED
    ) {
        activity.requestPermissions(arrayOf(permission), 0)
    }
}
