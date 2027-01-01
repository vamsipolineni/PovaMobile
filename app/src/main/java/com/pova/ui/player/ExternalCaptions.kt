@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
package com.pova.ui.player

import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.text.Cue
import androidx.media3.extractor.text.DefaultSubtitleParserFactory
import androidx.media3.extractor.text.SubtitleParser
import androidx.media3.ui.SubtitleView
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class ExternalCaptions(
    val input: String, val fileId: Long?, val label: String,
    private val times: LongArray, private val frames: List<List<Cue>>
) {
    fun index(time: Long) = times.binarySearch(time).let { if (it < 0) -it - 2 else it }
    fun at(index: Int) = frames.getOrNull(index).orEmpty()

    // Schedule just the next change. Seeks, speed changes and pauses reset the timer.
    fun bind(player: Player, view: SubtitleView, timing: SubtitleTiming): () -> Unit {
        val clock = object : Player.Listener, Runnable {
            var last = Int.MIN_VALUE
            override fun onEvents(player: Player, events: Player.Events) = run()
            override fun run() {
                view.removeCallbacks(this)
                val now = player.currentPosition.let { it - timing.at(it) }
                val i = index(now)
                if (i != last) {
                    view.setCues(at(i))
                    last = i
                }
                val next = times.getOrNull(i + 1) ?: return
                if (player.isPlaying) view.postDelayed(this,
                    ((next - now) / player.playbackParameters.speed).toLong().coerceIn(10L, 60_000L))
            }
        }
        player.addListener(clock)
        clock.run()
        return { player.removeListener(clock); view.removeCallbacks(clock) }
    }
}

internal suspend fun parseExternal(file: File, input: String, id: Long?, label: String) = withContext(Dispatchers.Default) {
    val mime = when (file.extension) {
        "ass" -> MimeTypes.TEXT_SSA
        "vtt" -> MimeTypes.TEXT_VTT
        else -> MimeTypes.APPLICATION_SUBRIP
    }
    val parser = DefaultSubtitleParserFactory().create(Format.Builder().setSampleMimeType(mime).build())
    val events = sortedMapOf<Long, MutableList<Pair<Int, List<Cue>>>>()
    var key = 0
    parser.parse(file.readBytes(), SubtitleParser.OutputOptions.allCues()) { group ->
        if (group.cues.isNotEmpty() && group.durationUs > 0) {
            val number = key++
            events.getOrPut(group.startTimeUs / 1000) { mutableListOf() }.add(number to group.cues)
            events.getOrPut((group.startTimeUs + group.durationUs) / 1000) { mutableListOf() }.add(number to emptyList())
        }
    }
    require(events.isNotEmpty())
    val active = linkedMapOf<Int, List<Cue>>()
    val frames = events.values.map { changes ->
        for ((number, cues) in changes) if (cues.isEmpty()) active.remove(number) else active[number] = cues
        require(active.size <= 128)
        active.values.flatten()
    }
    ExternalCaptions(input, id, label, events.keys.toLongArray(), frames)
}

internal class CaptionRequests {
    var current = 0L
        private set
    fun invalidate() { current++ }
}
