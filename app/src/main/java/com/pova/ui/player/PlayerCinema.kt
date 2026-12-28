package com.pova.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pova.ui.components.Icon
import com.pova.ui.components.SerifName
import com.pova.ui.components.Text
import com.pova.ui.theme.LocalPovaColors
import com.pova.ui.theme.PovaSpace
import com.pova.ui.theme.PovaTextSize
import androidx.compose.material3.Text as NameText

/** Darkens the whole film a little, and its edges more, so that white letters show on a white picture too. */
internal val PlayerShade = Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.78f), 0.34f to Color.Black.copy(alpha = 0.30f), 0.58f to Color.Black.copy(alpha = 0.30f), 1f to Color.Black.copy(alpha = 0.90f))

/** Above the film: the way back and what is playing. [onFacts] opens the list of episodes. */
@Composable
internal fun PlayerTop(title: String, facts: String, modifier: Modifier = Modifier, onFacts: (() -> Unit)? = null, onBack: (() -> Unit)?) {
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(PovaSpace.tight), Alignment.CenterVertically) {
        if (onBack != null) PlayerRound(PlayerButton("Back", Icons.AutoMirrored.Rounded.ArrowBack, onClick = onBack), below = true, bare = true)
        Column(Modifier.weight(1f).padding(horizontal = 6.dp), Arrangement.spacedBy(PovaSpace.micro)) {
            if (title.isNotEmpty()) SerifName(title, size = 21.sp)
            if (facts.isNotEmpty()) Row(if (onFacts != null) Modifier.clip(CircleShape).clickable(onClickLabel = "Episodes", onClick = onFacts) else Modifier, verticalAlignment = Alignment.CenterVertically) {
                Text(facts, color = Color.White.copy(alpha = 0.70f), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (onFacts != null) Icon(Icons.Rounded.KeyboardArrowDown, null, Modifier.padding(start = 3.dp).size(18.dp), tint = Color.White.copy(alpha = 0.70f))
            }
        }
    }
}

/** Below the time bar: the sound at one end, and at the other what has a name, then what its picture says by itself. */
@Composable
internal fun PlayerFoot(first: PlayerButton, named: List<PlayerButton>, plain: List<PlayerButton>, modifier: Modifier = Modifier) = BoxWithConstraints(modifier.fillMaxWidth()) {
    val small = maxWidth < 660.dp
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(2.dp), Alignment.CenterVertically) {
        PlayerRound(first, bare = true)
        Row(Modifier.weight(1f), Arrangement.spacedBy(2.dp, Alignment.End), Alignment.CenterVertically) {
            named.forEachIndexed { n, button ->
                val ink = if (button.active) LocalPovaColors.current.accent else Color.White
                // On a small phone the last one is only its picture.
                if (small && n == named.lastIndex) PlayerRound(button, bare = true) else Row(
                    // A longer name gets more room; the 7 stands for the picture beside it.
                    Modifier.weight(com.pova.ui.data.Lang.t(button.name).length + 7f, fill = false).clip(CircleShape).clickable(onClick = button.onClick).height(42.dp).padding(horizontal = if (small) 8.dp else 13.dp),
                    Arrangement.spacedBy(9.dp), Alignment.CenterVertically,
                ) {
                    Icon(button.icon, null, Modifier.size(22.dp), tint = ink)
                    Text(button.name, color = ink, fontSize = PovaTextSize.body, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        plain.forEach { PlayerRound(it, bare = true) }
    }
}

/** How far the film is. Drag or tap it to go somewhere else. */
@Composable
internal fun PlayerTimeBar(
    positionMs: Long, durationMs: Long, bufferedMs: Long, intro: LongRange?, pictureAt: (Long) -> SeekPicture?,
    onStep: (Long) -> Unit, onPlay: () -> Unit, onTouch: () -> Unit, modifier: Modifier = Modifier, onSeek: (Long) -> Unit,
) {
    val c = LocalPovaColors.current
    var dragged by remember { mutableStateOf(false) }
    var draggedMs by remember { mutableLongStateOf(0L) }
    var barWidth by remember { mutableIntStateOf(0) }
    val seek by rememberUpdatedState(onSeek)
    val touch by rememberUpdatedState(onTouch)
    val pos = if (dragged) draggedMs else positionMs
    val frac = if (durationMs > 0) (pos.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    Row(modifier.fillMaxWidth().height(34.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        val time: @Composable (String, TextAlign) -> Unit = { words, side -> NameText(words, Modifier.widthIn(min = 38.dp), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = side, maxLines = 1) }
        time(formatTimeMs(pos), TextAlign.Start)
        Box(
            Modifier.weight(1f).height(30.dp)
                .pointerInput(durationMs) {
                    if (durationMs > 0L) detectTapGestures { seek(((it.x / size.width).coerceIn(0f, 1f) * durationMs).toLong()) }
                }
                .pointerInput(durationMs) {
                    if (durationMs <= 0L) return@pointerInput
                    fun follow(x: Float) {
                        draggedMs = ((x / size.width).coerceIn(0f, 1f) * durationMs).toLong()
                        touch()
                    }
                    detectHorizontalDragGestures(
                        onDragStart = { follow(it.x); dragged = true },
                        onHorizontalDrag = { change, _ -> change.consume(); follow(change.position.x) },
                        onDragEnd = { seek(draggedMs); dragged = false },
                        onDragCancel = { dragged = false },
                    )
                },
            Alignment.Center,
        ) {
            if (dragged) pictureAt(pos)?.let { picture ->
                SeekPreview(
                    picture, formatTimeMs(pos),
                    Modifier.align(Alignment.TopStart).wrapContentSize(Alignment.TopStart, unbounded = true).offset {
                        val width = 168.dp.roundToPx()
                        IntOffset((frac * barWidth - width / 2f).toInt().coerceIn(0, (barWidth - width).coerceAtLeast(0)), -104.dp.roundToPx())
                    },
                )
            }
            Canvas(Modifier.fillMaxWidth().height(20.dp).onSizeChanged { barWidth = it.width }) {
                val track = 4.dp.toPx()
                val top = (size.height - track) / 2f
                val corner = CornerRadius(track / 2f, track / 2f)
                drawRoundRect(Color.White.copy(alpha = 0.26f), Offset(0f, top), Size(size.width, track), corner)
                if (durationMs > 0 && bufferedMs > pos) drawRoundRect(Color.White.copy(alpha = 0.30f), Offset(0f, top), Size((bufferedMs.toFloat() / durationMs).coerceIn(0f, 1f) * size.width, track), corner)
                if (intro != null && intro.last in 1L..durationMs) {
                    val from = (intro.first.toFloat() / durationMs).coerceIn(0f, 1f) * size.width
                    val to = (intro.last.toFloat() / durationMs).coerceIn(0f, 1f) * size.width
                    if (to > from) drawRoundRect(Color(0xFFFFCD91).copy(alpha = 0.78f), Offset(from, top), Size((to - from).coerceAtLeast(track), track), corner)
                }
                val done = frac * size.width
                if (done > 0f) drawRoundRect(Brush.horizontalGradient(listOf(c.accent.copy(alpha = 0.85f), c.accent)), Offset(0f, top), Size(done, track), corner)
                // The knob comes with the finger.
                if (dragged) {
                    val thumb = 7.dp.toPx()
                    drawCircle(Color.White, thumb, Offset(done.coerceIn(thumb, (size.width - thumb).coerceAtLeast(thumb)), size.height / 2f))
                }
            }
        }
        time(if (durationMs > 0) "-" + formatTimeMs((durationMs - pos).coerceAtLeast(0)) else "", TextAlign.End)
    }
}

/** An episode in the list beside the film. */
@Composable
internal fun PlayerEpisode(episode: com.pova.ui.data.EpisodeItem, playing: Boolean, picture: String?, onClick: () -> Unit) {
    val c = LocalPovaColors.current
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(if (playing) c.accent.copy(alpha = 0.17f) else Color.Transparent).clickable(onClick = onClick).padding(7.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        com.pova.ui.components.RealPosterImage(episode.thumbnail ?: picture, "", Modifier.size(100.dp, 57.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(9.dp)))
        Column(Modifier.weight(1f), Arrangement.spacedBy(PovaSpace.micro)) {
            NameText("${episode.episode}. ${episode.title}", color = Color.White, fontSize = PovaTextSize.body, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val note = if (playing) "Playing now" else episode.released.orEmpty()
            if (note.isNotEmpty()) Text(note, color = if (playing) c.accent else Color.White.copy(alpha = 0.70f), fontSize = PovaTextSize.small, maxLines = 1)
        }
    }
}

/** What the video and the sound are made of, in the words people know. */
internal fun formatName(mime: String?): String = when (mime) {
    null -> ""
    "video/avc" -> "H.264"
    "video/hevc" -> "HEVC"
    "video/av01" -> "AV1"
    "video/dolby-vision" -> "Dolby Vision"
    "video/x-vnd.on2.vp9" -> "VP9"
    "audio/ac3" -> "Dolby Digital"
    "audio/eac3", "audio/eac3-joc" -> "Dolby Digital+"
    "audio/true-hd" -> "Dolby TrueHD"
    "audio/vnd.dts", "audio/vnd.dts.hd" -> "DTS"
    "audio/mp4a-latm" -> "AAC"
    else -> mime.substringAfter('/').uppercase()
}

@Composable
internal fun PlayerFact(name: String, value: String) = Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp), Arrangement.spacedBy(PovaSpace.micro)) {
    Text(name, color = Color.White.copy(alpha = 0.66f), fontSize = PovaTextSize.small)
    Text(value, color = Color.White, fontSize = PovaTextSize.body, fontWeight = FontWeight.SemiBold)
}
