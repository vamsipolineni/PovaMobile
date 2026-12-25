package com.pova.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.pova.ui.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

private fun easeCos(x: Double): Double {
    val c = x.coerceIn(0.0, 1.0)
    return (1.0 - cos(PI * c)) / 2.0
}

/**
 * Exact POVA Infinity Loading Animation from HTML reference:
 * - ~52dp wide x 20dp high on mobile
 * - Curve: x = 28*sin(q), y = 11*sin(2*q)
 * - 2.15s seamless loop, silent, centered, no P logo / text / percentage
 */
@Composable
fun PovaInfinityLoader(
    modifier: Modifier = Modifier,
    width: Dp = 52.dp,
    height: Dp = 20.dp,
) {
    val infinite = rememberInfiniteTransition(label = "pova_infinity")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2150, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pova_infinity_phase",
    )

    Canvas(modifier = modifier.width(width).height(height)) {
        val sx = size.width / 64f
        val sy = size.height / 28f
        val u = min(sx, sy)
        val cx = size.width / 2f
        val cy = size.height / 2f
        val tau = (2.0 * PI).toFloat()
        val steps = 96

        fun pt(q: Float): Offset = Offset(
            x = cx + (28f * sin(q)) * u,
            y = cy + (11f * sin(2f * q)) * u,
        )

        val trailColor = Color(0xFFFF102E)
        val glowColor = Color(0xFFFF0029)

        // Soft outer glow pass (approximates shadowBlur 22.5)
        for (j in 0 until steps) {
            val p = j.toFloat() / steps
            val q = phase + p * tau
            val qNext = q + tau / steps
            val pPow4 = p * p * p * p
            val pPow5 = pPow4 * p
            val alpha = (0.15f + 0.85f * pPow5) * 0.34f
            drawLine(
                color = glowColor.copy(alpha = alpha),
                start = pt(q),
                end = pt(qNext),
                strokeWidth = (1.2f + 2f * pPow4) * u * 3.1f,
                cap = StrokeCap.Round,
            )
        }

        // Crisp core trail
        for (j in 0 until steps) {
            val p = j.toFloat() / steps
            val q = phase + p * tau
            val qNext = q + tau / steps
            val pPow4 = p * p * p * p
            val pPow5 = pPow4 * p
            val alpha = 0.15f + 0.85f * pPow5
            drawLine(
                color = trailColor.copy(alpha = alpha),
                start = pt(q),
                end = pt(qNext),
                strokeWidth = (1.2f + 2f * pPow4) * u,
                cap = StrokeCap.Round,
            )
        }

        // Leading bright spark
        val head = pt(phase)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFFFF1EE), glowColor.copy(alpha = 0.5f), Color.Transparent),
                center = head,
                radius = 5.4f * u,
            ),
            radius = 5.4f * u,
            center = head,
        )
        drawCircle(
            color = Color(0xFFFFF1EE),
            radius = 1.8f * u,
            center = head,
        )
    }
}

/**
 * Unique POVA Stream/Torrent Source Fetching Animation:
 * Concentric pulsing crimson radar rings + dual counter-sweeping arcs + orbiting signal beads + infinity core.
 */
@Composable
fun PovaSourceRadarLoader(
    modifier: Modifier = Modifier,
    size: Dp = 84.dp,
) {
    val infinite = rememberInfiniteTransition(label = "pova_source_radar")
    val sweep by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "radar_sweep",
    )
    val pulse by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "radar_pulse",
    )

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = this.size.width / 2f
            val cy = this.size.height / 2f
            val maxR = min(cx, cy) * 0.94f
            val red = Color(0xFFFF102E)

            // Subtle expanding radar pulses
            for (i in 0 until 2) {
                val p = (pulse + i * 0.5f) % 1f
                val r = maxR * (0.35f + 0.65f * p)
                val a = (1f - p) * 0.45f
                drawCircle(
                    color = red.copy(alpha = a),
                    radius = r,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.6.dp.toPx()),
                )
            }

            // Static faint track ring
            drawCircle(
                color = Color.White.copy(alpha = 0.08f),
                radius = maxR * 0.88f,
                center = Offset(cx, cy),
                style = Stroke(width = 1.dp.toPx()),
            )

            // Outer sweeping crimson arc
            rotate(degrees = sweep, pivot = Offset(cx, cy)) {
                drawArc(
                    brush = Brush.sweepGradient(
                        0f to Color.Transparent,
                        0.65f to Color.Transparent,
                        0.92f to red.copy(alpha = 0.7f),
                        1f to Color(0xFFFFB5A4),
                    ),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(cx - maxR * 0.88f, cy - maxR * 0.88f),
                    size = androidx.compose.ui.geometry.Size(maxR * 1.76f, maxR * 1.76f),
                    style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round),
                )
            }

            // Inner counter-rotating subtle arc
            rotate(degrees = -sweep * 1.35f, pivot = Offset(cx, cy)) {
                val innerR = maxR * 0.68f
                drawArc(
                    color = red.copy(alpha = 0.38f),
                    startAngle = 0f,
                    sweepAngle = 110f,
                    useCenter = false,
                    topLeft = Offset(cx - innerR, cy - innerR),
                    size = androidx.compose.ui.geometry.Size(innerR * 2f, innerR * 2f),
                    style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round),
                )
                // Orbiting signal bead
                drawCircle(
                    color = Color(0xFFFFF1EE),
                    radius = 2.6.dp.toPx(),
                    center = Offset(cx + innerR, cy),
                )
            }
        }
        // Core infinity loader
        PovaInfinityLoader(width = 40.dp, height = 16.dp)
    }
}

/**
 * Exact POVA Crown Launch Animation + Original Crystal Sound from HTML reference.
 */
@Composable
fun PovaCrownLaunchOverlay(
    onFinished: () -> Unit,
) {
    val context = LocalContext.current
    var elapsedMs by remember { mutableLongStateOf(0L) }
    val logoBitmap = ImageBitmap.imageResource(id = R.drawable.pova_logo_crown)

    // Pre-parse SVG letter paths once
    val letterOOuter = remember {
        PathParser().parsePathString(
            "M-91 4C-91 -51 -48 -90 6 -90C57 -90 92 -52 92 -3C92 52 49 90 -5 90C-57 90 -91 53 -91 4ZM-42 6C-42 34 -26 48 -4 48C24 48 43 21 43 -6C43 -33 28 -48 6 -48C-21 -48 -42 -22 -42 6Z",
        ).toPath().apply { fillType = PathFillType.EvenOdd }
    }
    val letterOCurl = remember {
        PathParser().parsePathString(
            "M-87 31C-80 -18 -28 -53 6 -48C-21 -48 -42 -22 -42 6C-42 34 -26 48 -4 48C48 49 89 6 87 -33C109 31 60 90 -5 90C-45 90 -76 67 -87 31Z",
        ).toPath()
    }
    val wingCurl = remember {
        PathParser().parsePathString(
            "M-24 75C12 47 14 -45 46 -72Q67 -91 106 -88C83 -72 75 -6 51 42Q19 103 -24 75",
        ).toPath()
    }
    val wingBand = remember {
        PathParser().parsePathString(
            "M-106 -85C-70 -96 -42 -86 -27 -50C-7 -4 1 65 47 49C29 82 1 101 -26 77C-63 44 -67 -61 -106 -85",
        ).toPath()
    }
    val wingSilk = remember {
        PathParser().parsePathString(
            "M-106 -85C-66 -98 -43 -82 -27 -50C-56 -67 -60 -39 -52 14C-70 -37 -81 -73 -106 -85",
        ).toPath()
    }
    val letterABar = remember {
        PathParser().parsePathString(
            "M783 208C799 165 849 146 883 164Q897 172 906 195C866 174 811 213 783 208",
        ).toPath()
    }
    val rimClip = remember {
        PathParser().parsePathString(
            "M327 0H1100V300H213V240Q327 208 327 148Z",
        ).toPath()
    }

    val silkBrush = remember { Brush.linearGradient(
                0f to Color(0xFFFF2831),
                0.04f to Color(0xFFFF1723),
                0.35f to Color(0xFFBE0611),
                0.56f to Color(0xFFA6040C),
                0.85f to Color(0xFFF6121E),
                0.98f to Color(0xFFFF2D36),
                1f to Color(0xFFFF363C),
                start = Offset(-90f, -80f),
                end = Offset(-30f, 90f),
            ) }
    val curlBrush = remember { Brush.radialGradient(
                0f to Color(0xFF400003),
                0.29f to Color(0xFF730106),
                0.62f to Color(0xFFBD0610),
                0.86f to Color(0xFFF9121F),
                1f to Color(0xFFFF363C),
                center = Offset(-65f, 45f),
                radius = 180f,
            ) }
    val bandBrush = remember { Brush.linearGradient(
                0f to Color(0xFFFF2B34),
                0.16f to Color(0xFFE30D19),
                0.52f to Color(0xFFA6040C),
                0.81f to Color(0xFFEC0F1B),
                1f to Color(0xFFFF343B),
                start = Offset(-90f, 45f),
                end = Offset(85f, -45f),
            ) }
    val arcLayers = remember { listOf(
                Triple(24f, Color(0xFFF00023), 0.045f),
                Triple(10f, Color(0xFFFF0028), 0.12f),
                Triple(4f, Color(0xFFFF1134), 0.36f),
                Triple(1.65f, Color(0xFFFFB5A4), 0.88f),
            ) }

    // Drive frame-accurate animation loop matching HTML `ms = (t-start) * 1.08`
    LaunchedEffect(Unit) {
        var startNanos = -1L
        while (true) {
            withFrameNanos { frameTime ->
                if (startNanos < 0L) startNanos = frameTime
                val rawMs = (frameTime - startNanos) / 1_000_000L
                elapsedMs = rawMs
            }
            val ms = elapsedMs * 1.08
            val zoom = max(0.0, (ms - 3200.0) / 900.0)
            if (zoom >= 1.0) {
                onFinished()
                break
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { onFinished() },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w / 2f
            val cy = h / 2f

            // Matches CSS: svg { width: min(90vw, 125vh, 980px) } -> viewBox 0 0 1000 300
            val svgW = min(w * 0.90f, h * 1.25f)
            val u = svgW / 1000f
            val svgH = 300f * u
            val svgLeft = cx - svgW / 2f
            val svgTop = cy - svgH / 2f

            val ms = elapsedMs * 1.08
            val open = easeCos((ms - 520.0) / 1120.0) - easeCos((ms - 2200.0) / 940.0)
            val zoom = max(0.0, (ms - 3200.0) / 900.0)
            val fade = (easeCos(ms / 500.0) * (1.0 - easeCos((zoom - 0.58) / 0.42))).toFloat()
            val svgOpacity = ((0.35 + 0.65 * easeCos(ms / 350.0)) * (1.0 - easeCos((ms - 3840.0) / 260.0))).toFloat()

            // Helper gradients matching SVG defs




            // 1. Background radial red ambient glow
            fun glow(ax: Float, by: Float, r: Float, color: Color, p: Float) {
                val a = (min(1f, max(0f, p)) * fade).coerceIn(0f, 1f)
                if (a <= 0.002f || r <= 0.5f) return
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(color.copy(alpha = a), Color.Transparent),
                        center = Offset(ax, by),
                        radius = r,
                    ),
                    topLeft = Offset(ax - r, by - r),
                    size = androidx.compose.ui.geometry.Size(r * 2f, r * 2f),
                    blendMode = BlendMode.Plus,
                )
            }

            glow(cx, cy, 440f * u, Color(0xFF89000B), (0.23 + zoom).toFloat())

            // 2. Mark group: original P logo + sliding O, V, A letters
            val markTx = (300.0 - 219.0 * open).toFloat()
            val markScale = (0.85 + 0.15 * easeCos(ms / 420.0) + 30.0 * zoom.pow(3.0)).toFloat()

            withTransform({
                translate(left = svgLeft, top = svgTop)
                scale(scaleX = u, scaleY = u, pivot = Offset.Zero)
                // Transform #mark with origin (200, 150)
                translate(left = markTx, top = 0f)
                scale(scaleX = markScale, scaleY = markScale, pivot = Offset(200f, 150f))
            }) {
                // Sliding O, V, A behind P, clipped to rim
                if (open > 0.001) {
                    clipPath(rimClip) {
                        withTransform({
                            translate(left = 394f, top = 179f)
                            scale(scaleX = 0.68f, scaleY = 0.68f, pivot = Offset.Zero)
                            translate(left = -370f, top = -140f)
                        }) {
                            val progA = easeCos((ms - 520.0) / 810.0) - easeCos((ms - 2200.0 - 2.0 * 135.0) / 670.0)
                            val progV = easeCos((ms - 520.0 - 155.0) / 810.0) - easeCos((ms - 2200.0 - 135.0) / 670.0)
                            val progO = easeCos((ms - 520.0 - 310.0) / 810.0) - easeCos((ms - 2200.0) / 670.0)

                            // Letter O
                            translate(left = (410.0 * (progO - 1.0)).toFloat(), top = 0f) {
                                translate(left = 461f, top = 140f) {
                                    drawPath(letterOOuter, brush = silkBrush, alpha = svgOpacity)
                                    drawPath(letterOCurl, brush = curlBrush, alpha = svgOpacity)
                                }
                            }
                            // Letter V
                            translate(left = (600.0 * (progV - 1.0)).toFloat(), top = 0f) {
                                translate(left = 655f, top = 140f) {
                                    drawPath(wingCurl, brush = curlBrush, alpha = svgOpacity)
                                    drawPath(wingBand, brush = bandBrush, alpha = svgOpacity)
                                    drawPath(wingSilk, brush = silkBrush, alpha = svgOpacity)
                                }
                            }
                            // Letter A
                            translate(left = (805.0 * (progA - 1.0)).toFloat(), top = 0f) {
                                withTransform({
                                    translate(left = 847f, top = 140f)
                                    rotate(degrees = 180f, pivot = Offset.Zero)
                                }) {
                                    drawPath(wingCurl, brush = curlBrush, alpha = svgOpacity)
                                    drawPath(wingBand, brush = bandBrush, alpha = svgOpacity)
                                    drawPath(wingSilk, brush = silkBrush, alpha = svgOpacity)
                                }
                                drawPath(letterABar, brush = silkBrush, alpha = svgOpacity)
                            }
                        }
                    }
                }

                // Original transparent red P logo
                drawImage(
                    image = logoBitmap,
                    dstOffset = IntOffset(-79, -134),
                    dstSize = IntSize(574, 574),
                    alpha = svgOpacity.coerceIn(0f, 1f),
                )
            }

            // 3. Crown sweeping symmetrical red arcs + meeting flare + particles (style === 1)
            val intensity = (fade * easeCos((ms - 410.0) / 220.0) * (1.0 - easeCos((ms - 2140.0) / 640.0))).toFloat()
            val tArc = easeCos((ms - 410.0) / 1270.0)
            val tailArc = easeCos((ms - 1920.0) / 845.0)


            if (tArc > tailArc && intensity > 0.002f) {
                for (n in 0 until 2) {
                    val sign = if (n == 1) 1.0 else -1.0
                    fun point(f: Double): Offset {
                        val px = sign * (1.0 - f) * 490.0
                        val py = 26.0 - 240.0 * sin(f * PI / 2.0)
                        return Offset(cx + (px * u).toFloat(), cy + (py * u).toFloat())
                    }

                    val segs = 24
                    var previous = point(tailArc)
                    for (j in 0 until segs) {
                        val p = (j + .5) / segs
                        val f = tailArc + (tArc - tailArc) * p
                        val next = point(tailArc + (tArc-tailArc)*(j+1)/segs)
                        val k = sin(p * 1.64).toFloat()
                        val opacity = (intensity * k * (.55 + .45 * exp(-7.0 * (tArc - f)))).toFloat()
                        for ((lw, col, strength) in arcLayers) {
                            val strokeW = max(.45f, lw * u * (.12f + .88f * k))
                            val a = (opacity * strength).coerceIn(0f,1f)
                            drawLine(
                                color = col.copy(alpha = a),
                                start = previous,
                                end = next,
                                strokeWidth = strokeW,
                                cap = StrokeCap.Round,
                                blendMode = BlendMode.Plus,
                            )
                        }
                        previous = next
                    }

                    // Arc tip spark + horizontal streak
                    val tip = point(tArc)
                    val spark = (intensity * (1.0 - easeCos((ms - 1560.0) / 460.0))).toFloat()
                    glow(tip.x, tip.y, 72f * u, Color(0xFFEC0028), spark * 0.68f)
                    glow(tip.x, tip.y, 19f * u, Color(0xFFFF4132), spark)
                    glow(tip.x, tip.y, 7f * u, Color(0xFFFFF6DD), spark)
                    withTransform({
                        translate(left = tip.x, top = tip.y)
                        scale(scaleX = 1f, scaleY = 0.042f, pivot = Offset.Zero)
                    }) {
                        glow(0f, 0f, 95f * u, Color(0xFFFFB19A), spark * 0.82f)
                    }

                    // Subtle arc dust particles
                    for (j in 1..26) {
                        val f = j.toDouble() / 27.0
                        val age = (tArc - f) * 4.0
                        if (age <= 0.0 || age >= 1.0) continue
                        val pt = point(f)
                        glow(
                            pt.x,
                            pt.y + (sin(j * 71.0) * age * 32.0 * u).toFloat(),
                            3f * u,
                            Color(0xFFFF8361),
                            spark * (1f - age.toFloat()) * 0.8f,
                        )
                    }
                }
            }

            // 4. Meeting burst flare above logo at (0, -214)
            val burst = (easeCos((ms - 1460.0) / 230.0) * (1.0 - easeCos((ms - 1690.0) / 670.0))).toFloat()
            if (burst > 0.002f) {
                val bx = cx
                val by = cy - 214f * u
                glow(bx, by, 123f * u, Color(0xFFFF133A), burst)
                withTransform({
                    translate(left = bx, top = by)
                    scale(scaleX = 1f, scaleY = 0.038f, pivot = Offset.Zero)
                }) {
                    glow(0f, 0f, 370f * u, Color(0xFFFFFACC), burst)
                }
            }

            // 5. Final radial red zoom wipe transitioning smoothly into Home
            if (zoom > 0.001) {
                glow(cx, cy, (max(w, h) * zoom + 0.1).toFloat(), Color(0xFFE10021), (zoom * 0.72).toFloat())
            }
        }
    }
}
