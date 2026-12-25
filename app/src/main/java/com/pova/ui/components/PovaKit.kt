package com.pova.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.SingletonImageLoader
import coil3.decode.BlackholeDecoder
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import com.pova.ui.theme.LocalPovaColors
import com.pova.ui.theme.PovaShape
import com.pova.ui.theme.PovaSpace
import com.pova.ui.theme.PovaTextSize

/** One entry of an [ActionRow]. */
class PageAction(val icon: ImageVector, val label: String, val active: Boolean = false, val onClick: () -> Unit)

/** What to do with a title, as round glass buttons with their names below. */
@Composable
fun ActionRow(actions: List<PageAction>, modifier: Modifier = Modifier) {
    val c = LocalPovaColors.current
    Row(modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.Top) {
        actions.forEach { action ->
            Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(48.dp).clip(CircleShape)
                        .then(if (action.active) Modifier.accentFill() else Modifier.background(Color.White.copy(alpha = 0.13f)).border(1.dp, cardRim, CircleShape))
                        .clickable(onClickLabel = action.label, onClick = action.onClick),
                    contentAlignment = Alignment.Center,
                ) { Icon(action.icon, action.label, tint = if (action.active) c.onAccent else Color.White, modifier = Modifier.size(21.dp)) }
                Text(action.label, color = Color.White.copy(alpha = 0.80f), fontSize = PovaTextSize.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun sheen(): State<Float> = if (LocalPovaColors.current.light) remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
else rememberInfiniteTransition(label = "sheen").animateFloat(0f, 1f, infiniteRepeatable(tween(1_300, easing = LinearEasing)), label = "sheen")

/** A quiet placeholder with a passing light. The light is read while drawing, so nothing recomposes. */
@Composable
private fun Modifier.skeleton(phase: State<Float>): Modifier = drawBehind {
    val x = (phase.value * 2.4f - 0.7f) * size.width
    drawRect(Color.White.copy(alpha = 0.07f))
    drawRect(
        Brush.horizontalGradient(
            listOf(Color.Transparent, Color.White.copy(alpha = 0.07f), Color.Transparent),
            startX = x - size.width * 0.35f, endX = x + size.width * 0.35f,
        ),
    )
}

/** Home while the first titles load: a hero card and two rows, in the sizes the real ones use. */
@Composable
fun HomeSkeleton(posterWidth: Dp, posterHeight: Dp, showHero: Boolean) {
    val phase = sheen()
    Column(verticalArrangement = Arrangement.spacedBy(PovaSpace.large)) {
        if (showHero) {
            Box(
                Modifier.padding(horizontal = 44.dp).fillMaxWidth().height(400.dp)
                    .clip(RoundedCornerShape(25.dp)).skeleton(phase),
            )
        }
        repeat(2) { PosterRowSkeleton(posterWidth, posterHeight, phase) }
    }
}

@Composable
private fun PosterRowSkeleton(posterWidth: Dp, posterHeight: Dp, phase: State<Float>) {
    Column(Modifier.padding(start = PovaSpace.page), verticalArrangement = Arrangement.spacedBy(PovaSpace.medium)) {
        Box(Modifier.width(150.dp).height(20.dp).clip(CircleShape).skeleton(phase))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // The last one runs past the edge, like the real row.
            repeat(4) { Box(Modifier.width(posterWidth).height(posterHeight).clip(RoundedCornerShape(com.pova.ui.theme.CardCorner.poster)).skeleton(phase)) }
        }
    }
}

/** Loads artwork into the cache before it scrolls into view. */
@Composable
fun PreloadArtwork(urls: List<String>) {
    val context = LocalContext.current
    val fetched = remember { mutableSetOf<String>() }
    LaunchedEffect(urls) {
        val loader = SingletonImageLoader.get(context)
        // Only onto the disk. Decoding them all at once, in full size, takes much memory and makes the first scroll stutter.
        urls.filter(fetched::add).forEach {
            loader.enqueue(ImageRequest.Builder(context).data(it).memoryCachePolicy(CachePolicy.DISABLED).decoderFactory(BlackholeDecoder.Factory()).build())
        }
    }
}

/** The name at the top of a tab. */
@Composable
fun ScreenTitle(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, color = LocalPovaColors.current.textPrimary, style = MaterialTheme.typography.headlineLarge)

/** The name of a page that was opened from another one, with the way back. */
@Composable
fun PageTitle(text: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(PovaSpace.snug), Alignment.CenterVertically) {
        RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onClick = onBack)
        Text(
            text, Modifier.weight(1f), color = LocalPovaColors.current.textPrimary,
            style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun RoundButton(icon: ImageVector, label: String, tint: Color = Color.White, size: Dp = 40.dp, onClick: () -> Unit) {
    Box(
        Modifier
            .size(size)
            .pane(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = tint, modifier = Modifier.size(size / 2)) }
}

/** The surface settings and messages sit on. */
@Composable
fun Modifier.panel(): Modifier = pane(PovaShape.card)

/**
 * One choice out of a few, in the dock's track. All parts are equally wide, or, with [byWords], as wide as their word
 * with the same space on both sides of each.
 */
@Composable
fun <T> SegmentTrack(options: List<T>, selected: T, label: (T) -> String, modifier: Modifier = Modifier, textSize: androidx.compose.ui.unit.TextUnit = PovaTextSize.body, byWords: Boolean = false, onSelect: (T) -> Unit) {
    val track = modifier
        .fillMaxWidth()
        .clip(CircleShape)
        .background(Color.Black.copy(alpha = 0.34f))
        .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
        .padding(PovaSpace.hair)
    if (!byWords) Row(track, Arrangement.spacedBy(PovaSpace.hair)) {
        options.forEach { Segment(label(it), it == selected, textSize, Modifier.weight(1f)) { onSelect(it) } }
    } else androidx.compose.foundation.layout.BoxWithConstraints(track) {
        val measurer = androidx.compose.ui.text.rememberTextMeasurer()
        val style = androidx.compose.material3.LocalTextStyle.current
        val density = androidx.compose.ui.platform.LocalDensity.current
        val words = options.map { com.pova.ui.data.Lang.t(label(it)) }
        val room = with(density) { constraints.maxWidth - PovaSpace.hair.toPx() * (options.size - 1) }
        val least = with(density) { 8.dp.toPx() }
        // Measured in the bold of the chosen part, so that nothing moves when the choice does.
        val (size, widths) = androidx.compose.runtime.remember(words, room, textSize, style, density) {
            fun wide(size: Float) = words.map { measurer.measure(it, style.copy(fontSize = size.sp, fontWeight = FontWeight.Bold), softWrap = false, maxLines = 1).size.width.toFloat() }
            // Long words in other languages or large letters: smaller until each has some air.
            var size = textSize.value
            var found = wide(size)
            while (size > 9f && room - found.sum() < least * 2 * words.size) { size -= 0.5f; found = wide(size) }
            size to found
        }
        val air = (room - widths.sum()) / options.size
        Row(horizontalArrangement = Arrangement.spacedBy(PovaSpace.hair)) {
            options.forEachIndexed { i, it -> Segment(label(it), it == selected, size.sp, Modifier.weight((widths[i] + air).coerceAtLeast(1f))) { onSelect(it) } }
        }
    }
}

@Composable
private fun Segment(word: String, active: Boolean, textSize: androidx.compose.ui.unit.TextUnit, modifier: Modifier, onSelect: () -> Unit) {
    val c = LocalPovaColors.current
    Box(
        modifier
            .clip(CircleShape)
            .then(if (active) Modifier.accentFill() else Modifier)
            .selectable(active, role = Role.Tab, onClick = onSelect)
            .padding(vertical = PovaSpace.snug),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            word, color = if (active) c.onAccent else Color.White.copy(alpha = 0.86f),
            fontSize = textSize, maxLines = 1, softWrap = false,
            fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
        )
    }
}

/** The colours of every text box. The box itself is [pane]. */
@Composable
fun fieldColors(): androidx.compose.material3.TextFieldColors {
    val c = LocalPovaColors.current
    val none = Color.Transparent
    return androidx.compose.material3.OutlinedTextFieldDefaults.colors(
        focusedBorderColor = c.accent.copy(alpha = 0.70f), unfocusedBorderColor = none, disabledBorderColor = none,
        focusedContainerColor = none, unfocusedContainerColor = none, disabledContainerColor = none,
        focusedTextColor = Color.White, unfocusedTextColor = Color.White, disabledTextColor = Color.White.copy(alpha = 0.62f),
        cursorColor = c.accent,
        focusedPlaceholderColor = Color.White.copy(alpha = 0.45f), unfocusedPlaceholderColor = Color.White.copy(alpha = 0.45f),
    )
}

/** A button with words on it: glossy for the main thing to do, glass for the rest. */
@Composable
fun PovaButton(text: String, modifier: Modifier = Modifier, main: Boolean = true, onClick: () -> Unit) {
    val c = LocalPovaColors.current
    androidx.compose.foundation.layout.Box(
        modifier.clip(CircleShape).then(if (main) Modifier.accentFill() else Modifier.pane(CircleShape))
            .clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (main) c.onAccent else Color.White, fontSize = PovaTextSize.body, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}
