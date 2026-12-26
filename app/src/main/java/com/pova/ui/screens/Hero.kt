package com.pova.ui.screens

import com.pova.ui.components.christmasSnow
import androidx.compose.foundation.layout.wrapContentHeight
import com.pova.ui.components.takesLong
import com.pova.ui.components.GonePictures
import android.text.format.DateFormat
import android.view.KeyEvent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Text as NameText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.pova.ui.components.FactLine
import com.pova.ui.components.Icon
import com.pova.ui.components.LocalIsTv
import com.pova.ui.components.SerifName
import com.pova.ui.components.Text
import com.pova.ui.components.accentFill
import com.pova.ui.components.cardIndication
import com.pova.ui.components.cardRim
import com.pova.ui.components.facts
import com.pova.ui.components.pane
import com.pova.ui.data.CatalogItem
import com.pova.ui.model.HeroStyle
import com.pova.ui.model.PovaAppState
import com.pova.ui.theme.LocalPovaColors
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.layout.onSizeChanged
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.Date
import kotlin.math.abs
import kotlin.math.floor

private val glide = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private val settle = spring<Float>(dampingRatio = 0.94f, stiffness = 210f)
private val heroCorner = 26.dp
private val smallHeroCorner = 22.dp
private val heroShape = RoundedCornerShape(heroCorner)
private val smallHeroShape = RoundedCornerShape(smallHeroCorner)

/** The large film cards at the top of Home. [onBusy] holds the timer: a finger or the remote is at work. */
@Composable
internal fun Hero(state: PovaAppState, ambient: Color, busy: (Boolean) -> Unit) {
    if (state.heroItems.isEmpty()) return
    val onBusy = { held: Boolean -> state.catalog.heroHeld = held; busy(held) }
    DisposableEffect(state.heroStyle, state.heroItems.size) { onDispose { onBusy(false) } }
    when (state.heroStyle) {
        HeroStyle.WIDE -> WideHero(state, ambient, onBusy)
        HeroStyle.THREE -> ThreeHero(state, ambient, onBusy)
        HeroStyle.TOP_DECK -> TopDeckHero(state, ambient, onBusy)
    }
}

/** How tall a wide card is: low on a phone held upright, most of the page on a television or a phone on its side. */
@Composable
private fun wideHeight(): Dp {
    val screen = LocalConfiguration.current
    val most = screen.screenHeightDp * if (screen.screenWidthDp > screen.screenHeightDp) 0.62f else 0.5f
    val least = 200f * LocalDensity.current.fontScale.coerceIn(1f, 1.4f)
    return ((screen.screenWidthDp - 32) * 0.603f).coerceAtMost(most).coerceAtLeast(least).dp
}

/** One wide card. The next film is drawn over it from the side, like a curtain. */
@Composable
private fun WideHero(state: PovaAppState, ambient: Color, onBusy: (Boolean) -> Unit) {
    val n = state.heroItems.size
    val scope = rememberCoroutineScope()
    val isTv = LocalIsTv.current
    // Films are pages on an endless strip, so that the first one can also come after the last.
    var page by remember(n) { mutableIntStateOf(state.heroIndex.coerceIn(0, n - 1)) }
    val place = remember(n) { mutableFloatStateOf(page.toFloat()) }
    // Where the strip last stood still. The films on both sides are made ready then, not while it moves.
    var stood by remember(n) { mutableIntStateOf(page) }
    val under by remember(n) { derivedStateOf { floor(place.floatValue).toInt() } }
    // Only one movement at a time, or two of them pull at the card.
    val moving = remember(n) { arrayOfNulls<Job>(1) }
    fun glideTo(target: Int, speed: Float, how: AnimationSpec<Float>) {
        page = target
        moving[0]?.cancel()
        moving[0] = scope.launch {
            animate(place.floatValue, target.toFloat(), speed, how) { now, _ -> place.floatValue = now }
            stood = target
            // Dots, backdrop and colours follow once the card rests. In the middle of the movement they would make it jerk.
            state.heroIndex = target.mod(n)
        }
    }
    LaunchedEffect(state.heroIndex, n) {
        val ahead = (state.heroIndex - page).mod(n)
        if (ahead != 0) glideTo(page + if (ahead <= n / 2) ahead else ahead - n, 0f, tween(560, easing = glide))
    }
    var onCard by remember { mutableStateOf(false) }
    var wide by remember { mutableIntStateOf(1) }
    BoxWithConstraints(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(wideHeight()).clip(heroShape).christmasSnow(heroCorner).border(1.dp, cardRim, heroShape)
            .onSizeChanged { wide = it.width.coerceAtLeast(1) }
            .draggable(
                rememberDraggableState { by -> place.floatValue = (place.floatValue - by / wide).coerceIn(page - 1f, page + 1f) },
                Orientation.Horizontal, enabled = n > 1,
                onDragStarted = { onBusy(true); moving[0]?.cancel() },
                onDragStopped = { velocity ->
                    onBusy(false)
                    val speed = -velocity / wide
                    // A short quick flick turns too, not only a long pull.
                    val way = place.floatValue - page + speed * 0.14f
                    val target = page + if (way > 0.22f) 1 else if (way < -0.22f) -1 else 0
                    glideTo(target, speed.coerceIn(-6f, 6f), settle)
                },
            )
            // While the remote is on one of the buttons, the film stays.
            .onFocusChanged { onCard = it.isFocused; if (isTv) onBusy(it.hasFocus && !it.isFocused) }
            .turnsWithRemote(state, n) { onCard }
            .clickable(null, cardIndication(26.dp)) { state.heroItems.getOrNull(page.mod(n))?.let { state.openDetails(it) } },
    ) {
        val big = maxWidth >= 560.dp
        val ready = if (n == 1) listOf(page) else (listOf(stood - 1, stood, stood + 1) + under + (under + 1)).distinct().sorted()
        for (k in ready) key(k) {
            val item = state.heroItems[k.mod(n)]
            Box(
                Modifier.fillMaxSize().zIndex((k - page).toFloat()).graphicsLayer {
                    val away = k - place.floatValue
                    // The one above moves with the finger, the one below gives way a little. Those that wait are out of reach.
                    translationX = if (away <= -1f) -2f * size.width else away * size.width * if (away > 0f) 1f else 0.16f
                }.drawWithContent {
                    val away = place.floatValue - k
                    if (abs(away) < 1f) {
                        drawContent()
                        if (away > 0f) drawRect(Color.Black, alpha = away * 0.55f)
                    }
                }.then(if (k == page) Modifier else Modifier.clearAndSetSemantics {}),
            ) {
                HeroArtwork(item, ambient, BiasAlignment(0f, -0.35f))
                val foot = lerp(Color.Black, ambient, 0.10f)
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.horizontalGradient(0f to foot.copy(alpha = 0.82f), 0.34f to foot.copy(alpha = 0.58f), 0.62f to foot.copy(alpha = 0.22f), 0.84f to Color.Transparent),
                    ),
                )
                // The name and buttons belong to the card and move with it.
                Column(
                    Modifier.align(Alignment.BottomStart).padding(if (big) 26.dp else 17.dp).then(if (big) Modifier.widthIn(max = 380.dp) else Modifier.fillMaxWidth(0.72f)),
                    verticalArrangement = Arrangement.spacedBy(if (big) 8.dp else 6.dp),
                ) {
                    HeroWords(state, item, ambient, if (big) 38.sp else 25.sp, if (big) 76.dp else 50.dp, story = big)
                    HeroButtons(state, item, Modifier.padding(top = 5.dp))
                }
            }
        }
    }
}

/** What stands where in the hero with three cards: first the large one, then the two small ones, then those that wait. */
internal fun threeOrder(from: Int, count: Int): List<Int> = List(count) { (from + it) % count }

/** One large card and the two films after it. The first small card grows into the large place. */
@Composable
private fun ThreeHero(state: PovaAppState, ambient: Color, onBusy: (Boolean) -> Unit) {
    val n = state.heroItems.size
    val isTv = LocalIsTv.current
    val scope = rememberCoroutineScope()
    val screen = LocalConfiguration.current
    val beside = screen.screenWidthDp > screen.screenHeightDp
    val height = if (beside) wideHeight() else {
        val scale = (screen.screenWidthDp / 390f).coerceIn(0.80f, 1.17f)
        (446f * scale).coerceAtMost((screen.screenHeightDp * 0.63f).coerceAtLeast(335f)).dp
    }
    var order by remember(n) { mutableStateOf(threeOrder(state.heroIndex, n)) }
    LaunchedEffect(state.heroIndex, n) { if (order.firstOrNull() != state.heroIndex) order = threeOrder(state.heroIndex, n) }
    val pull = remember { Animatable(0f) }
    val far = with(LocalDensity.current) { 56.dp.toPx() }
    // On a television the remote stays on the large card when another film moves into it.
    val large = remember(n) { List(n) { FocusRequester() } }
    var remoteOnLarge by remember { mutableStateOf(false) }
    LaunchedEffect(order) { if (isTv && remoteOnLarge) runCatching { large[order[0]].requestFocus() } }

    BoxWithConstraints(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(height)) {
        val w = maxWidth.value; val h = maxHeight.value; val gap = 12f
        // x, y, width and height of the three places.
        val places = when {
            n == 1 -> listOf(listOf(0f, 0f, w, h))
            beside -> {
                val first = (w - gap) * 0.66f; val rest = w - gap - first; val half = (h - gap) / 2
                if (n == 2) listOf(listOf(0f, 0f, first, h), listOf(first + gap, 0f, rest, h))
                else listOf(listOf(0f, 0f, first, h), listOf(first + gap, 0f, rest, half), listOf(first + gap, half + gap, rest, half))
            }
            else -> {
                val top = (h - gap) * 0.655f; val rest = h - gap - top; val half = (w - gap) / 2
                if (n == 2) listOf(listOf(0f, 0f, w, top), listOf(0f, top + gap, w, rest))
                else listOf(listOf(0f, 0f, w, top), listOf(0f, top + gap, half, rest), listOf(half + gap, top + gap, half, rest))
            }
        }
        state.heroItems.forEachIndexed { i, item ->
            val spot = order.indexOf(i)
            val shown = spot in places.indices
            // Only the next one and the one before wait ready. Each of the others would hold a large picture for nothing.
            if (shown || spot == places.size || spot == n - 1) key(item.type, item.id) {
                // The film before waits behind the large card, all others behind the last small one.
                val to = places[if (shown) spot else if (spot == n - 1) 0 else places.lastIndex]
                val move = tween<Float>(520, easing = glide)
                val x by animateFloatAsState(to[0], move, label = "x"); val y by animateFloatAsState(to[1], move, label = "y")
                val wide by animateFloatAsState(to[2], move, label = "w"); val tall by animateFloatAsState(to[3], move, label = "h")
                val seen = animateFloatAsState(if (shown) 1f else 0f, move, label = "seen")
                val isLarge = spot == 0
                val arrived by remember { derivedStateOf { seen.value >= 1f } }
                Box(
                    // One that comes back to the large place appears under the card that makes room for it.
                    Modifier.zIndex(if (!shown) 0f else if (isLarge && !arrived) 5f else 10f - spot)
                        .layout { measurable, _ ->
                            val card = measurable.measure(Constraints.fixed(wide.dp.roundToPx(), tall.dp.roundToPx()))
                            layout(card.width, card.height) { card.place(x.dp.roundToPx(), y.dp.roundToPx()) }
                        }
                        .graphicsLayer {
                            alpha = seen.value
                            if (isLarge) translationX = pull.value * 0.4f
                        }
                        .clip(if (isLarge) heroShape else smallHeroShape).christmasSnow(if (isLarge) heroCorner else smallHeroCorner).border(1.dp, cardRim, if (isLarge) heroShape else smallHeroShape)
                        .then(
                            when {
                                !shown -> Modifier.clearAndSetSemantics {}
                                isLarge -> Modifier
                                    .then(
                                        if (n < 2) Modifier else Modifier.pointerInput(n) {
                                            detectHorizontalDragGestures(
                                                onDragStart = { onBusy(true) },
                                                onDragCancel = { onBusy(false); scope.launch { pull.animateTo(0f, settle) } },
                                                onDragEnd = {
                                                    onBusy(false)
                                                    if (abs(pull.value) >= far) state.heroIndex = (state.heroIndex + if (pull.value < 0f) 1 else -1).mod(n)
                                                    scope.launch { pull.animateTo(0f, settle) }
                                                },
                                            ) { change, by -> change.consume(); scope.launch { pull.snapTo(pull.value + by) } }
                                        },
                                    )
                                    .focusRequester(large[i])
                                    .onFocusChanged { if (isTv) { remoteOnLarge = it.isFocused; onBusy(it.hasFocus && !it.isFocused) } }
                                    .clickable(null, cardIndication(26.dp)) { state.openDetails(item) }
                                // A small card changes places with the large one.
                                else -> Modifier.focusRequester(large[i]).clickable(null, cardIndication(22.dp), onClickLabel = "Show larger") {
                                    order = order.toMutableList().also { it[0] = i; it[spot] = order[0] }
                                    state.heroIndex = i
                                }
                            },
                        ),
                ) {
                    HeroArtwork(item, ambient, BiasAlignment(0f, -0.35f))
                    HeroShade(ambient)
                    if (isLarge) Column(
                        Modifier.align(Alignment.BottomStart).padding(if (beside) 22.dp else 16.dp).then(if (beside) Modifier.widthIn(max = 380.dp) else Modifier.fillMaxWidth()),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        HeroWords(state, item, ambient, if (beside) 32.sp else 27.sp, 58.dp, story = false)
                        HeroButtons(state, item, Modifier.padding(top = 5.dp))
                    } else if (shown) {
                        SerifName(item.title, Modifier.align(Alignment.BottomStart).padding(horizontal = 14.dp, vertical = 12.dp), size = 16.sp)
                        // A remote opens the large card; a finger can start this film right away.
                        if (!isTv) Box(
                            Modifier.align(Alignment.TopEnd).padding(5.dp).size(44.dp).clip(CircleShape).clickable { play(state, item) },
                            Alignment.Center,
                        ) {
                            Box(Modifier.size(34.dp).pane(CircleShape), Alignment.Center) { Icon(Icons.Rounded.PlayArrow, "Play", Modifier.size(19.dp), tint = Color.White) }
                        }
                    }
                }
            }
        }
    }
}

/** A stack of tall cards: the next ones look out above the first. */
@Composable
private fun TopDeckHero(state: PovaAppState, ambient: Color, onBusy: (Boolean) -> Unit) {
    val n = state.heroItems.size
    val config = LocalConfiguration.current
    val scale = (config.screenWidthDp / 390f).coerceIn(.80f, 1.17f)
    val deckH = (448f * scale).coerceAtMost((config.screenHeightDp * .63f).coerceAtLeast(335f)).dp
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val dragOffset = remember { Animatable(0f) }
    val far = with(density) { 78.dp.toPx() }
    val step = with(density) { -16.dp.toPx() }

    // How far the finger went: below zero is up, to the next film. Read only while drawing, or every card is composed again for each step.
    fun pulled() = (dragOffset.value / far).coerceIn(-1.25f, 1.25f)
    val resting by remember { derivedStateOf { abs(dragOffset.value) < 6f } }

    Box(
        Modifier.fillMaxWidth().height(deckH).padding(horizontal = 16.dp).then(
            if (n < 2) Modifier else Modifier.pointerInput(n) {
                detectVerticalDragGestures(
                    onDragStart = { onBusy(true); scope.launch { dragOffset.stop() } },
                    onDragCancel = { onBusy(false); scope.launch { dragOffset.animateTo(0f, settle) } },
                    onDragEnd = {
                        onBusy(false)
                        val current = dragOffset.value
                        if (abs(current) >= far * 0.42f) {
                            state.heroIndex = (state.heroIndex + if (current < 0f) 1 else -1).mod(n)
                            scope.launch { dragOffset.snapTo(0f) }
                        } else scope.launch { dragOffset.animateTo(0f, settle) }
                    },
                ) { change, by ->
                    change.consume()
                    val target = (dragOffset.value + by).coerceIn(-far * 2.2f, far * 2.2f)
                    scope.launch { dragOffset.snapTo(target) }
                }
            },
        ),
    ) {
        state.heroItems.forEachIndexed { i, item ->
            val rel = (i - state.heroIndex + n) % n
            val isPrev = rel == n - 1
            // The others cannot be seen, and each of them would hold a large picture.
            if (rel <= 3 || isPrev) key(item.type, item.id) {
                val baseScale = when { rel == 0 -> 1f; rel == 1 -> 0.93f; rel == 2 -> 0.86f; isPrev -> 1.02f; else -> 0.84f }
                val baseY = when { rel == 0 -> 0f; rel == 1 -> step; rel == 2 -> step * 1.85f; isPrev -> -far * 1.5f; else -> step * 2.2f }
                val baseAlpha = when (rel) { 0 -> 1f; 1 -> 0.90f; 2 -> 0.65f; else -> 0f }
                val z by remember(rel, isPrev) {
                    derivedStateOf {
                        val pulled = pulled()
                        when {
                            isPrev && pulled > 0.05f -> 40f
                            rel == 1 && pulled < -0.45f -> 35f
                            rel == 0 -> 30f
                            rel == 1 -> 20f
                            rel == 2 -> 10f
                            else -> 5f
                        }
                    }
                }
                val move = tween<Float>(420, easing = glide)
                val animScale = animateFloatAsState(baseScale, move, label = "hs")
                val animY = animateFloatAsState(baseY, move, label = "hty")
                val animAlpha = animateFloatAsState(baseAlpha, move, label = "ha")
                Box(
                    Modifier.fillMaxSize().zIndex(z)
                        .graphicsLayer {
                            val pulled = pulled()
                            val amount = abs(pulled).coerceIn(0f, 1f)
                            val shiftY = when {
                                rel == 0 && pulled < 0f -> dragOffset.value * 0.95f
                                rel == 0 && pulled > 0f -> amount * step
                                rel == 1 && pulled < 0f -> -amount * step
                                rel == 2 && pulled < 0f -> -amount * step * 0.85f
                                isPrev && pulled > 0f -> amount * far * 1.5f
                                else -> 0f
                            }
                            val scaleBy = when {
                                rel == 0 -> -amount * 0.06f
                                (rel == 1 || rel == 2) && pulled < 0f -> amount * 0.07f
                                isPrev && pulled > 0f -> -amount * 0.02f
                                else -> 0f
                            }
                            val alphaBy = when {
                                rel == 0 -> if (pulled < 0f) -amount * 0.35f else -amount * 0.18f
                                rel == 1 && pulled < 0f -> amount * 0.10f
                                isPrev && pulled > 0f -> amount
                                else -> 0f
                            }
                            val size = (animScale.value + scaleBy).coerceIn(0.7f, 1.05f)
                            scaleX = size
                            scaleY = size
                            translationY = animY.value + shiftY
                            alpha = (animAlpha.value + alphaBy).coerceIn(0f, 1f)
                            transformOrigin = TransformOrigin(0.5f, 0f)
                        }
                        .clip(heroShape).christmasSnow(heroCorner).border(1.dp, cardRim, heroShape)
                        // Only the card in front may be touched: an unseen one lies over the profile picture.
                        .then(
                            if (rel != 0) Modifier.clearAndSetSemantics {}
                            else Modifier.turnsWithRemote(state, n) { true }.clickable(null, cardIndication(26.dp), enabled = resting) { state.openDetails(item) },
                        ),
                ) {
                    HeroArtwork(item, ambient, Alignment.TopCenter)
                    HeroShade(ambient)
                    if (rel == 0) Column(
                        Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HeroWords(state, item, ambient, 29.sp, 68.dp, story = false, centred = true)
                        HeroButtons(state, item)
                    }
                }
            }
        }
    }
}

/** With a remote, right and left turn the films; from the first one, left leads out to the menu. */
private fun Modifier.turnsWithRemote(state: PovaAppState, n: Int, active: () -> Boolean) = onKeyEvent { event ->
    val turn = when (event.nativeKeyEvent.keyCode) {
        KeyEvent.KEYCODE_DPAD_RIGHT -> 1
        KeyEvent.KEYCODE_DPAD_LEFT -> -1
        else -> 0
    }
    val next = state.heroIndex + turn
    (turn != 0 && active() && next in 0 until n).also { moves ->
        if (moves && event.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) state.heroIndex = next
    }
}

@Composable
private fun HeroArtwork(item: CatalogItem, ambient: Color, alignment: Alignment) {
    val context = LocalContext.current
    val backdrops = remember(item.id, item.imdbKey, item.backgroundUrl, item.posterUrl) {
        (item.heroArt("background") + listOfNotNull(item.posterUrl?.takeIf { it.isNotBlank() })).distinct()
    }
    var artIndex by remember(item.id, backdrops) { mutableIntStateOf(GonePictures.next(backdrops)) }
    val backdrop = backdrops.getOrNull(artIndex) ?: item.posterUrl
    AsyncImage(
        model = remember(backdrop) { ImageRequest.Builder(context).data(backdrop).crossfade(260).build() },
        contentDescription = item.title,
        contentScale = ContentScale.Crop,
        alignment = alignment,
        modifier = Modifier.fillMaxSize().background(lerp(Color.Black, ambient, .18f)),
        onError = { GonePictures.note(backdrop, it.result.throwable); if (artIndex < backdrops.lastIndex) artIndex = GonePictures.next(backdrops, artIndex + 1) },
    )
}

/** Eased, so the picture melts away instead of meeting a dark band. */
@Composable
private fun HeroShade(ambient: Color) {
    val foot = lerp(Color.Black, ambient, 0.13f)
    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(
                0.44f to Color.Transparent,
                0.58f to foot.copy(alpha = 0.22f),
                0.70f to foot.copy(alpha = 0.58f),
                0.82f to foot.copy(alpha = 0.84f),
                1f to foot.copy(alpha = 0.96f),
            ),
        ),
    )
}

private fun PovaAppState.started(item: CatalogItem) = continueWatching.firstOrNull {
    it.type == item.type && it.id == item.id && it.positionMs > 0 && it.durationMs > it.positionMs
}

private val CatalogItem.isShow get() = type.equals("series", ignoreCase = true)

private fun canResume(item: CatalogItem, started: CatalogItem?) = started != null && (!item.isShow || !started.lastEpisodeId.isNullOrBlank())

/** Goes on with a started film, or shows the sources of a new one. Of a new series, the episodes. */
private fun play(state: PovaAppState, item: CatalogItem) {
    val started = state.started(item)
    state.openDetails(item)
    if (started != null && canResume(item, started)) state.openStreamPicker(started, started.lastEpisodeId ?: item.id, started.lastEpisodeLabel ?: item.title)
    else if (!item.isShow) state.openStreamPicker(item, item.id, item.title)
}

/** The logo or the name, the facts, and how much is left of a started film. */
@Composable
private fun HeroWords(state: PovaAppState, item: CatalogItem, accent: Color, size: TextUnit, logoHeight: Dp, story: Boolean, centred: Boolean = false) {
    val started = state.started(item)
    val logos = state.catalog.logosOf(item)
    var logoIndex by remember(item.id, logos) { mutableIntStateOf(GonePictures.next(logos)) }
    var loaded by remember(item.id) { mutableStateOf<String?>(null) }
    val logo = logos.getOrNull(logoIndex)
    val name = @Composable { place: Modifier -> SerifName(item.title, place, size = size, lines = if (started != null && !centred) 1 else 2, align = if (centred) TextAlign.Center else null) }
    if (logo != null) Box(
        Modifier.fillMaxWidth(if (centred) .78f else .9f).height(if (started == null) logoHeight else logoHeight * 0.7f), if (centred) Alignment.Center else Alignment.CenterStart,
    ) {
        // The name stands in for a logo that takes its time.
        if (loaded != logo && takesLong(logo)) name(Modifier.wrapContentHeight(unbounded = true))
        AsyncImage(
            model = logo, contentDescription = item.title, contentScale = ContentScale.Fit,
            alignment = if (centred) Alignment.Center else Alignment.CenterStart,
            onSuccess = { loaded = logo },
            onError = { GonePictures.note(logo, it.result.throwable); logoIndex = GonePictures.next(logos, logoIndex + 1) },
            modifier = Modifier.fillMaxSize(),
        )
    } else name(Modifier)

    val imdb = (item.imdbKey?.takeIf { it.isNotBlank() } ?: item.id).takeIf { it.matches(Regex("tt[0-9]+")) }
    val wantsMdb = state.mdblistMasterEnabled && state.mdblistApiKey.isNotBlank() && state.mdblistImdbEnabled
    var ratings by remember(imdb, state.mdblistApiKey, item.isSeries) { mutableStateOf<com.pova.ui.data.MdbListRatings?>(null) }
    LaunchedEffect(imdb, state.mdblistApiKey, item.isSeries, wantsMdb) {
        ratings = if (imdb != null && wantsMdb) com.pova.ui.data.MdbList(state.mdblistApiKey).ratings(imdb, item.isSeries) else null
    }
    val score = item.rating.trim().toFloatOrNull()?.takeIf { it > 0 && it <= 10 }
    val rating = ratings?.imdb?.takeIf { wantsMdb && it.isNotBlank() } ?: score?.toString()
    FactLine(item.facts(), rating?.let { "★ $it" }.takeIf { state.showHeroRating }, size = 13.sp, centred = centred)
    if (started != null) {
        val end = System.currentTimeMillis() + (started.durationMs - started.positionMs).coerceAtLeast(0L)
        Text(started.timeLeftLabel + " · Ends " + DateFormat.getTimeFormat(LocalContext.current).format(Date(end)), color = Color.White, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        RippleProgress(started.progress, accent, item.id)
    } else if (story && item.description.isNotBlank()) {
        NameText(item.description, color = Color.White.copy(alpha = 0.86f), fontSize = 13.5.sp, lineHeight = 19.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun HeroButtons(state: PovaAppState, item: CatalogItem, modifier: Modifier = Modifier) {
    val c = LocalPovaColors.current
    val started = state.started(item)
    val label = if (canResume(item, started)) "Resume" else if (item.isShow) "Episodes" else "Play"
    val saved = state.isSaved(item)
    val shape = if (state.pillButtons) CircleShape else RoundedCornerShape(15.dp)
    val round = Modifier.size(46.dp).pane(shape)
    val fontScale = LocalDensity.current.fontScale
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        BoxWithConstraints(Modifier.weight(1f).height(46.dp).clip(shape).accentFill().clickable { play(state, item) }, Alignment.Center) {
            val room = maxWidth.value / fontScale
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (room >= 104 && label != "Episodes") Icon(Icons.Rounded.PlayArrow, null, Modifier.size(19.dp), tint = c.onAccent)
                Text(label, color = c.onAccent, fontWeight = FontWeight.Bold, fontSize = if (room < 95) 12.sp else 14.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Box(round.clickable { state.toggleSaved(item) }, Alignment.Center) {
            Icon(if (saved) Icons.Rounded.Check else Icons.Rounded.Add, if (saved) "Remove from Library" else "Add to Library", Modifier.size(22.dp), tint = Color.White)
        }
        Box(round.clickable { state.openDetails(item) }, Alignment.Center) {
            Icon(Icons.Outlined.Info, "View Details", Modifier.size(21.dp), tint = Color.White)
        }
    }
}
