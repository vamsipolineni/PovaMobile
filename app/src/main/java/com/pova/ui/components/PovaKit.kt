package com.pova.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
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
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.LocalTextStyle
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

/** One entry of an [ActionRow]. */
class PageAction(val icon: ImageVector, val label: String, val active: Boolean = false, val onClick: () -> Unit)

/** What to do with a title, as round glass buttons with their names below. */
@Composable
fun ActionRow(actions: List<PageAction>, modifier: Modifier = Modifier) {
    val c = LocalPovaColors.current
    val style = LocalTextStyle.current.copy(fontSize = PovaTextSize.label)
    val measurer = rememberTextMeasurer()
    val words = actions.map { com.pova.ui.data.Lang.t(it.label) }
    val density = LocalDensity.current
    BoxWithConstraints(modifier.fillMaxWidth()) {
        // With large letters the longest name would be cut off: then all names become a little smaller.
        val fits = remember(words, maxWidth, density, style) {
            val room = with(density) { (maxWidth / actions.size.coerceAtLeast(1) - 4.dp).toPx() }
            val longest = words.maxOfOrNull { measurer.measure(it, style, maxLines = 1).size.width } ?: 0
            if (longest > room) (room / longest * 0.98f).coerceAtLeast(0.6f) else 1f
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.Top) {
            actions.forEach { action ->
                Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(48.dp).clip(CircleShape)
                            .then(if (action.active) Modifier.accentFill() else Modifier.background(Color.White.copy(alpha = 0.13f)).border(1.dp, cardRim, CircleShape))
                            .clickable(onClickLabel = action.label, onClick = action.onClick),
                        contentAlignment = Alignment.Center,
                    ) { Icon(action.icon, action.label, tint = if (action.active) c.onAccent else Color.White, modifier = Modifier.size(21.dp)) }
                    Text(action.label, color = Color.White.copy(alpha = 0.80f), fontSize = PovaTextSize.label * fits, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun sheen(details: Boolean = false): SkeletonPhase {
    val phase = if (LocalPovaColors.current.light) remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    else rememberInfiniteTransition(label = "sheen").animateFloat(0f, 1f, infiniteRepeatable(tween(1_300, easing = LinearEasing)), label = "sheen")
    return remember(phase, details) { SkeletonPhase(phase, if (details) 0.16f else 0.07f) }
}

private class SkeletonPhase(val progress: State<Float>, val opacity: Float)

/** A quiet placeholder with a passing light. The light is read while drawing, so nothing recomposes. */
@Composable
private fun Modifier.skeleton(phase: SkeletonPhase): Modifier = drawBehind {
    val x = (phase.progress.value * 2.4f - 0.7f) * size.width
    drawRect(Color.White.copy(alpha = phase.opacity))
    drawRect(
        Brush.horizontalGradient(
            listOf(Color.Transparent, Color.White.copy(alpha = phase.opacity), Color.Transparent),
            startX = x - size.width * 0.35f, endX = x + size.width * 0.35f,
        ),
    )
}

/** Home while the first titles load: a hero card and two rows, in the sizes the real ones use. */
@Composable
fun HomeSkeleton(posterWidth: Dp, posterHeight: Dp, showHero: Boolean, full: Boolean = false) {
    val phase = sheen()
    Column(verticalArrangement = Arrangement.spacedBy(PovaSpace.large)) {
        // A full-screen picture has no edges to show: only the name, the facts and the button.
        if (showHero && full) Column(
            Modifier.padding(horizontal = 20.dp).fillMaxWidth().height(440.dp),
            Arrangement.spacedBy(14.dp, Alignment.Bottom), Alignment.CenterHorizontally,
        ) {
            Box(Modifier.width(230.dp).height(36.dp).clip(CircleShape).skeleton(phase))
            LineSkeleton(phase, Modifier.width(170.dp))
            Box(Modifier.fillMaxWidth().height(46.dp).clip(CircleShape).skeleton(phase))
        } else if (showHero) {
            Box(
                Modifier.padding(horizontal = 44.dp).fillMaxWidth().height(400.dp)
                    .clip(RoundedCornerShape(25.dp)).skeleton(phase),
            )
        }
        repeat(2) { PosterRowSkeleton(posterWidth, posterHeight, phase) }
    }
}

@Composable
private fun PosterRowSkeleton(posterWidth: Dp, posterHeight: Dp, phase: SkeletonPhase) {
    Column(Modifier.padding(start = PovaSpace.page), verticalArrangement = Arrangement.spacedBy(PovaSpace.medium)) {
        Box(Modifier.width(150.dp).height(20.dp).clip(CircleShape).skeleton(phase))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // The last one runs past the edge, like the real row.
            repeat(4) { Box(Modifier.width(posterWidth).height(posterHeight).clip(RoundedCornerShape(com.pova.ui.theme.CardCorner.poster)).skeleton(phase)) }
        }
    }
}

/** Similar titles on their way. */
@Composable
fun PostersSkeleton(margin: Dp, perRow: Int = 3) {
    val phase = sheen()
    Row(Modifier.padding(horizontal = margin).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PovaSpace.medium)) {
        repeat(perRow) { Box(Modifier.weight(1f).aspectRatio(2f / 3f).clip(RoundedCornerShape(com.pova.ui.theme.CardCorner.poster)).skeleton(phase)) }
    }
}

/** A bar where a line of text will be. */
@Composable
private fun LineSkeleton(phase: SkeletonPhase, modifier: Modifier, height: Dp = 13.dp) = Box(modifier.height(height).clip(CircleShape).skeleton(phase))

/** Year, kind and length of a title while they are on their way. */
@Composable
fun FactsSkeleton() {
    val phase = sheen(details = true)
    // As high as the line that follows, so that the buttons below stay where they are.
    Box(Modifier.height(21.dp), Alignment.Center) { LineSkeleton(phase, Modifier.width(190.dp), 16.dp) }
}

/** The story of a title. */
@Composable
fun StorySkeleton() {
    val phase = sheen(details = true)
    val words = com.pova.ui.data.Lang.t("Loading details…")
    Column(Modifier.fillMaxWidth().semantics { contentDescription = words }.padding(vertical = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
        listOf(1f, 0.94f, 0.58f).forEach { LineSkeleton(phase, Modifier.fillMaxWidth(it)) }
    }
}

/** A row of faces, as large as those of the cast. */
@Composable
fun CastSkeleton(margin: Dp) {
    val phase = sheen(details = true)
    // The last ones run past the edge, like the real row.
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState(), enabled = false).padding(start = margin), Arrangement.spacedBy(PovaSpace.medium)) {
        repeat(8) {
            Column(Modifier.width(80.dp), Arrangement.spacedBy(PovaSpace.small), Alignment.CenterHorizontally) {
                Box(Modifier.size(68.dp).clip(CircleShape).skeleton(phase))
                LineSkeleton(phase, Modifier.width(56.dp), 10.dp)
            }
        }
    }
}

/** Seasons and the first episodes. */
@Composable
fun EpisodesSkeleton(margin: Dp) {
    val phase = sheen(details = true)
    Column(Modifier.fillMaxWidth().padding(start = margin, end = margin, top = PovaSpace.large), Arrangement.spacedBy(PovaSpace.roomy)) {
        Row(horizontalArrangement = Arrangement.spacedBy(PovaSpace.small)) { repeat(3) { LineSkeleton(phase, Modifier.width(88.dp), 34.dp) } }
        repeat(3) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(PovaSpace.medium), Alignment.CenterVertically) {
                Box(Modifier.width(112.dp).height(66.dp).clip(RoundedCornerShape(14.dp)).skeleton(phase))
                Column(Modifier.weight(1f), Arrangement.spacedBy(PovaSpace.small)) {
                    LineSkeleton(phase, Modifier.fillMaxWidth(0.8f))
                    LineSkeleton(phase, Modifier.fillMaxWidth(0.4f), 10.dp)
                }
            }
        }
    }
}

/** Rows of the table with details that are still to come. */
@Composable
fun DetailRowsSkeleton(rows: Int) {
    val phase = sheen(details = true)
    repeat(rows) { n ->
        Row(Modifier.fillMaxWidth().padding(vertical = 15.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            LineSkeleton(phase, Modifier.width(if (n % 2 == 0) 72.dp else 96.dp))
            LineSkeleton(phase, Modifier.width(if (n % 2 == 0) 132.dp else 92.dp))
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
 * with the same space on both sides of each. With [onPass] a finger can slide along it as along the dock: the choice follows
 * the finger, [onPass] is called at every part it comes to, and only letting go chooses.
 */
@Composable
fun <T> SegmentTrack(options: List<T>, selected: T, label: (T) -> String, modifier: Modifier = Modifier, textSize: androidx.compose.ui.unit.TextUnit = PovaTextSize.body, byWords: Boolean = false, onPass: (() -> Unit)? = null, onSelect: (T) -> Unit) {
    val track = modifier
        .fillMaxWidth()
        .clip(CircleShape)
        .background(Color.Black.copy(alpha = 0.34f))
        .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
        .padding(PovaSpace.hair)
    if (!byWords) Box(track) { GlidingParts(options, selected, label, textSize, options.map { 1f }, onSelect) } else androidx.compose.foundation.layout.BoxWithConstraints(track) {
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
        if (onPass != null) {
            SlidingTrack(options, selected, label, size.sp, widths.map { (it + air).coerceAtLeast(1f) }, onPass, onSelect)
            return@BoxWithConstraints
        }
        GlidingParts(options, selected, label, size.sp, widths.map { (it + air).coerceAtLeast(1f) }, onSelect)
    }
}

/** Parts to tap, over one pill that glides to the chosen one. [shares] says how wide each is next to the others. */
@Composable
private fun <T> androidx.compose.foundation.layout.BoxScope.GlidingParts(
    options: List<T>, selected: T, label: (T) -> String, textSize: androidx.compose.ui.unit.TextUnit, shares: List<Float>, onSelect: (T) -> Unit,
) {
    val chosen = options.indexOf(selected)
    val at = animateFloatAsState(chosen.coerceAtLeast(0).toFloat(), spring(dampingRatio = 0.82f, stiffness = 380f), label = "chosen part")
    // The place is read only while placing, so nothing is built anew for a step of the way.
    if (chosen >= 0) Box(
        Modifier.matchParentSize().layout { measurable, limits ->
            val gap = PovaSpace.hair.toPx()
            val room = limits.maxWidth - gap * (shares.size - 1)
            val wide = shares.map { it / shares.sum() * room }
            val starts = wide.runningFold(0f) { x, one -> x + one + gap }
            val place = at.value.coerceIn(0f, shares.lastIndex.toFloat())
            val from = place.toInt()
            val to = (from + 1).coerceAtMost(shares.lastIndex)
            fun between(values: List<Float>) = values[from] + (values[to] - values[from]) * (place - from)
            val width = Math.round(between(wide)).coerceAtLeast(0)
            val pill = measurable.measure(limits.copy(minWidth = width, maxWidth = width))
            layout(limits.maxWidth, pill.height) { pill.place(Math.round(between(starts)), 0) }
        }.clip(CircleShape).accentFill(),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(PovaSpace.hair)) {
        options.forEachIndexed { i, it -> Segment(label(it), i == chosen, textSize, Modifier.weight(shares[i])) { onSelect(it) } }
    }
}

/** The parts of a track with one pill that glides between them. */
@Composable
private fun <T> androidx.compose.foundation.layout.BoxScope.SlidingTrack(
    options: List<T>, selected: T, label: (T) -> String, textSize: androidx.compose.ui.unit.TextUnit, widths: List<Float>, onPass: () -> Unit, onSelect: (T) -> Unit,
) {
    val gap = with(androidx.compose.ui.platform.LocalDensity.current) { PovaSpace.hair.toPx() }
    val starts = remember(widths, gap) { widths.runningFold(0f) { at, wide -> at + wide + gap } }
    // While a finger slides along, the part below it. The page opens when it lets go.
    var held by remember { androidx.compose.runtime.mutableStateOf<Int?>(null) }
    val chosen = options.indexOf(selected).coerceAtLeast(0)
    val shown = (held ?: chosen).coerceIn(options.indices)
    val glide = spring<Float>(dampingRatio = 0.78f, stiffness = 340f)
    val x = animateFloatAsState(starts[shown], glide, label = "track_x")
    val wide = animateFloatAsState(widths[shown], glide, label = "track_w")
    val grown = animateFloatAsState(if (held != null) 1f else 0f, spring(dampingRatio = 0.7f, stiffness = 420f), label = "track_held")
    val now by rememberUpdatedState(chosen)
    val passed by rememberUpdatedState(onPass)
    val choose by rememberUpdatedState(onSelect)
    // The moving values are read only while placing and drawing, so no part is built anew for a step of the way.
    Box(
        Modifier.matchParentSize().layout { measurable, limits ->
            val pill = measurable.measure(limits.copy(minWidth = wide.value.toInt().coerceAtLeast(0), maxWidth = wide.value.toInt().coerceAtLeast(0)))
            layout(limits.maxWidth, pill.height) { pill.place(x.value.toInt(), 0) }
        }.graphicsLayer { scaleX = 1f + 0.03f * grown.value; scaleY = 1f + 0.06f * grown.value }.clip(CircleShape).accentFill(),
    )
    Row(
        Modifier.pointerInput(options, starts) {
            val slack = 44.dp.toPx()
            detectDragGestures(
                onDragCancel = { held = null },
                onDragEnd = { val part = held; held = null; if (part != null && part != now) choose(options[part]) },
            ) { change, _ ->
                change.consume()
                val at = change.position
                // Off the track means never mind.
                val part = if (at.y < -slack || at.y > this.size.height + slack) null else (options.lastIndex downTo 0).firstOrNull { at.x >= starts[it] } ?: 0
                if (part != null && part != (held ?: now)) passed()
                held = part
            }
        },
        Arrangement.spacedBy(PovaSpace.hair),
    ) {
        options.forEachIndexed { i, it -> Segment(label(it), i == shown, textSize, Modifier.weight(widths[i])) { onSelect(it) } }
    }
}

@Composable
private fun Segment(word: String, active: Boolean, textSize: androidx.compose.ui.unit.TextUnit, modifier: Modifier, onSelect: () -> Unit) {
    val c = LocalPovaColors.current
    Box(
        modifier
            .clip(CircleShape)
            .selectable(active, role = Role.Tab, onClick = onSelect)
            .padding(vertical = PovaSpace.snug),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            word, color = androidx.compose.animation.animateColorAsState(if (active) c.onAccent else Color.White.copy(alpha = 0.86f), androidx.compose.animation.core.tween(180), label = "part word").value,
            fontSize = textSize, maxLines = 1, softWrap = false,
            fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
        )
    }
}

/** The frame around a chosen picture: it closes in and lets go softly. Reads its steps only while placing and drawing. */
@Composable
fun Modifier.chosenFrame(chosen: Boolean, corner: androidx.compose.ui.unit.Dp): Modifier {
    val accent = LocalPovaColors.current.accent
    val on = animateFloatAsState(if (chosen) 1f else 0f, androidx.compose.animation.core.tween(com.pova.ui.theme.PovaMotion.CHOICE_MS, easing = com.pova.ui.theme.PovaMotion.ease), label = "chosen frame")
    return drawWithContent {
        drawContent()
        val line = 2.5.dp.toPx()
        if (on.value > 0f) drawRoundRect(
            accent, androidx.compose.ui.geometry.Offset(line / 2, line / 2), androidx.compose.ui.geometry.Size(size.width - line, size.height - line),
            androidx.compose.ui.geometry.CornerRadius(corner.toPx() - line / 2), androidx.compose.ui.graphics.drawscope.Stroke(line), on.value,
        )
    }.layout { measurable, limits ->
        val air = Math.round(4.dp.toPx() * on.value)
        val inside = measurable.measure(androidx.compose.ui.unit.Constraints(
            (limits.minWidth - 2 * air).coerceAtLeast(0), if (limits.hasBoundedWidth) (limits.maxWidth - 2 * air).coerceAtLeast(0) else limits.maxWidth,
            (limits.minHeight - 2 * air).coerceAtLeast(0), if (limits.hasBoundedHeight) (limits.maxHeight - 2 * air).coerceAtLeast(0) else limits.maxHeight,
        ))
        layout(inside.width + 2 * air, inside.height + 2 * air) { inside.place(air, air) }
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
