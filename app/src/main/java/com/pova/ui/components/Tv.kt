package com.pova.ui.components

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.Indication
import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pova.ui.model.MainTab
import com.pova.ui.theme.LocalPovaColors
import com.pova.ui.theme.PovaShape
import com.pova.ui.theme.PovaSpace
import com.pova.ui.theme.PovaTextSize
import kotlinx.coroutines.launch

/** True on a television: a remote instead of a finger, and a screen that is always wide. */
val LocalIsTv = staticCompositionLocalOf { false }

/** The room the bar on the left takes. */
val TvRailSpace = 96.dp

/** Always so in the TV app. The phone app copes too, when somebody puts it on a television. */
fun isTelevision(context: Context): Boolean = com.pova.ui.BuildConfig.IS_TV ||
    context.getSystemService(UiModeManager::class.java)?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)

/** On a television, everything that can be chosen gets a bright ring while the remote is on it. */
@Composable
fun TvSupport(isTv: Boolean, content: @Composable () -> Unit) {
    if (isTv) CompositionLocalProvider(LocalIsTv provides true, LocalIndication provides FocusRing, content = content) else content()
}

/** A poster with its title below: on a television the ring goes around both, without touching the words. */
@Composable
fun posterIndication(corner: Dp = com.pova.ui.theme.CardCorner.poster): Indication = if (LocalIsTv.current) remember(corner) { Ring(5.dp, corner) } else LocalIndication.current

/** For a card that is rounder than most. */
@Composable
fun cardIndication(corner: Dp): Indication = if (LocalIsTv.current) remember(corner) { Ring(0.dp, corner) } else LocalIndication.current

private val FocusRing = Ring(0.dp)

private data class Ring(val outside: Dp, val corner: Dp = 16.dp) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = FocusRingNode(interactionSource, outside, corner)
}

private class FocusRingNode(private val source: InteractionSource, private val outside: Dp, private val corner: Dp) : Modifier.Node(), DrawModifierNode {
    private var focused = false

    override fun onAttach() {
        coroutineScope.launch {
            source.interactions.collect {
                when (it) {
                    is FocusInteraction.Focus -> focused = true
                    is FocusInteraction.Unfocus -> focused = false
                    else -> return@collect
                }
                invalidateDraw()
            }
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        if (!focused) return
        val line = 3.dp.toPx()
        // Buttons are round, cards are not.
        val out = outside.toPx()
        val radius = out + if (size.minDimension <= 72.dp.toPx()) size.minDimension / 2 else corner.toPx()
        val start = Offset(line / 2 - out, line / 2 - out)
        val room = Size(size.width + 2 * out - line, size.height + 2 * out - line)
        val corner = CornerRadius((radius - line / 2).coerceAtLeast(0f))
        drawRoundRect(Color.White.copy(alpha = 0.14f), start, room, corner)
        drawRoundRect(Color.White, start, room, corner, Stroke(line))
    }
}

/** The poster the remote was on, so coming back from a page ends up there again. */
private object LastPoster {
    var tag: String? = null
    /** Where to go when a pop-up closes. Kept apart, because the system moves on to some other poster first. */
    var returnTo: String? = null
    var recalls by androidx.compose.runtime.mutableIntStateOf(0)
}

/** After the options of a poster close, the remote is on that poster again. */
@Composable
fun ReturnToPosterWhenClosed() {
    if (LocalIsTv.current) androidx.compose.runtime.DisposableEffect(Unit) {
        val from = LastPoster.tag
        onDispose { LastPoster.returnTo = from; LastPoster.recalls++ }
    }
}

/** Remembers the place of a poster, and gives it what a long touch does: hold OK, or press Menu. */
@Composable
fun Modifier.tvPoster(tag: () -> String, onHold: () -> Unit): Modifier = if (LocalIsTv.current) remotePoster(tag(), onHold) else this

private fun Modifier.remotePoster(tag: String, onHold: () -> Unit): Modifier = composed {
    val focus = remember { FocusRequester() }
    val held = remember { booleanArrayOf(false) }
    LaunchedEffect(LastPoster.recalls) {
        if ((LastPoster.returnTo ?: LastPoster.tag) == tag) {
            withFrameNanos { }
            LastPoster.returnTo = null
            runCatching { focus.requestFocus() }
        }
    }
    focusRequester(focus).onFocusChanged { if (it.isFocused) LastPoster.tag = tag }.onPreviewKeyEvent { event ->
        val key = event.nativeKeyEvent
        val isOk = key.keyCode == android.view.KeyEvent.KEYCODE_DPAD_CENTER || key.keyCode == android.view.KeyEvent.KEYCODE_ENTER
        when {
            key.action == android.view.KeyEvent.ACTION_UP && isOk && held[0] -> { held[0] = false; true }
            key.action == android.view.KeyEvent.ACTION_DOWN && isOk && key.repeatCount > 0 -> {
                if (!held[0] && key.isLongPress) { held[0] = true; onHold() }
                true
            }
            key.action == android.view.KeyEvent.ACTION_UP && key.keyCode == android.view.KeyEvent.KEYCODE_MENU -> { onHold(); true }
            else -> false
        }
    }
}

/** The dock of a television: always there, on the left. */
@Composable
fun PovaSideRail(activeTab: MainTab, onSelect: (MainTab) -> Unit, modifier: Modifier = Modifier, atTabRoot: Boolean = true, showLive: Boolean = false) {
    val c = LocalPovaColors.current
    val first = remember { FocusRequester() }
    // Also when a page within a tab closes: back on the tab it belongs to.
    LaunchedEffect(atTabRoot) { if (atTabRoot) runCatching { first.requestFocus() } }
    Column(
        modifier.padding(start = PovaSpace.roomy).width(76.dp).glass(PovaShape.card).padding(PovaSpace.tight).focusGroup(),
        Arrangement.spacedBy(PovaSpace.tight), Alignment.CenterHorizontally,
    ) {
        listOfNotNull(
            MainTab.HOME to Icons.Rounded.Home, MainTab.SEARCH to Icons.Rounded.Search, if (showLive) MainTab.LIVE to Icons.Rounded.LiveTv else null,
            MainTab.LIBRARY to Icons.Rounded.Bookmarks, MainTab.SETTINGS to Icons.Rounded.Tune,
        ).forEach { (tab, icon) ->
            val on = tab == activeTab
            val ink = if (on) c.onAccent else Color.White.copy(alpha = 0.88f)
            Column(
                Modifier.fillMaxWidth().then(if (on) Modifier.focusRequester(first) else Modifier)
                    .clip(PovaShape.control).then(if (on) Modifier.accentFill() else Modifier)
                    .clickable { onSelect(tab) }.padding(vertical = PovaSpace.small),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(PovaSpace.micro),
            ) {
                Icon(icon, null, Modifier.size(22.dp), tint = ink)
                Text(tab.label, color = ink, fontSize = PovaTextSize.caption, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}
