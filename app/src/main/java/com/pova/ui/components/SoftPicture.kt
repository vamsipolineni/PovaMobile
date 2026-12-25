package com.pova.ui.components

import android.graphics.Bitmap
import coil3.size.Size
import coil3.transform.Transformation

/** Blurs a small copy of a picture once. A live blur would be worked out again for every frame. */
internal object SoftPicture : Transformation() {
    /** Small, because nothing sharp is left in it anyway. */
    const val SIDE = 96
    private const val REACH = 3
    override val cacheKey = "pova-soft-$REACH"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        // Loaders give a small copy when they can. A larger one would be slow to blur, and stay sharp.
        val scale = (SIDE / minOf(input.width, input.height).toFloat()).coerceAtMost(1f)
        val w = (input.width * scale).toInt().coerceAtLeast(1)
        val h = (input.height * scale).toInt().coerceAtLeast(1)
        val small = Bitmap.createScaledBitmap(input, w, h, true)
        val pixels = IntArray(w * h).also { small.getPixels(it, 0, w, 0, 0, w, h) }
        soften(pixels, w, h)
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    /** Three rounds of averaging with the neighbours come close to a real blur. */
    fun soften(pixels: IntArray, w: Int, h: Int) = repeat(3) {
        for (y in 0 until h) average(pixels, y * w, 1, w)
        for (x in 0 until w) average(pixels, x, w, h)
    }

    private fun average(pixels: IntArray, start: Int, step: Int, count: Int) {
        val line = IntArray(count) { pixels[start + it * step] }
        for (i in 0 until count) {
            var r = 0; var g = 0; var b = 0
            for (k in -REACH..REACH) {
                val p = line[(i + k).coerceIn(0, count - 1)]
                r += p shr 16 and 255; g += p shr 8 and 255; b += p and 255
            }
            val n = 2 * REACH + 1
            pixels[start + i * step] = (255 shl 24) or (r / n shl 16) or (g / n shl 8) or (b / n)
        }
    }
}
