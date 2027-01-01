package com.pova.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

internal enum class SwipeAxis { HORIZONTAL, VERTICAL }
internal fun swipeAxis(x: Float, y: Float) = when {
    abs(x) > abs(y) -> SwipeAxis.HORIZONTAL
    abs(y) > abs(x) -> SwipeAxis.VERTICAL
    else -> null
}

internal fun swipeTarget(start: Long, distance: Float, width: Int, duration: Long): Long {
    if (width <= 0 || duration <= 0) return start
    val change = distance.toDouble() / width * minOf(duration, 120_000L)
    return (start + change.toLong()).coerceIn(0L, duration)
}

/** The channel a swipe leads to: 1 the next, -1 the one before, 0 when it was too short. Like turning a page, the next comes from the right. */
internal fun channelSwipe(distance: Float, width: Int): Int = when {
    width <= 0 || abs(distance) < width * 0.14f -> 0
    distance < 0 -> 1
    else -> -1
}

internal fun seekLabel(start: Long, target: Long): String {
    val sign = if (target < start) "−" else "+"
    return "${formatTimeMs(target)}  ($sign${formatTimeMs(abs(target - start))})"
}

internal fun advisoryLines(age: String, descriptors: List<String>, live: Boolean): List<String> {
    if (live) return emptyList()
    fun clean(value: String) = value.trim().takeUnless { it.uppercase() in setOf("", "N/A", "NULL", "UNKNOWN") }
    val rating = clean(age)?.uppercase()?.removePrefix("RATED ")?.trim()?.takeIf { it.isNotEmpty() }
    val tags = descriptors.mapNotNull(::clean).distinctBy { it.lowercase() }.take(3).joinToString(" · ")
    return listOfNotNull(rating?.let { "RATED $it" }, tags.takeIf { it.isNotEmpty() })
}

@Composable
internal fun ContentAdvisory(lines: List<String>, modifier: Modifier = Modifier) {
    if (lines.isEmpty()) return
    Row(modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.width(3.dp).fillMaxHeight().background(Color(0xFFFFBF56)))
        Column {
            lines.forEach { line ->
                val rating = line.startsWith("RATED ")
                Text(line, color = Color.White, fontSize = if (rating) 15.sp else 13.sp,
                    fontWeight = if (rating) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = TextStyle(shadow = Shadow(color = Color.Black.copy(alpha = 0.85f), blurRadius = 5f)))
            }
        }
    }
}

@Composable
internal fun SeekPreview(label: String, modifier: Modifier = Modifier) {
    Text(label, modifier.background(Color.Black.copy(alpha = 0.72f), androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
        .padding(horizontal = 20.dp, vertical = 12.dp), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
}
