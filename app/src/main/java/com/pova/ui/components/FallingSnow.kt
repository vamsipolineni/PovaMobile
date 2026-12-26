package com.pova.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.pova.ui.theme.LocalPovaColors
import kotlin.coroutines.coroutineContext
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.delay

private const val FLAKES = 34
/** How long it snows, and how much of that is the end, when it gets less. */
private const val LASTS = 10f
private const val ENDS = 2f
private const val STOPS = 0.2f
private const val PAUSE_NS = 60_000_000_000L

/** One fall of snow. [bottom] is where the flakes are gone, in pixels. */
@Stable
internal class Snowfall {
    var seconds by mutableFloatStateOf(0f)
    var strength by mutableFloatStateOf(0f)
    var bottom by mutableFloatStateOf(0f)
    var isFalling by mutableStateOf(false)
    var endedAt: Long? = null
}

/**
 * A few flakes over the big picture, for ten seconds after Home opens and until somebody scrolls. It lies above the page and
 * apart from it, so that nothing below is drawn again for it. [canFall] is whether Home is seen, with nothing over it.
 */
@Composable
internal fun FallingSnow(canFall: Boolean, list: LazyListState, snow: Snowfall = remember { Snowfall() }) {
    // Light effects are for phones that are weak, hot or saving battery. Televisions are weaker still.
    val wanted = canFall && LocalChristmas.current.isOn && !LocalPovaColors.current.light && !LocalIsTv.current
    LaunchedEffect(wanted) {
        // Somebody who switched animations off on the phone does not want this one.
        if (!wanted || coroutineContext[MotionDurationScale]?.scaleFactor == 0f) return@LaunchedEffect
        // First the page has to be there and at rest.
        delay(1_200)
        val hero = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "home-hero" }
        val now = withFrameNanos { it }
        if (hero == null || list.isScrollInProgress || list.firstVisibleItemIndex > 0 || snow.endedAt?.let { now - it < PAUSE_NS } == true) return@LaunchedEffect
        snow.bottom = (hero.offset + hero.size) * 0.85f
        snow.seconds = 0f
        snow.strength = 1f
        snow.isFalling = true
        var last = now
        try {
            while (snow.strength > 0f && snow.seconds < LASTS) withFrameNanos {
                val passed = ((it - last) / 1e9f).coerceIn(0f, 0.05f)
                last = it
                snow.seconds += passed
                snow.strength = if (list.isScrollInProgress || snow.strength < 1f && snow.seconds < LASTS - ENDS) snow.strength - passed / STOPS
                else minOf(snow.strength, (LASTS - snow.seconds) / ENDS)
            }
        } finally {
            snow.isFalling = false
            snow.endedAt = last
        }
    }
    if (snow.isFalling) FallingFlakes(snow)
}

@Composable
internal fun FallingFlakes(snow: Snowfall) {
    val flakes = remember { Flakes() }
    Spacer(Modifier.fillMaxSize().graphicsLayer {}.drawBehind { with(flakes) { paint(snow.seconds, snow.strength, snow.bottom) } })
}

/** Where each flake begins, how fast it is and how it sways. Nothing is made anew while they fall. */
private class Flakes {
    private val chance = java.util.Random(4)
    private fun some() = FloatArray(FLAKES) { chance.nextFloat() }
    private val across = some()
    private val above = some()
    private val nearness = some()
    private val sway = some()

    fun DrawScope.paint(seconds: Float, strength: Float, bottom: Float) {
        if (bottom <= 0f || strength <= 0f) return
        val one = 1.dp.toPx()
        for (i in 0 until FLAKES) {
            val near = nearness[i] * nearness[i]
            // They come in from above, one after the other. Near ones are larger and faster.
            var y = -bottom * above[i] + (75f + 65f * near) * one * seconds
            if (y > bottom) y %= bottom
            if (y < -5f * one) continue
            val x = across[i] * size.width + (4f + 7f * sway[i]) * one * sin(seconds * (0.8f + 0.6f * sway[i]) + 2 * PI.toFloat() * above[i])
            val left = ((bottom - y) / (bottom * 0.3f)).coerceIn(0f, 1f)
            drawCircle(Color.White, (1.1f + 2.3f * near) * one, Offset(x, y), alpha = (0.47f + 0.43f * nearness[i]) * left * strength.coerceIn(0f, 1f))
        }
    }
}
