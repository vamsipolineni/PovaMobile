package com.pova.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.pova.ui.theme.LocalPovaColors
import kotlin.math.roundToInt

/** The poster a title was opened from, so its page can grow out of it and shrink back into it. */
class PosterFlight {
    internal data class Origin(val titleKey: String, val art: String, val bounds: Rect)

    internal var origin by mutableStateOf<Origin?>(null)

    /** Whether the title's page is still at its top, where the artwork is. */
    var pageAtTop = true

    /** Off with light effects. */
    var enabled = true

    fun carries(titleKey: String) = origin?.titleKey == titleKey
}

/** Where a poster is on screen, kept without recomposing. */
class PosterSpot {
    internal var coordinates: LayoutCoordinates? = null
    internal val bounds: Rect? get() = coordinates?.takeIf { it.isAttached }?.boundsInRoot()?.takeIf { it.width > 8f && it.height > 8f }
}

@Composable
fun rememberPosterSpot() = remember { PosterSpot() }

fun Modifier.posterSpot(spot: PosterSpot): Modifier = onGloballyPositioned { spot.coordinates = it }

/** Call when a title opens. Without a visible poster the page opens the ordinary way. */
fun PosterFlight.takeOff(titleKey: String, art: String?, spot: PosterSpot?) {
    val bounds = spot?.bounds
    origin = if (!enabled || art.isNullOrBlank() || bounds == null) null else PosterFlight.Origin(titleKey, art, bounds)
    pageAtTop = true
}

/**
 * The poster on its way between its row and the page. [openKey] is the open title, or null.
 * It hands over to the page's own artwork by fading once it has arrived.
 */
@Composable
fun PosterFlightLayer(flight: PosterFlight, openKey: String?, pageArtHeight: androidx.compose.ui.unit.Dp) {
    val c = LocalPovaColors.current
    val density = LocalDensity.current
    val corner = com.pova.ui.theme.CardCorner.poster
    val travel = remember { Animatable(0f) }
    val presence = remember { Animatable(0f) }
    var shown by remember { mutableStateOf<PosterFlight.Origin?>(null) }
    LaunchedEffect(openKey) {
        val origin = flight.origin
        if (openKey != null && origin?.titleKey == openKey) {
            shown = origin
            travel.snapTo(0f)
            presence.snapTo(1f)
            travel.animateTo(1f, spring(dampingRatio = 0.92f, stiffness = 260f, visibilityThreshold = 0.002f))
            presence.animateTo(0f, tween(220))
            shown = null
        } else if (openKey == null && origin != null) {
            if (flight.pageAtTop) {
                shown = origin
                travel.snapTo(1f)
                presence.snapTo(1f)
                travel.animateTo(0f, spring(dampingRatio = 0.95f, stiffness = 320f, visibilityThreshold = 0.002f))
                presence.animateTo(0f, tween(90))
            }
            shown = null
            if (flight.origin === origin) flight.origin = null
        } else {
            shown = null
        }
    }
    val origin = shown ?: return
    Box(Modifier.fillMaxSize()) {
        var width by remember { mutableStateOf(0) }
        Box(Modifier.fillMaxWidth().height(pageArtHeight).onGloballyPositioned { width = it.size.width })
        if (width == 0) return@Box
        val page = Rect(0f, 0f, width.toFloat(), with(density) { pageArtHeight.toPx() })
        val t = travel.value
        val now = lerp(origin.bounds, page, t)
        with(density) {
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .offset { IntOffset(now.left.roundToInt(), now.top.roundToInt()) }
                    .requiredSize(now.width.toDp(), now.height.toDp())
                    .graphicsLayer { alpha = presence.value }
                    .clip(RoundedCornerShape((corner * (1f - t)).coerceAtLeast(0.dp))),
            ) {
                RealPosterImage(origin.art, "", Modifier.fillMaxSize(), Alignment.TopCenter)
                // Arrives with the same fade into the page as the page's own artwork.
                Box(
                    Modifier.fillMaxSize().graphicsLayer { alpha = t.coerceIn(0f, 1f) }.background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.45f), 0.22f to Color.Transparent,
                            0.50f to c.background.copy(alpha = 0.18f), 0.78f to c.background.copy(alpha = 0.72f), 1f to c.background,
                        ),
                    ),
                )
            }
        }
    }
}
