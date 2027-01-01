package com.pova.ui.components

import coil3.request.allowHardware
import coil3.request.transformations
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.draw.drawWithContent
import com.pova.ui.theme.PovaShape
import com.pova.ui.theme.PovaMotion
import com.pova.ui.theme.PovaSpace
import com.pova.ui.theme.PovaTextSize
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.pova.ui.model.MainTab
import com.pova.ui.theme.LocalPovaColors

private val emptyPoster = Brush.verticalGradient(listOf(Color(0xFF1F2328), Color(0xFF101215)))

@Composable
fun RealPosterImage(
    url: String?,
    fallbackTitle: String,
    modifier: Modifier = Modifier,
    alignment: Alignment = Alignment.Center,
    /** For a card that says the name nowhere else: also shown when the picture does not load. */
    nameMatters: Boolean = false,
    /** Only its colours, for what somebody should not see yet. */
    soft: Boolean = false,
    /** For when [url] is missing or gone. */
    spareUrl: String? = null,
) {
    if (soft && !url.isNullOrBlank()) {
        val context = androidx.compose.ui.platform.LocalContext.current
        val soft = rememberPictureTry(url)
        androidx.compose.runtime.key(soft.number) { AsyncImage(
            remember(url) { coil3.request.ImageRequest.Builder(context).data(url).size(SoftPicture.SIDE).allowHardware(false).transformations(SoftPicture).build() },
            null, modifier.background(emptyPoster), contentScale = ContentScale.Crop, alignment = alignment,
            onError = { soft.onError(it.result.throwable) },
        ) }
        return
    }
    val own = rememberPictureTry(url)
    val spare = rememberPictureTry(spareUrl)
    // The poster of the add-on first. The spare one only when there is none, or when it cannot be had.
    val useSpare = !spareUrl.isNullOrBlank() && spareUrl != url && !spare.gone && (url.isNullOrBlank() || own.gone || own.gaveUp)
    val now = if (useSpare) spareUrl else url
    val attempt = if (useSpare) spare else own
    val named = now.isNullOrBlank() || url.isNullOrBlank() || nameMatters && (own.everFailed || attempt.everFailed)
    if (!named) {
        androidx.compose.runtime.key(attempt.number) {
            AsyncImage(now, fallbackTitle, modifier.background(emptyPoster), contentScale = ContentScale.Crop, alignment = alignment, onSuccess = { attempt.onSuccess() }, onError = { attempt.onError(it.result.throwable) })
        }
        return
    }
    Box(modifier.background(emptyPoster), Alignment.Center) {
        // The name of a film, so it stays as it is.
        if (!attempt.arrived || now.isNullOrBlank()) androidx.compose.material3.Text(
            text = if (nameMatters) fallbackTitle else fallbackTitle.take(18),
            color = Color.White.copy(alpha = if (nameMatters) 0.80f else 0.45f),
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(8.dp),
        )
        if (!now.isNullOrBlank() && !attempt.failed) androidx.compose.runtime.key(now, attempt.number) {
            AsyncImage(now, fallbackTitle, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = alignment, onSuccess = { attempt.onSuccess() }, onError = { attempt.onError(it.result.throwable) })
        }
    }
}

@Composable
fun PovaSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalPovaColors.current
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 17.dp else 3.dp,
        animationSpec = tween(180),
        label = "switch_thumb",
    )
    Box(
        modifier = modifier
            .width(40.dp)
            .height(23.dp)
            .clip(CircleShape)
            .background(if (checked) c.accent else Color(0xFF2C3032))
            .then(if (checked) Modifier else Modifier.border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { onCheckedChange(!checked) },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset { androidx.compose.ui.unit.IntOffset(thumbOffset.roundToPx(), 0) }
                .size(17.dp)
                .clip(CircleShape)
                // On a pale accent, like that of Midnight, a white knob would not show.
                .background(if (checked && c.accent.luminance() > 0.5f) c.onAccent else Color.White),
        )
    }
}

@Composable
fun PovaBottomBar(
    activeTab: MainTab,
    showLabels: Boolean,
    onSelect: (MainTab) -> Unit,
    modifier: Modifier = Modifier,
    /** The finger, sliding along the dock, came to another tab. */
    onPass: () -> Unit = {},
    showLive: Boolean = false,
) {
    val c = LocalPovaColors.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    // While a finger slides along the dock, the tab below it. The page opens when it lets go.
    var held by remember { mutableStateOf<MainTab?>(null) }
    val shownTab = held ?: activeTab
    val grown by animateFloatAsState(if (held != null) 1f else 0f, spring(dampingRatio = 0.7f, stiffness = 420f), label = "dock_held")
    val passed by rememberUpdatedState(onPass)
    val chosen by rememberUpdatedState(onSelect)
    val shownNow by rememberUpdatedState(activeTab)
    val items = remember(showLive) {
        listOfNotNull(
            Triple(MainTab.HOME, Icons.Rounded.Home, Icons.Outlined.Home),
            Triple(MainTab.SEARCH, Icons.Rounded.Search, Icons.Outlined.Search),
            if (showLive) Triple(MainTab.LIVE, Icons.Rounded.LiveTv, Icons.Outlined.LiveTv) else null,
            Triple(MainTab.LIBRARY, Icons.Rounded.Bookmarks, Icons.Outlined.Bookmarks),
            Triple(MainTab.SETTINGS, Icons.Rounded.Tune, Icons.Outlined.Tune),
        )
    }
    val tabMetrics = remember { androidx.compose.runtime.mutableStateMapOf<MainTab, Pair<Float, Float>>() }
    val activeMetric = tabMetrics[shownTab]
    // The pill is simply there when the dock appears; it only slides between tabs.
    var settled by remember { mutableStateOf(false) }
    LaunchedEffect(activeMetric != null) { settled = activeMetric != null }
    val pillX by animateFloatAsState(
        targetValue = activeMetric?.first ?: 0f,
        animationSpec = if (settled) spring(dampingRatio = 0.78f, stiffness = 340f) else androidx.compose.animation.core.snap(),
        label = "liquid_pill_x",
    )
    val pillW by animateFloatAsState(
        targetValue = activeMetric?.second ?: 0f,
        animationSpec = if (settled) spring(dampingRatio = 0.78f, stiffness = 320f) else androidx.compose.animation.core.snap(),
        label = "liquid_pill_w",
    )
    // Subtle liquid stretch when sliding rapidly across tabs
    val travelDist = if (activeMetric != null) kotlin.math.abs(activeMetric.first - pillX) else 0f
    val stretchPx = (travelDist * 0.16f).coerceAtMost(with(density) { 26.dp.toPx() })
    val drawX = (pillX - stretchPx * 0.5f).coerceAtLeast(0f)
    val drawW = pillW + stretchPx
    val gloss = remember(c.accent) {
        Brush.verticalGradient(
            0f to androidx.compose.ui.graphics.lerp(c.accent, Color.White, 0.26f),
            0.5f to c.accent,
            1f to androidx.compose.ui.graphics.lerp(c.accent, Color.Black, 0.10f),
        )
    }
    val glossRim = remember { Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.10f))) }

    // Without names the dock is only as wide as its signs need, each still wide enough for a finger.
    val widest by androidx.compose.animation.core.animateDpAsState(
        if (showLabels) 460.dp else 16.dp + 56.dp * items.size, spring(dampingRatio = 0.85f, stiffness = 380f), label = "dock_width",
    )

    // Tinted glass with a glossy pill that slides between the tabs
    Box(
        modifier = modifier
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .widthIn(max = widest)
            .fillMaxWidth()
            .shadow(18.dp, CircleShape, ambientColor = Color.Black, spotColor = Color.Black)
            .glass(CircleShape)
            .padding(4.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(items) {
                    val slack = 44.dp.toPx()
                    detectDragGestures(
                        onDragCancel = { held = null },
                        onDragEnd = { val tab = held; held = null; if (tab != null && tab != shownNow) chosen(tab) },
                    ) { change, _ ->
                        change.consume()
                        val at = change.position
                        // Off the dock means never mind.
                        val tab = if (at.y < -slack || at.y > size.height + slack) null
                            else items[(at.x / size.width * items.size).toInt().coerceIn(0, items.lastIndex)].first
                        if (tab != null && tab != (held ?: shownNow)) passed()
                        held = tab
                    }
                }
                .padding(4.dp),
        ) {
            // Single continuous liquid indicator pill that glides smoothly between tabs
            if (pillW > 1f) {
                Box(
                    modifier = Modifier
                        .offset { androidx.compose.ui.unit.IntOffset(drawX.toInt(), 0) }
                        .width(with(density) { drawW.toDp() })
                        .height(46.dp)
                        .graphicsLayer { scaleX = 1f + 0.05f * grown; scaleY = 1f + 0.13f * grown }
                        .clip(CircleShape)
                        .background(gloss)
                        .border(1.dp, glossRim, CircleShape),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items.forEach { (tab, filled, outline) ->
                    val selected = tab == shownTab
                    val fillProgress by animateFloatAsState(
                        targetValue = if (selected) 1f else 0f,
                        animationSpec = tween(220, easing = FastOutSlowInEasing),
                        label = "dock_tint_${tab.name}",
                    )
                    val iconScale by animateFloatAsState(
                        targetValue = if (selected) 1.08f else 1f,
                        animationSpec = spring(dampingRatio = 0.68f, stiffness = 420f),
                        label = "dock_scale_${tab.name}",
                    )
                    val tint = androidx.compose.ui.graphics.lerp(
                        Color.White.copy(alpha = 0.92f),
                        c.onAccent,
                        fillProgress,
                    )
                    Row(
                        modifier = Modifier
                            .height(46.dp)
                            .onGloballyPositioned { coords ->
                                val pos = coords.positionInParent()
                                val x = pos.x
                                val w = coords.size.width.toFloat()
                                if (tabMetrics[tab] != Pair(x, w)) {
                                    tabMetrics[tab] = Pair(x, w)
                                }
                            }
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { onSelect(tab) }
                            .animateContentSize(
                                animationSpec = spring(dampingRatio = 0.80f, stiffness = 380f),
                            )
                            // With five tabs there is less room, and the name of the last one must still fit.
                            .padding(horizontal = if (items.size > 4) { if (selected) 13.dp else 10.dp } else if (selected) 18.dp else 15.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = if (selected) filled else outline,
                            contentDescription = tab.label,
                            tint = tint,
                            modifier = Modifier
                                .size(22.dp)
                                .graphicsLayer {
                                    scaleX = iconScale + if (selected) 0.1f * grown else 0f
                                    scaleY = scaleX
                                },
                        )
                        AnimatedVisibility(
                            visible = selected && showLabels,
                            enter = expandHorizontally(
                                animationSpec = tween(220, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)),
                            ) + fadeIn(tween(180)),
                            exit = shrinkHorizontally(
                                animationSpec = tween(160, easing = FastOutSlowInEasing),
                            ) + fadeOut(tween(100)),
                        ) {
                            Text(
                                text = tab.label,
                                color = tint,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                modifier = Modifier.padding(start = 7.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** A small button of the options card. [on] shows that it already applies, such as a saved title. */
class PopupAction(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector, val on: Boolean = false, val run: () -> Unit)

/** What a long press on a title offers: one main action, the others as small buttons, and removing at the end. */
@Composable
fun LongPressPopupContainer(
    title: String,
    line: String,
    imageUrl: String?,
    onDismiss: () -> Unit,
    main: Pair<String, () -> Unit>,
    actions: List<PopupAction>,
    progress: Float? = null,
    destructiveLabel: String? = null,
    onDestructive: (() -> Unit)? = null,
    score: String? = null,
    /** Of a picture that must not give anything away. */
    soft: Boolean = false,
    more: (@Composable () -> Unit)? = null,
) {
    val c = LocalPovaColors.current
    val slideEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    AnimatedVisibility(visible = shown, enter = fadeIn(tween(220, easing = slideEase)), exit = fadeOut(tween(170))) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.62f))
                // Not a place for a keyboard to stop: Back would only move onto it instead of closing.
                .focusProperties { canFocus = false }
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) {
            val shape = RoundedCornerShape(28.dp)
            Column(
                modifier = Modifier
                    .animateEnterExit(
                        enter = slideInVertically(tween(300, easing = slideEase)) { it / 8 } + scaleIn(tween(300, easing = slideEase), initialScale = 0.94f),
                        exit = scaleOut(tween(190, easing = slideEase), targetScale = 0.96f),
                    )
                    .padding(horizontal = 24.dp, vertical = 32.dp)
                    .widthIn(max = 380.dp).fillMaxWidth()
                    .glass(shape, dense = true)
                    // A tap between the buttons must not close the card.
                    .pointerInput(Unit) { detectTapGestures { } }
                    .verticalScroll(rememberScrollState()),
            ) {
                Box(Modifier.fillMaxWidth().height(184.dp)) {
                    // The picture fades into the card instead of ending in a line.
                    RealPosterImage(
                        imageUrl, title, soft = soft, modifier =
                        Modifier.fillMaxSize()
                            .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
                            .drawWithContent {
                                drawContent()
                                drawRect(
                                    Brush.verticalGradient(0.30f to Color.Black, 1f to Color.Transparent),
                                    blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                                )
                            },
                    )
                    Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        androidx.compose.material3.Text(
                            title, color = Color.White, fontSize = PovaTextSize.heading, fontFamily = com.pova.ui.theme.PovaDisplayFont,
                            fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                        if (line.isNotBlank() || score != null) FactLine(line, score)
                    }
                }
                Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    progress?.let {
                        Box(Modifier.padding(horizontal = 4.dp).fillMaxWidth().height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f))) {
                            Box(Modifier.fillMaxWidth(it.coerceIn(0f, 1f)).height(4.dp).background(c.accent))
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().height(50.dp).clip(CircleShape).accentFill().clickable { onDismiss(); main.second() },
                        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.PlayArrow, null, tint = c.onAccent, modifier = Modifier.size(22.dp))
                        Text(main.first, color = c.onAccent, fontSize = PovaTextSize.strong, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 6.dp))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        actions.forEach { action ->
                            Column(
                                Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).clickable { onDismiss(); action.run() }.padding(vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    Modifier.size(44.dp).clip(CircleShape).background(if (action.on) c.accent.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.10f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(action.icon, null, tint = if (action.on) c.accent else Color.White, modifier = Modifier.size(21.dp))
                                }
                                Text(action.label, color = Color.White.copy(alpha = 0.86f), fontSize = 11.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    more?.invoke()
                    if (destructiveLabel != null && onDestructive != null) {
                        Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.09f)))
                        Text(
                            destructiveLabel,
                            color = Color(0xFFFF8A8A), fontSize = PovaTextSize.body, fontWeight = FontWeight.SemiBold,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().clip(PovaShape.control).clickable { onDismiss(); onDestructive() }.padding(vertical = 10.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun OptPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val c = LocalPovaColors.current
    val chosen = androidx.compose.animation.core.animateFloatAsState(if (selected) 1f else 0f, tween(PovaMotion.CHOICE_MS, easing = PovaMotion.ease), label = "option")
    // Only while it changes both are drawn, one over the other.
    val step by remember { androidx.compose.runtime.derivedStateOf { if (chosen.value <= 0f) 0 else if (chosen.value >= 1f) 2 else 1 } }
    Box(
        modifier = Modifier
            .then(when (step) { 0 -> Modifier.pane(CircleShape); 2 -> Modifier.clip(CircleShape).accentFill(); else -> Modifier.pane(CircleShape).accentFill { chosen.value } })
            .clickable(onClick = onClick)
            .padding(horizontal = PovaSpace.roomy, vertical = PovaSpace.small),
    ) {
        Text(
            text = label,
            color = animateColorAsState(if (selected) c.onAccent else Color.White.copy(alpha = 0.8f), tween(PovaMotion.CHOICE_MS), label = "option word").value,
            fontSize = PovaTextSize.small,
            // The same for both: a word that grows would push the others aside.
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun EmptyMessageCard(
    title: String,
    message: String,
    iconText: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val c = LocalPovaColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .pane(PovaShape.card)
            .padding(horizontal = 24.dp, vertical = 34.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(PovaSpace.medium),
    ) {
        if (iconText.isNotBlank()) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(c.accent.copy(alpha = 0.14f))
                    .border(1.dp, c.accent.copy(alpha = 0.30f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(iconText, color = c.accent, fontSize = PovaTextSize.heading, fontWeight = FontWeight.Bold)
            }
        }
        Text(title, color = Color.White, fontSize = PovaTextSize.heading, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text(
            message,
            color = Color.White.copy(alpha = 0.72f),
            fontSize = PovaTextSize.body,
            lineHeight = 19.sp,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(PovaSpace.hair))
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .accentFill()
                    .clickable(onClick = onAction)
                    .padding(horizontal = 28.dp, vertical = PovaSpace.medium),
            ) {
                Text(actionLabel, color = c.onAccent, fontSize = PovaTextSize.body, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
