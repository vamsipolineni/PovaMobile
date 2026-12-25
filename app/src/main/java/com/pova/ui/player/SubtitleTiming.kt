@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.pova.ui.player

import android.content.Context
import android.os.Looper
import androidx.media3.common.Format
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ForwardingRenderer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.RendererConfiguration
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.SampleStream
import androidx.media3.exoplayer.text.TextOutput
import java.util.Locale

/** How far subtitles are moved: above zero they appear later, below zero earlier. */
class SubtitleTiming {
    @Volatile var shiftMs: Int = 0
        private set

    fun move(byMs: Int) {
        shiftMs = (shiftMs + byMs).coerceIn(-LIMIT_MS, LIMIT_MS)
    }

    fun reset() {
        shiftMs = 0
    }

    /** The moment of the film the subtitles should believe it is. */
    internal fun shifted(positionUs: Long): Long = positionUs - shiftMs * 1_000L

    companion object {
        const val LIMIT_MS = 60_000
        fun label(ms: Int): String = if (ms == 0) "0.0 s" else String.format(Locale.ROOT, "%+.1f s", ms / 1000f)
    }
}

/** Gives the subtitle renderer a clock that runs a little ahead or behind. This works for every kind of subtitle, built in or loaded. */
private class ShiftedText(text: Renderer, private val timing: SubtitleTiming) : ForwardingRenderer(text) {
    override fun enable(
        configuration: RendererConfiguration, formats: Array<Format>, stream: SampleStream, positionUs: Long,
        joining: Boolean, mayRenderStartOfStream: Boolean, startPositionUs: Long, offsetUs: Long, mediaPeriodId: MediaSource.MediaPeriodId,
    ) = super.enable(configuration, formats, stream, timing.shifted(positionUs), joining, mayRenderStartOfStream, startPositionUs, offsetUs, mediaPeriodId)

    override fun resetPosition(positionUs: Long) = super.resetPosition(timing.shifted(positionUs))
    override fun render(positionUs: Long, elapsedRealtimeUs: Long) = super.render(timing.shifted(positionUs), elapsedRealtimeUs)
}

internal class PovaRenderers(context: Context, private val timing: SubtitleTiming) : DefaultRenderersFactory(context) {
    override fun buildTextRenderers(
        context: Context, output: TextOutput, outputLooper: Looper, extensionRendererMode: Int, out: ArrayList<Renderer>,
    ) {
        val own = ArrayList<Renderer>()
        super.buildTextRenderers(context, output, outputLooper, extensionRendererMode, own)
        own.mapTo(out) { ShiftedText(it, timing) }
    }
}
