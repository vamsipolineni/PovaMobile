package com.pova.ui.theme

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pova.ui.model.CardCorners

/** Distances used across screens. */
object PovaSpace {
    val micro = 2.dp
    val hair = 4.dp
    val tight = 6.dp
    val small = 8.dp
    val snug = 10.dp
    val medium = 12.dp
    val roomy = 14.dp
    val large = 18.dp
    /** Left and right page margin. */
    val page = 20.dp
    /** Room below the last row for the floating dock. */
    val dock = 140.dp
}

object PovaShape {
    val tag = RoundedCornerShape(6.dp)
    val small = RoundedCornerShape(10.dp)
    /** Fields, rows and buttons that are not pills. */
    val control = RoundedCornerShape(14.dp)
    val card = RoundedCornerShape(20.dp)
}

/** How round posters and large cards are, as chosen in Settings → Layout. */
val LocalCardCorners = staticCompositionLocalOf { CardCorners.SHARP }

object CardCorner {
    val poster: Dp @Composable @ReadOnlyComposable get() = LocalCardCorners.current.posterDp.dp
    val large: Dp @Composable @ReadOnlyComposable get() = LocalCardCorners.current.largeDp.dp
    /** A poster with a frame around it. */
    val framed: Dp @Composable @ReadOnlyComposable get() = LocalCardCorners.current.framedDp.dp
}

/** Text sizes. Headings use MaterialTheme.typography, which also sets the font. */
object PovaTextSize {
    val caption = 10.sp
    val label = 11.sp
    val small = 12.sp
    val body = 13.sp
    val strong = 14.sp
    val title = 15.sp
    val large = 17.sp
    val heading = 20.sp
}

/** Screens move along depth: opening comes forward, closing falls back. */
object PovaMotion {
    val ease = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

    private fun depth(enterMs: Int, exitMs: Int, from: Float, to: Float): ContentTransform =
        (fadeIn(tween(enterMs, easing = ease)) + scaleIn(tween(enterMs + 20, easing = ease), initialScale = from)) togetherWith
            (fadeOut(tween(exitMs, easing = ease)) + scaleOut(tween(exitMs + 50, easing = ease), targetScale = to))

    /** With light effects pages only fade, and quickly. */
    fun plain(): ContentTransform = fadeIn(tween(130)) togetherWith fadeOut(tween(90))

    fun open() = depth(300, 200, from = 0.93f, to = 1.06f)
    fun close() = depth(280, 200, from = 1.06f, to = 0.93f)
    /** For a page that grows out of its poster: the page itself only fades. */
    fun behindPoster(): ContentTransform = fadeIn(tween(260, delayMillis = 60)) togetherWith fadeOut(tween(200))

    fun switchTab() = depth(260, 180, from = 0.95f, to = 1.04f)
}

/** Tablets and phones on their side. */
val isWide: Boolean
    @Composable @ReadOnlyComposable get() = LocalConfiguration.current.screenWidthDp >= 600

/** The side margin that keeps a column no wider than [content], centred. Phones keep the usual page margin. */
@Composable
@ReadOnlyComposable
fun pageMargin(content: Dp = 680.dp): Dp = maxOf(PovaSpace.page, (LocalConfiguration.current.screenWidthDp.dp - content) / 2)
