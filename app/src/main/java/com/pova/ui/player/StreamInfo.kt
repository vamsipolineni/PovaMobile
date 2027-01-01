@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
package com.pova.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.ExoPlayer
import com.pova.ui.data.StreamSource
import com.pova.ui.data.sourceFacts
import java.util.Locale
import kotlinx.coroutines.delay

/** Which kind of light the picture has. Null when the file does not say. */
internal fun lightOf(format: Format): String? = when {
    format.sampleMimeType == MimeTypes.VIDEO_DOLBY_VISION -> "Dolby Vision"
    else -> when (format.colorInfo?.colorTransfer) {
        C.COLOR_TRANSFER_ST2084 -> "HDR10"
        C.COLOR_TRANSFER_HLG -> "HLG"
        C.COLOR_TRANSFER_SDR, C.COLOR_TRANSFER_SRGB, C.COLOR_TRANSFER_GAMMA_2_2 -> "SDR"
        else -> null
    }
}

internal fun bitrateWords(bits: Double): String? = when {
    bits <= 0 || bits.isNaN() || bits.isInfinite() -> null
    bits >= 1_000_000 -> String.format(Locale.ROOT, "%.1f Mb/s", bits / 1_000_000)
    else -> "${Math.round(bits / 1000)} kb/s"
}

internal fun frameWords(rate: Float): String? =
    if (rate <= 0f || rate.isNaN()) null else String.format(Locale.ROOT, "%.3f", rate).trimEnd('0').trimEnd('.') + " fps"

/** What the whole file needs on average, when its size is known. Null when that cannot be. */
internal fun averageBits(sizeMb: Double, durationMs: Long): Double? =
    if (sizeMb <= 0 || durationMs < 60_000L) null else (sizeMb * 1024 * 1024 * 8 / (durationMs / 1000.0)).takeIf { it < 400_000_000 }

/** Frames counted while the film plays on, for files that do not say how many a second they have. */
internal class FrameCounter {
    private var from: Pair<Long, Int>? = null
    private var last = 0L
    var rate = 0f
        private set

    /** [atMs] is the place in the film, so the speed does not matter. A jump begins anew. */
    fun count(atMs: Long, frames: Int) {
        val start = from
        if (start == null || atMs < last || atMs - last > 5_000 || frames < start.second) { from = atMs to frames; last = atMs; return }
        last = atMs
        val long = atMs - start.first
        if (long >= 3_000) rate = (frames - start.second) * 1000f / long
    }
}

private class StreamNow(val video: Format?, val audio: Format?, val shown: Int, val dropped: Int, val rate: Float, val durationMs: Long)

/** What is playing now. It is only looked at while this page is open. */
@Composable
internal fun StreamInformation(player: ExoPlayer, stream: StreamSource) {
    val counter = remember(player) { FrameCounter() }
    fun look(): StreamNow {
        val counts = player.videoDecoderCounters?.apply { ensureUpdated() }
        val shown = counts?.renderedOutputBufferCount ?: 0
        val dropped = counts?.droppedBufferCount ?: 0
        counter.count(player.currentPosition, shown + dropped)
        return StreamNow(player.videoFormat, player.audioFormat, shown, dropped, counter.rate, player.duration)
    }
    var now by remember(player) { mutableStateOf(look()) }
    LaunchedEffect(player) { while (true) { delay(1_000); now = look() } }
    StreamFacts(stream, now.video, now.audio, now.rate, now.shown, now.dropped, now.durationMs)
}

@Composable
internal fun StreamFacts(stream: StreamSource, video: Format?, audio: Format?, counted: Float, shown: Int, dropped: Int, durationMs: Long) = PanelCard {
    val size = remember(stream) { sourceFacts(stream) }
    PlayerFact("Source", stream.addonName)
    PlayerFact("Picture", video?.let { "${it.width} × ${it.height} · ${formatName(it.sampleMimeType)}" } ?: "Video unavailable")
    if (video != null) {
        lightOf(video)?.let { PlayerFact("Dynamic range", it) }
        // What the file says goes before what was counted.
        (frameWords(video.frameRate) ?: frameWords(Math.round(counted).toFloat())?.let { "about $it" })?.let { PlayerFact("Frame rate", it) }
        val exact = bitrateWords(video.bitrate.toDouble())
        val about = averageBits(size.sizeMb, durationMs)?.let(::bitrateWords)
        if (exact != null) PlayerFact("Video bitrate", exact) else if (about != null) PlayerFact("Bitrate", "about $about")
        if (shown > 0) PlayerFact("Dropped frames", String.format(Locale.ROOT, "%,d of %,d", dropped, shown + dropped))
    }
    PlayerFact("Sound", audio?.let {
        listOfNotNull(
            formatName(it.sampleMimeType).ifBlank { null },
            when (it.channelCount) { Format.NO_VALUE -> null; 1 -> "Mono"; 2 -> "Stereo"; 6 -> "5.1"; 8 -> "7.1"; else -> "${it.channelCount} channels" },
            bitrateWords(it.bitrate.toDouble()),
        ).joinToString(" · ")
    } ?: "Audio unavailable")
}
