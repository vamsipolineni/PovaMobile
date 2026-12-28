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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.pova.ui.theme.LocalPovaColors
import kotlin.coroutines.coroutineContext
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.delay

private const val FLAKES = 64
/** Of these, the last ones: crystals, and the blurred ones close by. */
private const val CRYSTALS = 12
private const val CLOSE = 5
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
 * Snow over the big picture, for ten seconds after Home opens and until somebody scrolls. It lies above the page and
 * apart from it, so that nothing below is drawn again for it. [canFall] is whether Home is seen, with nothing over it.
 */
@Composable
internal fun FallingSnow(canFall: Boolean, list: LazyListState, snow: Snowfall = remember { Snowfall() }) {
    // Light effects are for phones that are weak, hot or saving battery.
    val wanted = canFall && LocalChristmas.current.isOn && !LocalPovaColors.current.light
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
    val density = LocalDensity.current
    val flakes = remember(density) { Flakes(density) }
    Spacer(Modifier.fillMaxSize().graphicsLayer {}.drawBehind { with(flakes) { paint(snow.seconds, snow.strength, snow.bottom) } })
}

/** Snow in three depths: soft specks far away, crystals that turn, and a few large blurred ones close by. Nothing is made anew while they fall. */
private class Flakes(density: Density) {
    private val chance = java.util.Random(4)
    private fun some() = FloatArray(FLAKES) { chance.nextFloat() }
    private val across = some()
    private val above = some()
    private val nearness = some()
    private val sway = some()
    private val speck = density.picture(SPECK, SPECK) {
        drawCircle(Brush.radialGradient(0f to Color.White, 0.45f to Color.White.copy(alpha = 0.92f), 1f to Color.Transparent))
    }
    private val blur = density.picture(BLUR, BLUR) {
        drawCircle(Brush.radialGradient(0f to Color.White.copy(alpha = 0.85f), 0.5f to Color.White.copy(alpha = 0.55f), 1f to Color.Transparent))
    }
    private val crystals = List(2) { kind -> density.picture(CRYSTAL, CRYSTAL) { crystal(kind) } }

    /** Six arms with twigs. Drawn large, so it stays sharp when it is made smaller. */
    private fun DrawScope.crystal(kind: Int) {
        drawCircle(Brush.radialGradient(0f to Color.White.copy(alpha = 0.30f), 1f to Color.Transparent))
        val arm = size.width * 0.42f
        val wide = size.width * 0.045f
        for (n in 0 until 6) rotate(n * 60f) {
            fun line(from: Offset, to: Offset) = drawLine(Color.White, center + from, center + to, wide, StrokeCap.Round)
            line(Offset.Zero, Offset(0f, -arm))
            for ((at, long) in if (kind == 0) listOf(0.50f to 0.26f, 0.76f to 0.18f) else listOf(0.62f to 0.34f)) for (side in intArrayOf(-1, 1))
                line(Offset(0f, -arm * at), Offset(side * arm * long * 0.87f, -arm * (at + long * 0.5f)))
        }
    }

    fun DrawScope.paint(seconds: Float, strength: Float, bottom: Float) {
        if (bottom <= 0f || strength <= 0f) return
        val one = 1.dp.toPx()
        val round = 2 * PI.toFloat()
        // One wind for all. What is near is moved more, and that is what makes it deep.
        val wind = 16f * sin(seconds * 0.55f) + 6f * sin(seconds * 1.3f + 1f)
        for (i in 0 until FLAKES) {
            val isClose = i >= FLAKES - CLOSE
            val isCrystal = !isClose && i >= FLAKES - CLOSE - CRYSTALS
            val near = when { isClose -> 1.5f; isCrystal -> 0.45f + 0.45f * nearness[i]; else -> 0.7f * nearness[i] * nearness[i] }
            val across = across[i] * 1.1f - 0.05f
            // They come in from above, one after the other. Near ones are larger and faster.
            var y = -bottom * above[i] + (62f + 62f * near) * one * seconds
            if (y > bottom) y %= bottom
            if (y < -20f * one) continue
            val turn = seconds * (0.7f + 0.7f * sway[i]) + round * above[i]
            val x = across * size.width + (wind * (0.25f + near) + (5f + 9f * sway[i]) * sin(turn)) * one
            val left = ((bottom - y) / (bottom * 0.3f)).coerceIn(0f, 1f) * strength.coerceIn(0f, 1f)
            val picture = when { isClose -> blur; isCrystal -> crystals[i % 2]; else -> speck }
            val wide = when { isClose -> 13f + 9f * nearness[i]; isCrystal -> 9f + 7f * nearness[i]; else -> 2.6f + 6f * near } * one
            val seen = when { isClose -> 0.34f; isCrystal -> 0.88f; else -> 0.45f + 0.5f * nearness[i] } * left
            withTransform({
                translate(x, y)
                if (isCrystal) rotate((if (sway[i] > 0.5f) 26f else -26f) * seconds + 360f * above[i], Offset.Zero)
                scale(wide / picture.width, wide / picture.height, Offset.Zero)
            }) { drawImage(picture, Offset(-picture.width / 2f, -picture.height / 2f), alpha = seen) }
        }
    }

    private companion object { const val SPECK = 32f; const val BLUR = 64f; const val CRYSTAL = 72f }
}
