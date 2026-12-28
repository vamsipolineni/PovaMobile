package com.pova.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Whether the days of Christmas are here, and whether somebody wants to see them. */
@Immutable
data class Christmas(val isHere: Boolean = false, val isWanted: Boolean = false) {
    val isOn get() = isHere && isWanted

    companion object {
        /** From 1 December to 6 January. */
        fun isHere(day: LocalDate) = day.monthValue == 12 || (day.monthValue == 1 && day.dayOfMonth <= 6)
    }
}

val LocalChristmas = staticCompositionLocalOf { Christmas() }

/** Draws [paint] once into a picture. While a page scrolls or a card moves, only that picture is moved. */
internal fun Density.picture(width: Float, height: Float, paint: DrawScope.() -> Unit): ImageBitmap {
    val image = ImageBitmap(ceil(width).toInt().coerceAtLeast(1), ceil(height).toInt().coerceAtLeast(1))
    CanvasDrawScope().draw(this, LayoutDirection.Ltr, Canvas(image), Size(width, height), paint)
    return image
}

private val bulbs = listOf(Color(0xFFFF5C50), Color(0xFFFFD060), Color(0xFF60D682), Color(0xFF78BEFF))

/** A string of lights along the upper edge, behind the words. [reach] is how far it goes past the sides. */
@Composable
fun Modifier.christmasLights(reach: Dp = 0.dp, up: Dp = 0.dp): Modifier = if (!LocalChristmas.current.isOn) this else drawWithCache {
    val lights = picture(size.width + 2 * reach.toPx(), 34.dp.toPx()) { paintLights() }
    onDrawBehind { drawImage(lights, Offset(-reach.toPx(), -up.toPx())) }
}

private fun DrawScope.paintLights() {
    val span = 130.dp.toPx()
    fun wire(x: Float) = 1.dp.toPx() + 7.dp.toPx() * sin(PI.toFloat() * (x % span) / span)
    val line = Path().apply {
        moveTo(0f, wire(0f))
        var x = 0f
        while (x < size.width) { x += 3.dp.toPx(); lineTo(x, wire(x)) }
    }
    drawPath(line, Color(0xFF0C281A), style = Stroke(1.4.dp.toPx()))
    val gap = 26.dp.toPx()
    var x = gap / 2
    var n = 0
    while (x < size.width) {
        val colour = bulbs[n++ % bulbs.size]
        val top = wire(x)
        val middle = Offset(x, top + 7.dp.toPx())
        drawCircle(Brush.radialGradient(listOf(colour.copy(alpha = 0.50f), Color.Transparent), middle, 15.dp.toPx()), 15.dp.toPx(), middle)
        drawRect(Color(0xFF1E3C2A), Offset(x - 1.5.dp.toPx(), top - 0.5.dp.toPx()), Size(3.dp.toPx(), 3.dp.toPx()))
        drawOval(colour, Offset(x - 3.dp.toPx(), top + 2.dp.toPx()), Size(6.dp.toPx(), 9.dp.toPx()))
        drawOval(Color.White.copy(alpha = 0.7f), Offset(x - 1.6.dp.toPx(), top + 3.5.dp.toPx()), Size(1.4.dp.toPx(), 2.6.dp.toPx()))
        x += gap
    }
}

/** Snow that lies on the upper edge of a card with these [corners]. It belongs inside the card's own shape. */
@Composable
fun Modifier.christmasSnow(corners: Dp): Modifier = if (!LocalChristmas.current.isOn) this else drawWithCache {
    val snow = picture(size.width, corners.toPx() + 20.dp.toPx()) { paintSnow(corners.toPx()) }
    onDrawWithContent { drawContent(); drawImage(snow) }
}

private fun DrawScope.paintSnow(corner: Float) {
    val one = 1.dp.toPx()
    val drops = (size.width / (34f * one)).toInt().coerceIn(3, 40)
    // The same for every card of this width: nothing jumps when a card comes back.
    val chance = java.util.Random(7)
    val hang = List(drops) { Triple(chance.nextFloat() * size.width, (4f + 8f * chance.nextFloat()) * one, (3f + 5f * chance.nextFloat()) * one) }
    fun lower(x: Float): Float {
        val side = min(x, size.width - x).coerceAtLeast(0f)
        val edge = if (side < corner) corner - sqrt(corner * corner - (corner - side) * (corner - side)) else 0f
        val thick = 5f * one + 1.5f * one * sin(x / (18f * one)) + hang.maxOf { (at, long, wide) -> long * exp(-((x - at) / wide) * ((x - at) / wide)) }
        return edge + thick * min(1f, (side + 2f * one) / (20f * one))
    }
    fun shape(more: Float) = Path().apply {
        moveTo(0f, 0f)
        var x = 0f
        while (x < size.width) { lineTo(x, lower(x) + more); x += one }
        lineTo(size.width, lower(size.width) + more)
        lineTo(size.width, 0f)
        close()
    }
    drawPath(shape(1.6f * one), Color(0xFFB2CCE0))
    drawPath(shape(0f), Color(0xFFFAFDFF))
}

/** A red hat on a round picture. It stands out above it, so nothing after this may cut it off. */
@Composable
fun Modifier.christmasHat(): Modifier = if (!LocalChristmas.current.isOn) this else drawWithCache {
    val r = size.minDimension / 2
    val hat = picture(r * 2.8f, r * 1.5f) {
        // The middle of the round picture is at 1.2, 1.65 in this one.
        fun x(v: Float) = (v + 1.2f) * r
        fun y(v: Float) = (v + 1.65f) * r
        drawPath(
            Path().apply {
                moveTo(x(-0.92f), y(-0.60f))
                quadraticTo(x(-0.60f), y(-1.55f), x(0.10f), y(-1.58f))
                quadraticTo(x(0.85f), y(-1.55f), x(1.14f), y(-0.78f))
                quadraticTo(x(0.86f), y(-1.05f), x(0.74f), y(-0.45f))
                close()
            },
            Color(0xFFCD2026),
        )
        drawRoundRect(Color(0xFFFAFCFF), Offset(x(-1.06f), y(-0.84f)), Size(1.96f * r, 0.42f * r), CornerRadius(0.21f * r))
        drawCircle(Color(0xFFFAFCFF), 0.22f * r, Offset(x(1.14f), y(-0.72f)))
    }
    onDrawWithContent { drawContent(); drawImage(hat, Offset(size.width / 2 - 1.2f * r, size.height / 2 - 1.65f * r)) }
}
