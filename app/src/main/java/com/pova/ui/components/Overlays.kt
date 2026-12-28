package com.pova.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.pova.ui.theme.LocalPovaColors
import com.pova.ui.theme.PovaDisplayFont
import com.pova.ui.theme.PovaMotion
import com.pova.ui.theme.PovaShape
import com.pova.ui.theme.PovaSpace
import com.pova.ui.theme.PovaTextSize
import kotlinx.coroutines.launch

/**
 * Sheets, menus and questions shown above the pages. They live in the app's own window, because glass
 * can only bend what is drawn in the window it is in.
 */
class Overlays {
    internal class Entry(val content: @Composable () -> Unit)
    internal val open = mutableStateListOf<Entry>()
    val isEmpty get() = open.isEmpty()
}

val LocalOverlays = staticCompositionLocalOf<Overlays?> { null }

/** Where the overlays appear. Goes last in the window's root box, outside [behindGlass]. */
@Composable
fun OverlayHost(overlays: Overlays) {
    overlays.open.forEach { entry -> key(entry) { HoldsFocus { entry.content() } } }
}

/** With a keyboard, the selection starts in here and stays inside until this closes. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun HoldsFocus(content: @Composable () -> Unit) {
    val focus = remember { FocusRequester() }
    Box(Modifier.fillMaxSize().focusRequester(focus).focusProperties { exit = { FocusRequester.Cancel } }.focusGroup()) { content() }
    // With a finger this would only open the keyboard for the first text field.
    val input = androidx.compose.ui.platform.LocalInputModeManager.current
    LaunchedEffect(Unit) { if (input.inputMode == androidx.compose.ui.input.InputMode.Keyboard) runCatching { focus.requestFocus() } }
}

@Composable
private fun Overlay(content: @Composable () -> Unit) {
    val host = LocalOverlays.current
    val current by rememberUpdatedState(content)
    val backdrop = LocalGlassBackdrop.current
    if (host == null) {
        current()
        return
    }
    DisposableEffect(host) {
        // Over video there is no backdrop, also for what opens from there.
        val entry = Overlays.Entry { CompositionLocalProvider(LocalGlassBackdrop provides backdrop) { current() } }
        host.open.add(entry)
        onDispose { host.open.remove(entry) }
    }
}

@Composable
private fun Modifier.silentClick(onClick: () -> Unit) =
    // Not a place for a keyboard to stop: Back would only move onto it instead of closing.
    focusProperties { canFocus = false }.clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick)

/** A sheet from the bottom. Drag it down, tap beside it or go back to close it. */
@Composable
fun GlassSheet(
    onDismiss: () -> Unit,
    name: String,
    dense: Boolean = true,
    dragToClose: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) = Overlay {
    val scope = rememberCoroutineScope()
    val shown = remember { Animatable(0f) }
    val drag = remember { Animatable(0f) }
    var height by remember { mutableFloatStateOf(1f) }
    val dismiss by rememberUpdatedState(onDismiss)
    fun close() = scope.launch {
        shown.animateTo(0f, tween(190, easing = PovaMotion.ease))
        dismiss()
    }
    fun settle(speed: Float) {
        if (drag.value > height * 0.28f || (speed > 1_800f && drag.value > 0f)) close()
        else scope.launch { drag.animateTo(0f, tween(220, easing = PovaMotion.ease)) }
    }
    LaunchedEffect(Unit) { shown.animateTo(1f, tween(300, easing = PovaMotion.ease)) }
    BackHandler { close() }
    val pull = remember {
        object : NestedScrollConnection {
            /** This finger is scrolling the list. Reaching its top must not close the sheet; a new pull does. */
            private var isScrolling = false
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (drag.value <= 0f || available.y >= 0f) return Offset.Zero
                val used = maxOf(available.y, -drag.value)
                scope.launch { drag.snapTo(drag.value + used) }
                return Offset(0f, used)
            }
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                if (consumed.y != 0f) isScrolling = true
                if (available.y <= 0f || isScrolling) return Offset.Zero
                scope.launch { drag.snapTo(drag.value + available.y) }
                return Offset(0f, available.y)
            }
            override suspend fun onPreFling(available: Velocity): Velocity {
                isScrolling = false
                if (drag.value <= 0f) return Velocity.Zero
                settle(available.y)
                return available
            }
        }
    }
    val handle = rememberDraggableState { dy -> scope.launch { drag.snapTo((drag.value + dy).coerceAtLeast(0f)) } }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = shown.value }.background(Color.Black.copy(alpha = 0.56f)).silentClick { close() })
        Column(
            Modifier
                .statusBarsPadding()
                .padding(top = PovaSpace.large)
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .onSizeChanged { height = it.height.toFloat() }
                .graphicsLayer { translationY = size.height * (1f - shown.value) + drag.value }
                .glass(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), dense)
                .silentClick {}
                .semantics { paneTitle = name }
                .then(if (dragToClose) Modifier.nestedScroll(pull) else Modifier)
                // Its content ends above the phone's own buttons.
                .navigationBarsPadding()
                .imePadding(),
        ) {
            if (dragToClose) {
                Box(
                    Modifier.fillMaxWidth().draggable(handle, Orientation.Vertical, onDragStopped = { settle(it) }).padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) { Box(Modifier.size(38.dp, 4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.30f))) }
            }
            CompositionLocalProvider(LocalContentColor provides Color.White) { content() }
        }
    }
}

/** A box in the middle of the screen. */
@Composable
fun GlassDialog(onDismiss: () -> Unit, name: String, content: @Composable ColumnScope.() -> Unit) = Overlay {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, tween(220, easing = PovaMotion.ease)) }
    BackHandler { onDismiss() }
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = shown.value }.background(Color.Black.copy(alpha = 0.60f)).silentClick(onDismiss).navigationBarsPadding().imePadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .padding(28.dp)
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .graphicsLayer { val s = 0.94f + 0.06f * shown.value; scaleX = s; scaleY = s }
                .glass(RoundedCornerShape(26.dp), dense = true)
                .silentClick {}
                .semantics { paneTitle = name }
                .verticalScroll(rememberScrollState())
                .padding(22.dp),
            Arrangement.spacedBy(PovaSpace.medium),
        ) {
            Text(name, color = Color.White, style = MaterialTheme.typography.titleLarge, fontFamily = PovaDisplayFont)
            content()
        }
    }
}

@Composable
fun GlassQuestion(
    title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit, risky: Boolean = true, dismiss: String = "Cancel",
) = GlassDialog(onDismiss, title) {
    Text(text, color = Color.White.copy(alpha = 0.80f), style = MaterialTheme.typography.bodyLarge)
    DialogButtons(confirm, onConfirm, onDismiss, risky = risky, dismiss = dismiss)
}

/** Cancel, or another word for leaving it, and the button that does it. */
@Composable
fun DialogButtons(confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit, risky: Boolean = false, enabled: Boolean = true, dismiss: String = "Cancel") {
    val c = LocalPovaColors.current
    Row(Modifier.fillMaxWidth().padding(top = PovaSpace.small), Arrangement.spacedBy(PovaSpace.small)) {
        @Composable
        fun choice(label: String, color: Color, fill: Modifier, on: Boolean, onClick: () -> Unit) = Box(
            Modifier.weight(1f).clip(CircleShape).then(fill).clickable(enabled = on, onClick = onClick).padding(vertical = PovaSpace.medium),
            contentAlignment = Alignment.Center,
        ) { Text(label, color = color.copy(alpha = if (on) 1f else 0.4f), fontSize = PovaTextSize.strong, fontWeight = FontWeight.Bold, maxLines = 1) }
        choice(dismiss, Color.White, Modifier.pane(CircleShape), true, onDismiss)
        if (risky) choice(confirm, Color(0xFFFF9C9C), Modifier.background(Color(0xFFF87171).copy(alpha = 0.20f)), enabled, onConfirm)
        else choice(confirm, if (enabled) c.onAccent else Color.White, if (enabled) Modifier.accentFill() else Modifier.pane(CircleShape), enabled, onConfirm)
    }
}

/** A menu below the box it is in, or above when there is no room. */
@Composable
fun <T> BoxScope.GlassMenu(
    expanded: Boolean, onDismiss: () -> Unit, options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit,
) {
    var anchor by remember { mutableStateOf(Rect.Zero) }
    Spacer(Modifier.matchParentSize().onGloballyPositioned { anchor = it.boundsInRoot() })
    if (!expanded) return
    val c = LocalPovaColors.current
    Overlay {
        val shown = remember { Animatable(0f) }
        LaunchedEffect(Unit) { shown.animateTo(1f, tween(170, easing = PovaMotion.ease)) }
        BackHandler { onDismiss() }
        val gap = with(LocalDensity.current) { 8.dp.roundToPx() }
        Box(Modifier.fillMaxSize().silentClick(onDismiss).statusBarsPadding().navigationBarsPadding()) {
            Column(
                Modifier
                    .layout { measurable, limits ->
                        val menu = measurable.measure(limits.copy(minWidth = 0, minHeight = 0, maxHeight = minOf(limits.maxHeight - gap * 2, 380.dp.roundToPx())))
                        layout(limits.maxWidth, limits.maxHeight) {
                            // The anchor is measured from the window's edge, this box starts below the status bar.
                            val origin = coordinates?.let { it.boundsInRoot().topLeft } ?: Offset.Zero
                            val left = (anchor.left - origin.x).toInt()
                            val below = (anchor.bottom - origin.y).toInt() + gap / 2
                            val above = (anchor.top - origin.y).toInt() - menu.height - gap / 2
                            val y = if (below + menu.height <= limits.maxHeight - gap || above < gap) below else above
                            menu.place(
                                left.coerceIn(gap, maxOf(gap, limits.maxWidth - menu.width - gap)),
                                y.coerceIn(gap, maxOf(gap, limits.maxHeight - menu.height - gap)),
                            )
                        }
                    }
                    .graphicsLayer { alpha = shown.value }
                    .width(androidx.compose.foundation.layout.IntrinsicSize.Max)
                    .widthIn(min = 168.dp, max = 300.dp)
                    .glass(RoundedCornerShape(20.dp), dense = true)
                    .silentClick {}
                    .verticalScroll(rememberScrollState())
                    .padding(PovaSpace.tight),
            ) {
                options.forEach { option ->
                    val on = option == selected
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(PovaShape.control)
                            .background(if (on) c.accent.copy(alpha = 0.20f) else Color.Transparent)
                            .clickable { onSelect(option); onDismiss() }
                            .padding(horizontal = PovaSpace.medium, vertical = PovaSpace.medium),
                        Arrangement.spacedBy(PovaSpace.medium), Alignment.CenterVertically,
                    ) {
                        Text(
                            label(option), Modifier.weight(1f), color = if (on) c.accent else Color.White.copy(alpha = 0.92f),
                            fontSize = PovaTextSize.strong, fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        if (on) Icon(Icons.Rounded.Check, "Selected", tint = c.accent, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

/** A card in the middle of the screen, like the options of a title. It brings its own top. */
@Composable
fun GlassCard(onDismiss: () -> Unit, name: String, onBack: () -> Unit = onDismiss, content: @Composable ColumnScope.() -> Unit) = Overlay {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, tween(240, easing = PovaMotion.ease)) }
    BackHandler { onBack() }
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = shown.value }.background(Color.Black.copy(alpha = 0.60f)).silentClick(onDismiss)
            .statusBarsPadding().navigationBarsPadding().imePadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .padding(horizontal = 22.dp, vertical = 24.dp)
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .graphicsLayer { val s = 0.94f + 0.06f * shown.value; scaleX = s; scaleY = s }
                .glass(RoundedCornerShape(28.dp), dense = true)
                .silentClick {}
                .semantics { paneTitle = name },
        ) { CompositionLocalProvider(LocalContentColor provides Color.White) { content() } }
    }
}
