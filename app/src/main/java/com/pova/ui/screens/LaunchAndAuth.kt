package com.pova.ui.screens

import com.pova.ui.theme.PovaSpace
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import com.pova.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pova.ui.R
import com.pova.ui.model.LaunchStyle
import kotlinx.coroutines.delay

@Composable
fun LaunchSplashOverlay(
    style: LaunchStyle,
    onFinished: () -> Unit,
) {
    val progress = remember { Animatable(0f) }

    LaunchedEffect(style) {
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = if (style == LaunchStyle.CINEMA_RIBBON) 2450 else 1550,
                easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f),
            ),
        )
        delay(120)
        onFinished()
    }

    val p = progress.value
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable { onFinished() },
        contentAlignment = Alignment.Center,
    ) {
        // Cinema Ribbon: Copper anamorphic laser flare + sweeping symmetrical light-ribbon streaks
        if (style == LaunchStyle.CINEMA_RIBBON) {
            CinemaRibbonBackdrop(progress = p, modifier = Modifier.fillMaxSize())
        }

        val scale = when {
            p < 0.28f -> 0.86f + (p / 0.28f) * 0.14f
            p < 0.80f -> 1.0f + ((p - 0.28f) / 0.52f) * 0.12f
            else -> 1.12f + ((p - 0.80f) / 0.20f) * 0.28f
        }
        val alpha = when {
            p < 0.22f -> p / 0.22f
            p < 0.84f -> 1f
            else -> 1f - ((p - 0.84f) / 0.16f)
        }
        val lockupModifier = Modifier.graphicsLayer(scaleX = scale, scaleY = scale, alpha = alpha)

        Column(
            modifier = lockupModifier,
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(PovaSpace.snug),
        ) {
            Image(
                painter = painterResource(id = R.drawable.pova_logo),
                contentDescription = "pova logo",
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(116.dp),
            )
            Text(
                text = buildAnnotatedString {
                    append("POVA")
                    withStyle(SpanStyle(color = Color(0xFFE50914))) {
                        append(".")
                    }
                },
                color = Color.White,
                fontSize = 34.sp,
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Black,
                letterSpacing = 8.sp,
            )
        }
    }
}

@Composable
private fun CinemaRibbonBackdrop(
    progress: Float,
    modifier: Modifier = Modifier,
) {
    // Vivid cinema red palette (matching reference intro energy)
    val copperDeep = Color(0xFF8A0D18)
    val copperMain = Color(0xFFE50914)
    val copperBright = Color(0xFFFF4D57)
    val coreWhite = Color(0xFFFFF0F1)

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w * 0.5f
        val cy = h * 0.49f

        val globalFade = if (progress < 0.82f) 1f else (1f - (progress - 0.82f) / 0.18f).coerceIn(0f, 1f)

        // 1. Warm radial copper bloom behind logo (peaks during flare & ribbon sweep)
        val bloomT = ((progress - 0.16f) / 0.35f).coerceIn(0f, 1f)
        if (bloomT > 0f) {
            val bloomAlpha = bloomT * (1f - ((progress - 0.7f) / 0.3f).coerceIn(0f, 1f)) * 0.65f * globalFade
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        copperBright.copy(alpha = bloomAlpha),
                        copperMain.copy(alpha = bloomAlpha * 0.55f),
                        copperDeep.copy(alpha = bloomAlpha * 0.22f),
                        Color.Transparent,
                    ),
                    center = Offset(cx, cy),
                    radius = w * (0.42f + 0.38f * bloomT),
                ),
                center = Offset(cx, cy),
                radius = w * (0.42f + 0.38f * bloomT),
                blendMode = BlendMode.Plus,
            )
        }

        // 2. Horizontal anamorphic laser flare slicing across the logo center
        if (progress in 0.18f..0.58f) {
            val ft = ((progress - 0.18f) / 0.40f).coerceIn(0f, 1f)
            val flareAlpha = kotlin.math.sin(ft * Math.PI).toFloat() * globalFade
            val halfSpan = w * (0.15f + 0.62f * ft)
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.Transparent, copperMain.copy(flareAlpha * 0.55f), coreWhite.copy(flareAlpha * 0.95f), copperMain.copy(flareAlpha * 0.55f), Color.Transparent),
                    startX = cx - halfSpan,
                    endX = cx + halfSpan,
                ),
                start = Offset(cx - halfSpan, cy),
                end = Offset(cx + halfSpan, cy),
                strokeWidth = 22f * (1f - ft * 0.35f),
                cap = StrokeCap.Round,
                blendMode = BlendMode.Plus,
            )
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.Transparent, coreWhite.copy(flareAlpha), Color.Transparent),
                    startX = cx - halfSpan,
                    endX = cx + halfSpan,
                ),
                start = Offset(cx - halfSpan, cy),
                end = Offset(cx + halfSpan, cy),
                strokeWidth = 3.5f,
                cap = StrokeCap.Round,
                blendMode = BlendMode.Plus,
            )
        }

        // 3. Symmetrical curved vertical light-ribbon streaks fanning outward from behind the logo
        if (progress > 0.30f) {
            val rt = ((progress - 0.30f) / 0.58f).coerceIn(0f, 1f)
            val easeRt = 1f - (1f - rt) * (1f - rt) * (1f - rt)
            val ribAlpha = (kotlin.math.sin(rt * Math.PI * 0.85f).toFloat()).coerceIn(0f, 1f) * globalFade
            val spread = w * (0.16f + 0.38f * easeRt)

            for (side in listOf(-1f, 1f)) {
                for (i in 0 until 7) {
                    val f = i / 6f
                    val baseX = cx + side * (spread * (0.58f + f * 0.85f))
                    val curveOut = side * w * (0.14f + f * 0.16f) * (0.6f + 0.4f * easeRt)
                    val topY = -h * 0.06f
                    val botY = h * 1.06f
                    val path = Path().apply {
                        moveTo(baseX + curveOut * 0.55f, topY)
                        cubicTo(
                            baseX - curveOut * 0.65f, h * 0.28f,
                            baseX + curveOut * 0.75f, h * 0.66f,
                            baseX - curveOut * 0.38f, botY,
                        )
                    }
                    // Outer soft copper ribbon glow
                    drawPath(
                        path = path,
                        color = if (i % 2 == 0) copperDeep.copy(ribAlpha * 0.55f) else copperMain.copy(ribAlpha * 0.42f),
                        style = Stroke(width = 34f - f * 16f, cap = StrokeCap.Round),
                        blendMode = BlendMode.Plus,
                    )
                    // Mid rich copper streak
                    drawPath(
                        path = path,
                        color = copperMain.copy(ribAlpha * (0.58f - f * 0.2f)),
                        style = Stroke(width = 12f - f * 5f, cap = StrokeCap.Round),
                        blendMode = BlendMode.Plus,
                    )
                    // Bright crisp specular highlight filament
                    if (i % 2 == 0) {
                        drawPath(
                            path = path,
                            color = coreWhite.copy(ribAlpha * 0.62f),
                            style = Stroke(width = 2.2f, cap = StrokeCap.Round),
                            blendMode = BlendMode.Plus,
                        )
                    }
                }
            }
        }
    }
}
