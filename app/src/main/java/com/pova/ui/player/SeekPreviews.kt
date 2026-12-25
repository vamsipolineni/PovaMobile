package com.pova.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import com.pova.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.toBitmap
import com.pova.ui.data.StreamSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.runInterruptible
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/** One small picture: a whole image, or a part of a sheet that holds many. */
data class SeekPicture(val startMs: Long, val endMs: Long, val url: String, val part: Part? = null) {
    data class Part(val x: Int, val y: Int, val width: Int, val height: Int)
}

private val stamp = Regex("""(?:(\d+):)?(\d{1,2}):(\d{2})[.,](\d{3})""")
private val cut = Regex("""#xywh=(?:pixel:)?(\d+),(\d+),(\d+),(\d+)""")

private fun timeOf(text: String): Long? = stamp.find(text)?.destructured?.let { (h, m, s, ms) ->
    (h.toLongOrNull() ?: 0L) * 3_600_000L + m.toLong() * 60_000L + s.toLong() * 1_000L + ms.toLong()
}

/** Reads the usual preview file: WebVTT whose lines are picture addresses, relative to [baseUrl]. */
fun parseSeekPictures(vtt: String, baseUrl: String): List<SeekPicture> {
    val base = baseUrl.toHttpUrlOrNull() ?: return emptyList()
    val lines = vtt.removePrefix("\uFEFF").lines().map { it.trim() }
    return lines.indices.filter { "-->" in lines[it] }.mapNotNull { i ->
        val start = timeOf(lines[i].substringBefore("-->")) ?: return@mapNotNull null
        val end = timeOf(lines[i].substringAfter("-->")) ?: return@mapNotNull null
        val target = lines.getOrNull(i + 1)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val part = cut.find(target)?.destructured?.let { (x, y, w, h) -> SeekPicture.Part(x.toInt(), y.toInt(), w.toInt(), h.toInt()) }
        val url = base.resolve(target.substringBefore('#'))?.toString() ?: return@mapNotNull null
        SeekPicture(start, end, url, part?.takeIf { it.width > 0 && it.height > 0 })
    }.sortedBy { it.startMs }
}

/** The picture for a moment; between two pictures, the one before. */
fun List<SeekPicture>.at(positionMs: Long): SeekPicture? {
    val found = binarySearchBy(positionMs) { it.startMs }
    return getOrNull(if (found >= 0) found else -found - 2)
}

private val http by lazy { OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS).build() }

/** The pictures the add-on sent with [stream]; empty when it sent none, as most do. */
@Composable
internal fun rememberSeekPictures(stream: StreamSource): List<SeekPicture> {
    var pictures by remember(stream.previews) { mutableStateOf(emptyList<SeekPicture>()) }
    LaunchedEffect(stream.previews) {
        val url = stream.previews ?: return@LaunchedEffect
        pictures = try {
            val request = Request.Builder().url(url).apply { stream.headers.forEach { (k, v) -> header(k, v) } }.build()
            runInterruptible(Dispatchers.IO) {
                http.newCall(request).execute().use { if (it.isSuccessful) parseSeekPictures(it.body?.string().orEmpty(), url) else emptyList() }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
    }
    return pictures
}

/** What the video looks like at the moment the finger is on. */
@Composable
internal fun SeekPreview(picture: SeekPicture, time: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    // Sheets stay here, so moving along the bar does not load the same one again.
    val sheets = remember { LinkedHashMap<String, ImageBitmap>() }
    // The last picture stays until the next one is there; a black box would flicker while the finger moves.
    var shown by remember { mutableStateOf<Pair<SeekPicture, ImageBitmap>?>(null) }
    val wanted by rememberUpdatedState(picture)
    LaunchedEffect(Unit) {
        // One picture at a time, each to its end, and then the newest: a fast finger must not cancel every one of them.
        snapshotFlow { wanted }.conflate().collect { next ->
            val image = sheets[next.url] ?: run {
                val result = SingletonImageLoader.get(context).execute(ImageRequest.Builder(context).data(next.url).size(coil3.size.Size.ORIGINAL).build())
                (result as? SuccessResult)?.image?.toBitmap()?.asImageBitmap()
            } ?: return@collect
            if (next.url !in sheets && sheets.size >= 3) sheets.remove(sheets.keys.first())
            sheets[next.url] = image
            shown = next to image
        }
    }
    val shape = RoundedCornerShape(12.dp)
    Box(modifier.size(168.dp, 95.dp).clip(shape).background(Color.Black.copy(alpha = 0.80f)).border(1.dp, Color.White.copy(alpha = 0.40f), shape)) {
        shown?.let { (picture, image) ->
            Canvas(Modifier.fillMaxSize()) {
                val x = (picture.part?.x ?: 0).coerceIn(0, image.width - 1)
                val y = (picture.part?.y ?: 0).coerceIn(0, image.height - 1)
                val w = (picture.part?.width ?: image.width).coerceAtMost(image.width - x)
                val h = (picture.part?.height ?: image.height).coerceAtMost(image.height - y)
                val scale = maxOf(size.width / w, size.height / h)
                val drawn = IntSize((w * scale).toInt(), (h * scale).toInt())
                drawImage(
                    image, IntOffset(x, y), IntSize(w, h),
                    IntOffset(((size.width - drawn.width) / 2).toInt(), ((size.height - drawn.height) / 2).toInt()), drawn,
                )
            }
        }
        Text(
            time, Modifier.align(Alignment.BottomCenter).padding(6.dp).clip(RoundedCornerShape(6.dp)).background(Color.Black.copy(alpha = 0.66f)).padding(horizontal = 7.dp, vertical = 2.dp),
            color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
        )
    }
}
