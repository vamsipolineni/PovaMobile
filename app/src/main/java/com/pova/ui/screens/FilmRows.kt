package com.pova.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pova.ui.components.Icon
import com.pova.ui.components.LocalIsTv
import com.pova.ui.components.ratingPill
import com.pova.ui.components.RealPosterImage
import com.pova.ui.components.Text
import com.pova.ui.components.cardRim
import com.pova.ui.components.pane
import com.pova.ui.components.posterIndication
import com.pova.ui.components.posterSpot
import com.pova.ui.components.rememberPosterSpot
import com.pova.ui.components.tvPoster
import com.pova.ui.data.eachOnce
import com.pova.ui.data.CatalogItem
import com.pova.ui.data.CatalogRow
import com.pova.ui.model.PosterSize
import com.pova.ui.model.PovaAppState
import com.pova.ui.model.RowStyle
import com.pova.ui.theme.CardCorner
import com.pova.ui.theme.PovaDisplayFont
import com.pova.ui.theme.PovaSpace
import com.pova.ui.theme.PovaTextSize
import com.pova.ui.theme.isWide
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import com.pova.ui.components.PosterSpot
import kotlin.math.abs

/** The name of a row, without the add-on it comes from unless the settings ask for it. */
internal fun CatalogRow.shownTitle(state: PovaAppState): String =
    title.substringAfterLast(" · ").trim().takeIf { state.cleanRowTitles && it.isNotEmpty() } ?: title

/** One row of films on Home, in the style chosen in the settings. */
@Composable
internal fun FilmRow(row: CatalogRow, accent: Color, state: PovaAppState) = Column(verticalArrangement = Arrangement.spacedBy(PovaSpace.snug)) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp), Arrangement.spacedBy(PovaSpace.small), Alignment.CenterVertically) {
        Text(
            row.shownTitle(state), Modifier.weight(1f), color = Color.White, fontSize = PovaTextSize.heading, lineHeight = 25.sp,
            letterSpacing = (-0.3).sp, fontFamily = PovaDisplayFont, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Box(
            Modifier.pane(CircleShape).clickable { state.categoryRow = row }.padding(horizontal = PovaSpace.snug, vertical = PovaSpace.tight),
            Alignment.Center,
        ) { Text("See all  ›", color = accent, fontSize = PovaTextSize.label, fontWeight = FontWeight.SemiBold) }
    }
    if (row.items.isEmpty()) return@Column
    when (state.rowStyle) {
        RowStyle.MIDDLE -> MiddleRow(row, state)
        RowStyle.NAMED -> CardRow(row, state) { item, saved, size, spot -> Poster(item, saved, state.showPosterMeta, Modifier.size(size).posterSpot(spot), CardCorner.poster) }
        RowStyle.FRAMED -> CardRow(row, state) { item, saved, size, spot -> FramedCard(item, saved, size, spot, state.showPosterMeta) }
    }
}

/** The size of a poster, for its shape and the chosen size. Tablets have room for a quarter more, a screen on its side has less height. */
@Composable
private fun posterSize(item: CatalogItem, state: PovaAppState): DpSize = posterSize(item, state, posterHeight(state))

/** The same for a whole row, so the row asks once and not each card. */
@Composable
private fun posterHeight(state: PovaAppState): Float {
    val screen = LocalConfiguration.current
    val size = state.posterSize
    val high = (size.heightDp * if (isWide) 1.25f else 1f).coerceAtMost(screen.screenHeightDp * 0.5f)
    if (size != PosterSize.COMPACT || state.rowStyle == RowStyle.MIDDLE) return high
    // Compact always has three whole posters next to each other, on narrow phones too. Where the middle one stands out it has them anyway.
    val third = (screen.screenWidthDp - PovaSpace.page.value * 2 - CardGap.value * 2) / 3
    return high.coerceAtMost(third / CARD * size.heightDp / size.widthDp)
}

/** The size of the posters a row will have, for what stands there while it loads. */
@Composable
internal fun rowPosterSize(state: PovaAppState): DpSize {
    val high = posterHeight(state) * CARD
    return DpSize((high * state.posterSize.widthDp / state.posterSize.heightDp).dp, high.dp)
}

/** Cards next to each other are larger than the neighbours in the row where the middle one stands out. */
private const val CARD = 1.14f
private val CardGap = 13.dp

private fun posterSize(item: CatalogItem, state: PovaAppState, high: Float): DpSize {
    return when (item.posterShape) {
        "landscape" -> DpSize((high * 1.38f).dp, (high * 0.78f).dp)
        "square" -> DpSize((high * 0.82f).dp, (high * 0.82f).dp)
        else -> DpSize((high * state.posterSize.widthDp / state.posterSize.heightDp).dp, high.dp)
    }
}

private val CatalogItem.rowPicture get() = if (posterShape == "landscape") backgroundUrl ?: posterUrl else posterUrl ?: backgroundUrl

@Composable
private fun Poster(item: CatalogItem, saved: Boolean, rating: Boolean, modifier: Modifier, corner: Dp, shade: () -> Float = { 0f }) {
    val shape = remember(corner) { RoundedCornerShape(corner) }
    val card = modifier.clip(shape).border(1.dp, cardRim, shape)
    Box(if (rating) card.ratingPill(item) else card) {
        RealPosterImage(item.rowPicture, item.title, Modifier.fillMaxSize().drawWithContent { drawContent(); drawRect(Color.Black, alpha = shade()) }, nameMatters = true)
        if (saved) Box(
            Modifier.align(Alignment.TopStart).padding(6.dp).size(22.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.70f)), Alignment.Center,
        ) { Icon(Icons.Rounded.Check, "Saved", Modifier.size(13.dp), tint = Color.White) }
    }
}

/** Cards next to each other. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CardRow(row: CatalogRow, state: PovaAppState, card: @Composable (CatalogItem, Boolean, DpSize, PosterSpot) -> Unit) {
    val items = remember(row.items) { row.items.eachOnce() }
    val high = posterHeight(state)
    val indication = posterIndication()
    LazyRow(
    contentPadding = PaddingValues(horizontal = PovaSpace.page),
    horizontalArrangement = Arrangement.spacedBy(CardGap),
) {
    items(items, key = { "${row.key}:${it.type}:${it.id}" }) { item ->
        val spot = rememberPosterSpot()
        Box(
            Modifier.tvPoster({ row.key + ":" + item.type + item.id }) { state.posterPopupItem = item }.combinedClickable(
                interactionSource = null, indication = indication,
                onClick = { state.openDetails(item, spot, item.rowPicture) }, onLongClick = { state.posterPopupItem = item },
            ),
        ) { card(item, state.isSaved(item), posterSize(item, state, high).let { DpSize(it.width * CARD, it.height * CARD) }, spot) }
    }
}
}

/** A frame in the main colour of the picture. */
@Composable
private fun FramedCard(item: CatalogItem, saved: Boolean, size: DpSize, spot: PosterSpot, rating: Boolean) {
    val shape = RoundedCornerShape(CardCorner.poster)
    val colour = pictureColour(item.rowPicture)
    Box(
        Modifier.width(size.width).clip(shape).drawBehind {
            val frame = lerp(colour.value, Color(0xFF101A14), 0.42f)
            drawRect(Brush.verticalGradient(listOf(frame, lerp(frame, Color.Black, 0.45f))))
        }.border(1.dp, cardRim, shape).padding(7.dp),
    ) { Poster(item, saved, rating, Modifier.fillMaxWidth().height(size.height - 14.dp).posterSpot(spot), CardCorner.framed) }
}

/** A remote moves the row so that the chosen poster stands in the middle, as far as the row goes. */
@OptIn(ExperimentalFoundationApi::class)
private val toTheMiddle = object : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float) = offset - (containerSize - size) / 2
}

/** How small the neighbours are, next to the one in the middle. */
private const val ASIDE = 0.76f

/** The poster in the middle is large and bright, and its neighbours step back. It follows the finger and settles on a poster. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MiddleRow(row: CatalogRow, state: PovaAppState) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val isTv = LocalIsTv.current
    val items = remember(row.items) { row.items.eachOnce() }
    val size = posterSize(row.items.first(), state).let { DpSize(it.width * 1.06f, it.height * 1.06f) }
    // The neighbours stand close together, and the one in the middle pushes them aside.
    val step = size.width * ASIDE + 8.dp
    val push = with(LocalDensity.current) { (size.width * (1f - ASIDE) / 2).toPx() }
    val start = if (items.size > 2) 1 else 0
    val indication = posterIndication()
    val list = rememberLazyListState(if (isTv) 0 else start)
    var chosen by rememberSaveable { mutableIntStateOf(0) }
    val edge = if (isTv) PovaSpace.page + (size.width - step) / 2 else ((maxWidth - step) / 2).coerceAtLeast(0.dp)
    CompositionLocalProvider(LocalBringIntoViewSpec provides if (isTv) toTheMiddle else LocalBringIntoViewSpec.current) {
        LazyRow(
            state = list, contentPadding = PaddingValues(horizontal = edge),
            flingBehavior = rememberSnapFlingBehavior(list, SnapPosition.Center),
        ) {
            itemsIndexed(items, key = { _, it -> "${row.key}:${it.type}:${it.id}" }) { index, item ->
                val spot = rememberPosterSpot()
                val picked by animateFloatAsState((index - chosen).coerceIn(-1, 1).toFloat(), tween(260), label = "picked")
                // 0 in the middle, 1 from one step to the right, -1 to the left. Read while drawing, so sliding does not rebuild the row.
                val away = {
                    val layout = list.layoutInfo
                    val here = layout.visibleItemsInfo.firstOrNull { it.index == index }
                    when {
                        isTv -> picked
                        here == null -> (index - list.firstVisibleItemIndex).coerceIn(-1, 1).toFloat()
                        else -> ((here.offset + here.size / 2f - (layout.viewportStartOffset + layout.viewportEndOffset) / 2f) / here.size).coerceIn(-1f, 1f)
                    }
                }
                Column(Modifier.width(step), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.requiredWidth(size.width).height(size.height)
                            .graphicsLayer {
                                val side = away()
                                scaleX = 1f - (1f - ASIDE) * abs(side)
                                scaleY = scaleX
                                translationX = push * side
                            }
                            .onFocusChanged { if (it.isFocused) chosen = index }
                            .tvPoster({ row.key + ":" + item.type + item.id }) { state.posterPopupItem = item }
                            .combinedClickable(
                                interactionSource = null, indication = indication,
                                onClick = { state.openDetails(item, spot, item.rowPicture) }, onLongClick = { state.posterPopupItem = item },
                            ),
                    ) {
                        Poster(item, state.isSaved(item), state.showPosterMeta, Modifier.fillMaxSize().posterSpot(spot), CardCorner.poster) { 0.5f * abs(away()) }
                    }
                }
            }
        }
    }
}
