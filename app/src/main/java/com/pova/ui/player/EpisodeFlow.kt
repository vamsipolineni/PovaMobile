package com.pova.ui.player

import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SkipNext
import com.pova.ui.components.Icon
import com.pova.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pova.ui.components.RealPosterImage
import com.pova.ui.components.glass
import com.pova.ui.components.pictureCard
import com.pova.ui.components.meltDown
import com.pova.ui.components.SerifName
import com.pova.ui.components.PictureButton
import com.pova.ui.components.MainButton
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.draw.drawBehind
import androidx.compose.material.icons.rounded.Close
import com.pova.ui.data.EpisodeItem
import com.pova.ui.theme.LocalPovaColors
import com.pova.ui.theme.PovaMotion
import com.pova.ui.theme.PovaSpace
import com.pova.ui.theme.PovaTextSize

private const val FIXED_SKIP_MS = 85_000L
private const val INTRO_ZONE_MS = 300_000L

/** How long before the end the next episode announces itself: 30 seconds, less for very short episodes. */
fun nextUpWindow(durationMs: Long): Long = minOf(30_000L, durationMs / 4)

/** Whether the next episode card belongs on screen now. */
fun showsNextUp(positionMs: Long, durationMs: Long): Boolean =
    durationMs > 0L && positionMs > 0L && durationMs - positionMs <= nextUpWindow(durationMs)

/** A jump past the intro: exact when the add-on knows where it ends, otherwise a fixed 85 seconds. */
data class IntroSkip(val toMs: Long, val exact: Boolean)

fun introSkip(positionMs: Long, durationMs: Long, introStartMs: Long, introEndMs: Long, isSeries: Boolean, alreadySkipped: Boolean): IntroSkip? = when {
    durationMs <= 0L -> null
    introEndMs in 1L..durationMs ->
        if (positionMs in introStartMs until introEndMs) IntroSkip(introEndMs, exact = true) else null
    // Without exact times it is only offered early on, once, and in episodes long enough to have an intro.
    isSeries && !alreadySkipped && durationMs >= 2 * INTRO_ZONE_MS && positionMs < INTRO_ZONE_MS ->
        IntroSkip(positionMs + FIXED_SKIP_MS, exact = false)
    else -> null
}

@Composable
fun SkipIntroButton(skip: IntroSkip?, modifier: Modifier = Modifier, onSkip: (IntroSkip) -> Unit) {
    val c = LocalPovaColors.current
    AnimatedVisibility(skip != null, modifier, enter = fadeIn(tween(180)), exit = fadeOut(tween(180))) {
        val target = skip ?: return@AnimatedVisibility
        Row(
            Modifier
                .glass(CircleShape)
                .clickable { onSkip(target) }
                .padding(horizontal = PovaSpace.large, vertical = PovaSpace.snug),
            Arrangement.spacedBy(PovaSpace.tight),
            Alignment.CenterVertically,
        ) {
            Text(if (target.exact) "Skip intro" else "Skip intro · 85s", color = Color.White, fontSize = PovaTextSize.body, fontWeight = FontWeight.Bold)
            Icon(Icons.Rounded.SkipNext, null, Modifier.size(18.dp), tint = c.accent)
        }
    }
}

/** What plays next, with the seconds left. [secondsLeft] is null while its source is being found. */
@Composable
fun NextEpisodeCard(
    episode: EpisodeItem?,
    fallbackArt: String?,
    secondsLeft: Int?,
    progress: Float,
    modifier: Modifier = Modifier,
    onFocused: (Boolean) -> Unit = {},
    onPlay: () -> Unit,
    onCancel: () -> Unit,
) {
    val c = LocalPovaColors.current
    AnimatedVisibility(
        episode != null,
        modifier,
        enter = fadeIn(tween(260)) + slideInHorizontally(tween(320, easing = PovaMotion.ease)) { it / 3 },
        exit = fadeOut(tween(160)) + slideOutHorizontally(tween(200)) { it / 4 },
    ) {
        val next = episode ?: return@AnimatedVisibility
        val focus = androidx.compose.runtime.remember { androidx.compose.ui.focus.FocusRequester() }
        // With a remote, OK plays the next episode right away.
        if (com.pova.ui.components.LocalIsTv.current) {
            androidx.compose.runtime.LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
            androidx.compose.runtime.DisposableEffect(Unit) { onDispose { onFocused(false) } }
        }
        Box(
            Modifier.focusRequester(focus).onFocusChanged { onFocused(it.hasFocus) }.focusGroup().width(290.dp)
                .pictureCard(RoundedCornerShape(24.dp)).clickable(enabled = false) {},
        ) {
            RealPosterImage(next.thumbnail ?: fallbackArt, next.title, Modifier.fillMaxWidth().height(134.dp).meltDown(0.34f))
            Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 74.dp, bottom = 14.dp), Arrangement.spacedBy(PovaSpace.snug)) {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(PovaSpace.medium), Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), Arrangement.spacedBy(PovaSpace.micro)) {
                        Text(
                            if (secondsLeft != null) "Next episode" else "Finding a source…",
                            color = Color.White, fontSize = PovaTextSize.label, fontWeight = FontWeight.Bold,
                        )
                        SerifName(next.title.ifBlank { com.pova.ui.data.Lang.t("Episode ${next.episode}") }, size = PovaTextSize.heading)
                        Text("Season ${next.season} · Episode ${next.episode}", color = Color.White.copy(alpha = 0.72f), fontSize = PovaTextSize.label)
                    }
                    Box(
                        Modifier.size(46.dp).drawBehind {
                            val line = 3.dp.toPx()
                            val area = androidx.compose.ui.geometry.Size(size.width - line, size.height - line)
                            val start = androidx.compose.ui.geometry.Offset(line / 2, line / 2)
                            drawCircle(Color.Black.copy(alpha = 0.34f))
                            drawArc(Color.White.copy(alpha = 0.18f), 0f, 360f, false, start, area, style = Stroke(line))
                            drawArc(c.accent, -90f, 360f * (1f - progress.coerceIn(0f, 1f)), false, start, area, style = Stroke(line, cap = StrokeCap.Round))
                        },
                        Alignment.Center,
                    ) { SerifName(secondsLeft?.toString() ?: "…", size = PovaTextSize.strong) }
                }
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(PovaSpace.small), Alignment.CenterVertically) {
                    MainButton("Play now", Modifier.weight(1f), height = 42.dp, onClick = onPlay)
                    PictureButton(Icons.Rounded.Close, "Cancel", onClick = onCancel)
                }
            }
        }
    }
}
