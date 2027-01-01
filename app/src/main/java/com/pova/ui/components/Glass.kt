package com.pova.ui.components

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.view.ViewTreeObserver
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.pova.ui.theme.LocalLiveAccent
import com.pova.ui.theme.LocalPovaColors
import com.pova.ui.theme.PovaLook
import com.pova.ui.theme.pageTones

/** The screen as glass sees it from above. */
class GlassBackdrop(internal val layer: GraphicsLayer) {
    internal var origin by mutableStateOf(Offset.Zero)
}

/** What glass bends. Null where nothing is captured: with glass off, on Android 11 and older, with light effects, or over video. */
val LocalGlassBackdrop = staticCompositionLocalOf<GlassBackdrop?> { null }

@Composable
fun rememberGlassBackdrop(): GlassBackdrop? {
    val c = LocalPovaColors.current
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || c.light || c.glass == null) return null
    val layer = rememberGraphicsLayer()
    return remember(layer) { GlassBackdrop(layer) }
}

/** Marks the content that lies behind the glass. The glass itself must not be inside it. */
fun Modifier.behindGlass(backdrop: GlassBackdrop?): Modifier = if (backdrop == null) this else
    onGloballyPositioned { backdrop.origin = it.positionInRoot() }.drawWithContent {
        backdrop.layer.record { this@drawWithContent.drawContent() }
        drawLayer(backdrop.layer)
    }

/**
 * pova's tinted glass: frosted, coloured by the theme, with light along the rim. The edge bends what is behind it
 * from Android 13, Android 12 only frosts, and older versions show a tinted translucent surface.
 * [dense] is for surfaces full of text. With glass switched off this is a plain solid surface.
 */
@Composable
fun Modifier.glass(shape: Shape, dense: Boolean = false): Modifier {
    val c = LocalPovaColors.current
    if (c.glass == null) {
        return clip(shape).background(if (dense) c.card else c.cardElevated).border(1.dp, Color.White.copy(alpha = 0.10f), shape)
    }
    fun between(clear: Float, tinted: Float) = clear + (tinted - clear) * c.glass
    val strength = if (dense) between(0.62f, 0.84f) else between(0.32f, 0.60f)
    val tint = c.glassTint
    val backdrop = LocalGlassBackdrop.current
    val surface = if (backdrop != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        frosted(backdrop, shape, tint.copy(alpha = strength))
    } else {
        clip(shape).background(remember(tint, c.glass) {
            Brush.verticalGradient(listOf(lerp(tint, Color.White, 0.07f).copy(alpha = between(0.74f, 0.90f)), tint.copy(alpha = between(0.68f, 0.86f))))
        })
    }
    return surface.border(1.dp, glassRim, shape)
}

private val glassRim =
    Brush.verticalGradient(0f to Color.White.copy(alpha = 0.42f), 0.45f to Color.White.copy(alpha = 0.10f), 1f to Color.White.copy(alpha = 0.22f))
private val paneRim =
    Brush.verticalGradient(0f to Color.White.copy(alpha = 0.26f), 0.5f to Color.White.copy(alpha = 0.07f), 1f to Color.White.copy(alpha = 0.13f))
private val paneFill = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.115f), Color.White.copy(alpha = 0.05f)))

/** The look of glass without looking through it: for cards and fields inside a page, where a live blur would cost too much. */
@Composable
fun Modifier.pane(shape: Shape): Modifier {
    val c = LocalPovaColors.current
    return if (c.glass == null) clip(shape).background(remember(c.cardElevated, c.card) { Brush.linearGradient(listOf(c.cardElevated, c.card)) })
        // The page has nearly the same colour: without these, small buttons vanish.
        .background(Color.White.copy(alpha = 0.06f)).border(1.dp, Color.White.copy(alpha = 0.16f), shape)
    else clip(shape).background(paneFill).border(1.dp, paneRim, shape)
}

/** A round button over a playing video: see-through with glass, a solid tone of the theme without. [shade] is how much the glass darkens. The caller clips it. */
@Composable
fun Modifier.overVideo(shade: Float = 0.28f): Modifier {
    val c = LocalPovaColors.current
    return if (c.glass == null) background(c.cardElevated).border(1.dp, Color.White.copy(alpha = 0.10f), androidx.compose.foundation.shape.CircleShape)
    else background(Color.Black.copy(alpha = shade)).background(Color.White.copy(alpha = 0.14f)).border(1.dp, cardRim, androidx.compose.foundation.shape.CircleShape)
}

/** The accent as buttons wear it: glossy with glass, flat without. */
@Composable
fun Modifier.accentFill(strength: () -> Float = { 1f }): Modifier {
    val c = LocalPovaColors.current
    val live = LocalLiveAccent.current
    // Read while drawing, so that buttons fade with the page instead of being ahead of it.
    return drawBehind {
        val accent = live?.value ?: c.accent
        if (c.glass == null) drawRect(accent, alpha = strength())
        else drawRect(Brush.verticalGradient(0f to lerp(accent, Color.White, 0.26f), 0.5f to accent, 1f to lerp(accent, Color.Black, 0.10f)), alpha = strength())
    }
}

/** What every page lies on. */
@Composable
fun Modifier.pageBackdrop(): Modifier {
    val c = LocalPovaColors.current
    if (c.look == PovaLook.MIDNIGHT) return background(Color.Black)
    val live = LocalLiveAccent.current
    if (c.glow.isEmpty()) return drawWithCache {
        val (elevated, page) = pageTones(c.look, live?.value ?: c.accent)
        val fill = Brush.verticalGradient(0f to elevated, 0.46f to page, 1f to lerp(page, Color.Black, 0.28f))
        onDrawBehind { drawRect(fill) }
    }
    return background(c.background).drawWithCache {
        val reach = maxOf(size.width * 1.05f, size.height * 0.46f)
        val fills = listOf(Offset(size.width * 0.05f, 0f), Offset(size.width * 1.04f, size.height * 0.42f), Offset(size.width * 0.05f, size.height * 1.03f))
            .zip(c.glow).map { (centre, light) ->
                Brush.radialGradient(listOf(light.copy(alpha = 0.72f), light.copy(alpha = 0f)), centre, reach)
            }
        onDrawBehind { fills.forEach { drawRect(it) } }
    }
}

@RequiresApi(Build.VERSION_CODES.S)
@Composable
private fun Modifier.frosted(backdrop: GlassBackdrop, shape: Shape, tint: Color): Modifier {
    val layer = rememberGraphicsLayer()
    var origin by remember { mutableStateOf(Offset.Zero) }
    val effects = remember { GlassEffects() }
    val redraw = redrawWithContent()
    return onGloballyPositioned { origin = it.positionInRoot() }.clip(shape).drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val radius = (outline as? Outline.Rounded)?.roundRect?.topLeftCornerRadius?.x ?: 0f
        onDrawBehind {
            redraw()
            layer.renderEffect = effects.of(size, radius, tint, density)
            layer.record {
                translate(backdrop.origin.x - origin.x, backdrop.origin.y - origin.y) { drawLayer(backdrop.layer) }
            }
            drawLayer(layer)
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) drawRect(tint)
        }
    }
}

/** Android 12 keeps showing the old frost when only the content behind it changed, so there it is redrawn after each frame. */
@Composable
private fun redrawWithContent(): () -> Unit {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return {}
    val view = LocalView.current
    var frame by remember { mutableIntStateOf(0) }
    DisposableEffect(view) {
        // The redraw is a frame of its own. Answering that one too would keep the screen drawing for ever.
        var answering = false
        val listener = ViewTreeObserver.OnPreDrawListener {
            answering = !answering
            if (answering) frame++
            true
        }
        view.viewTreeObserver.addOnPreDrawListener(listener)
        onDispose { view.viewTreeObserver.removeOnPreDrawListener(listener) }
    }
    return { frame }
}

/** Keeps the effect until the glass changes size or colour. */
@RequiresApi(Build.VERSION_CODES.S)
private class GlassEffects {
    private var key: List<Any>? = null
    private var turn = false
    private var effect: androidx.compose.ui.graphics.RenderEffect? = null

    fun of(size: Size, radius: Float, tint: Color, density: Float): androidx.compose.ui.graphics.RenderEffect? {
        if (size.minDimension <= 0f) return null
        val wanted = listOf(size, radius, tint, density)
        // Android 12 may show the frost of an earlier page again as long as the effect is the same, so it gets a new one each time.
        val reuse = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        if (reuse && wanted == key) return effect
        turn = !turn
        val spread = 7f * density + if (reuse || turn) 0f else 0.01f
        val blur = RenderEffect.createBlurEffect(spread, spread, Shader.TileMode.CLAMP)
        effect = (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) runCatching { lens(blur, size, radius, tint, density) }.getOrDefault(blur) else blur)
            .asComposeRenderEffect()
        key = wanted
        return effect
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun lens(frost: RenderEffect, size: Size, radius: Float, tint: Color, density: Float): RenderEffect {
    val shader = RuntimeShader(LENS).apply {
        setFloatUniform("size", size.width, size.height)
        setFloatUniform("radius", radius)
        setFloatUniform("rim", minOf(20f * density, size.minDimension / 2f))
        setFloatUniform("bend", 26f * density)
        setFloatUniform("tint", tint.red, tint.green, tint.blue, tint.alpha)
    }
    return RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(shader, "content"), frost)
}

/** Near the rim the glass is curved: it looks further inward, and catches light from the top left. */
private const val LENS = """
uniform shader content;
uniform float2 size;
uniform float radius;
uniform float rim;
uniform float bend;
uniform float4 tint;

half4 main(float2 p) {
    float2 q = p - size * 0.5;
    float2 k = abs(q) - (size * 0.5 - radius);
    float2 outer = max(k, 0.0);
    float inside = -(length(outer) + min(max(k.x, k.y), 0.0) - radius);
    float2 way = length(outer) > 0.001 ? normalize(outer) : (k.x > k.y ? float2(1.0, 0.0) : float2(0.0, 1.0));
    way *= float2(q.x < 0.0 ? -1.0 : 1.0, q.y < 0.0 ? -1.0 : 1.0);
    float curve = clamp(1.0 - inside / rim, 0.0, 1.0);
    curve = curve * curve;
    half4 seen = content.eval(clamp(p - way * bend * curve, float2(1.0), size - 1.0));
    half3 shade = mix(seen.rgb, half3(tint.rgb), half(tint.a));
    float light = max(dot(way, normalize(float2(-0.5, -1.0))), 0.0) + 0.35 * max(dot(way, normalize(float2(0.5, 1.0))), 0.0);
    shade += half3(0.20 * light * curve);
    return half4(clamp(shade, 0.0, 1.0), 1.0);
}
"""
