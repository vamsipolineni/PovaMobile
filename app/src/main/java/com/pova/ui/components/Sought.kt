package com.pova.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import com.pova.ui.theme.LocalPovaColors

/** The row a search leads to. The first one with this title comes into view and lights up for a moment. */
@Stable
class Sought(val title: String) { var found by mutableStateOf(false) }

val LocalSought = compositionLocalOf<Sought?> { null }

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun Modifier.soughtAs(title: String): Modifier {
    val sought = LocalSought.current
    if (sought == null || sought.title != title) return this
    // Somebody else with the same name was first.
    val mine = remember(sought) { !sought.found.also { sought.found = true } }
    if (!mine) return this
    val view = remember { BringIntoViewRequester() }
    val light = remember { Animatable(0f) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val accent = LocalPovaColors.current.accent
    LaunchedEffect(sought) {
        androidx.compose.runtime.withFrameNanos { }
        // With room around it: the menu lies over the end of the page.
        view.bringIntoView(Rect(0f, -size.height * 1.5f, size.width.toFloat(), size.height * 4f))
        light.animateTo(0.34f, tween(220)); light.animateTo(0f, tween(1_400, delayMillis = 500))
    }
    return bringIntoViewRequester(view).onSizeChanged { size = it }.drawBehind { if (light.value > 0f) drawRect(accent, alpha = light.value) }
}
