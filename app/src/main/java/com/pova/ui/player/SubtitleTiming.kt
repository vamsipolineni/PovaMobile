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

/** How far subtitles are moved: above zero they appear later, below zero earlier. With a [drift] it grows along the film. */
class SubtitleTiming {
    private class Line(val shiftMs: Int, val drift: Double)
    // Together in one place, because the player reads them on another thread.
    @Volatile private var line = Line(0, 0.0)
    /** At the beginning of the film. */
    val shiftMs get() = line.shiftMs
    /** How much more for each millisecond of the film. */
    val drift get() = line.drift

    fun move(byMs: Int) { line = Line((line.shiftMs + byMs).coerceIn(-LIMIT_MS, LIMIT_MS), line.drift) }
    fun set(shiftMs: Int, drift: Double) { line = Line(shiftMs.coerceIn(-LIMIT_MS, LIMIT_MS), drift.coerceIn(-LIMIT_DRIFT, LIMIT_DRIFT)) }
    fun reset() { line = Line(0, 0.0) }

    /** How far they are moved at one place in the film. */
    fun at(positionMs: Long): Int = line.let { it.shiftMs + Math.round(it.drift * positionMs).toInt() }

    /** Makes them right at both points, each a place in the film and how far they have to be moved there. False when that cannot be. */
    fun fit(first: Pair<Long, Int>, second: Pair<Long, Int>): Boolean {
        val apart = second.first - first.first
        if (kotlin.math.abs(apart) < LEAST_APART_MS) return false
        val drift = (second.second - first.second) / apart.toDouble()
        val shift = first.second - drift * first.first
        if (kotlin.math.abs(drift) > LIMIT_DRIFT || kotlin.math.abs(shift) > LIMIT_MS) return false
        line = Line(Math.round(shift).toInt(), drift)
        return true
    }

    /** The moment of the film the subtitles should believe it is. The player counts from [startUs], not from zero. */
    internal fun shifted(positionUs: Long, startUs: Long = 0L): Long = line.let { positionUs - it.shiftMs * 1_000L - (it.drift * (positionUs - startUs)).toLong() }

    companion object {
        const val LIMIT_MS = 60_000
        /** Films made faster for television are off by 4 percent. */
        const val LIMIT_DRIFT = 0.1
        /** Closer together, a small mistake would become a large one at the end. */
        const val LEAST_APART_MS = 120_000L
        fun label(ms: Int): String = if (ms == 0) "0.0 s" else String.format(Locale.ROOT, "%+.1f s", ms / 1000f)
    }
}

/** Gives the subtitle renderer a clock that runs a little ahead or behind. This works for every kind of subtitle, built in or loaded. */
private class ShiftedText(text: Renderer, private val timing: SubtitleTiming) : ForwardingRenderer(text) {
    private var startUs = 0L

    override fun enable(
        configuration: RendererConfiguration, formats: Array<Format>, stream: SampleStream, positionUs: Long,
        joining: Boolean, mayRenderStartOfStream: Boolean, startPositionUs: Long, offsetUs: Long, mediaPeriodId: MediaSource.MediaPeriodId,
    ) {
        startUs = offsetUs
        super.enable(configuration, formats, stream, timing.shifted(positionUs, startUs), joining, mayRenderStartOfStream, startPositionUs, offsetUs, mediaPeriodId)
    }

    override fun replaceStream(formats: Array<Format>, stream: SampleStream, startPositionUs: Long, offsetUs: Long, mediaPeriodId: MediaSource.MediaPeriodId) {
        startUs = offsetUs
        super.replaceStream(formats, stream, startPositionUs, offsetUs, mediaPeriodId)
    }

    override fun resetPosition(positionUs: Long) = super.resetPosition(timing.shifted(positionUs, startUs))
    override fun render(positionUs: Long, elapsedRealtimeUs: Long) = super.render(timing.shifted(positionUs, startUs), elapsedRealtimeUs)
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
