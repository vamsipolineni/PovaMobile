package com.pova.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.ManageAccounts
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Text as NameText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.pova.ui.components.GlassCard
import com.pova.ui.components.GlassRow
import com.pova.ui.components.Icon
import com.pova.ui.components.LocalIsTv
import com.pova.ui.components.MainButton
import com.pova.ui.components.PovaSwitch
import com.pova.ui.components.ProfileCircle
import com.pova.ui.components.look
import com.pova.ui.components.RealPosterImage
import com.pova.ui.components.RoundButton
import com.pova.ui.components.RowLine
import com.pova.ui.components.SerifName
import com.pova.ui.components.SerifTitle
import com.pova.ui.components.Text
import com.pova.ui.components.pane
import com.pova.ui.components.softened
import com.pova.ui.model.MainTab
import com.pova.ui.model.PovaAppState
import com.pova.ui.theme.LocalPovaColors
import com.pova.ui.theme.PovaShape
import com.pova.ui.theme.PovaSpace
import com.pova.ui.theme.PovaTextSize
import kotlinx.coroutines.delay

/** What the circle on Home opens: who is watching, the others, and their pages. */
@Composable
internal fun ProfilePopup(state: PovaAppState, startWithRows: Boolean = false) {
    var editing by remember { mutableStateOf(startWithRows) }
    val close = { state.showQuickProfile = false }
    GlassCard(close, "Profile", onBack = { if (editing && !startWithRows) editing = false else close() }) {
        Box {
            Box(
                Modifier.matchParentSize().background(
                    Brush.verticalGradient(0f to state.activeProfile.look.softened().copy(alpha = 0.92f), 0.38f to state.activeProfile.look.softened().copy(alpha = 0f)),
                ),
            )
            if (editing) HomeRowsEditor(state, onBack = { if (startWithRows) close() else editing = false }) else Who(state, close) { editing = true }
        }
    }
}

@Composable
private fun Who(state: PovaAppState, close: () -> Unit, editRows: () -> Unit) {
    val me = state.activeProfile
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = PovaSpace.roomy).padding(top = 36.dp, bottom = PovaSpace.roomy),
        Arrangement.spacedBy(PovaSpace.large), Alignment.CenterHorizontally,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            ProfileCircle(me, 92.dp)
            SerifName(me.name, Modifier.padding(top = PovaSpace.snug), size = PovaTextSize.heading)
            Text("Watching now", color = Color.White.copy(alpha = 0.70f), fontSize = PovaTextSize.small)
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(PovaSpace.roomy)) {
            state.profiles.filter { it.id != me.id }.forEach { person ->
                Person(person.name, { close(); state.switchTo(person) { state.toastMessage = "Switched to ${person.name}" } }) { ProfileCircle(person, 54.dp) }
            }
            Person(null, { close(); state.afterPin { state.showAddProfile = true } }) {
                Box(Modifier.size(54.dp).pane(CircleShape), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Add, null, tint = Color.White, modifier = Modifier.size(24.dp)) }
            }
        }
        Column(Modifier.pane(PovaShape.card)) {
            val rows = homeRowChoices(state)
            val showing = rows.count { state.isHomeRowVisible(it.key) }
            GlassRow("Edit Home rows", "$showing of ${rows.size} rows showing", Icons.Rounded.Tune, editRows)
            RowLine()
            GlassRow("Manage profiles", "Names, pictures, PIN", Icons.Rounded.ManageAccounts, {
                close()
                state.afterPin {
                    state.currentTab = MainTab.SETTINGS
                    state.settingsSubRoute = "profiles"
                }
            })
            RowLine()
            GlassRow("My Downloads", "Offline films and episodes", Icons.Rounded.Download, {
                close()
                state.currentTab = MainTab.LIBRARY
                state.librarySubTab = "Downloads"
            })
        }
    }
}

@Composable
private fun Person(name: String?, onClick: () -> Unit, circle: @Composable () -> Unit) {
    Column(
        Modifier.clip(PovaShape.control).clickable(onClick = onClick).padding(PovaSpace.hair).width(62.dp),
        Arrangement.spacedBy(PovaSpace.tight), Alignment.CenterHorizontally,
    ) {
        circle()
        if (name == null) Text("Add", color = Color.White.copy(alpha = 0.80f), fontSize = PovaTextSize.small)
        else NameText(name, color = Color.White.copy(alpha = 0.80f), fontSize = PovaTextSize.small, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

internal class HomeRowChoice(val key: String, val name: String, val note: String, val pictures: List<String?>)

@Composable
internal fun homeRowChoices(state: PovaAppState): List<HomeRowChoice> = remember(state.catalogRows.toList(), state.continueWatching.toList(), state.catalog.extras.streaming, state.catalog.extras.listRows) {
    fun pictures(items: List<com.pova.ui.data.CatalogItem>) = items.mapNotNull { it.posterUrl ?: it.backgroundUrl }.take(2)
    buildList {
        add(HomeRowChoice("premiere_mosaic", "Because you watched…", "Picked for you", pictures(state.catalogRows.flatMap { it.items }.drop(2))))
        add(HomeRowChoice("cw_row", "Continue Watching", "Pick up again", pictures(state.continueWatching)))
        add(HomeRowChoice("gilded_chart", "Daily Top 10", "Popular today", pictures(state.catalog.extras.daily)))
        if (state.catalog.extras.streaming.isNotEmpty()) add(HomeRowChoice("streaming_today", "Popular on streaming today", "By service", pictures(state.catalog.extras.streaming.first().titles)))
        state.catalog.extras.listRows.forEach { add(HomeRowChoice(it.key, it.title, "MDBList", pictures(it.items))) }
        state.catalogRows.forEach { row ->
            val series = row.items.firstOrNull()?.isSeries == true
            add(HomeRowChoice(row.key, row.title.substringAfterLast(" · ").trim().ifBlank { row.title }, if (series) "Series row" else "Film row", pictures(row.items)))
        }
    }
}

/** The same editor on a card of its own, opened from Layout. */
@Composable
internal fun HomeRowsCard(state: PovaAppState, onClose: () -> Unit) = GlassCard(onClose, "Edit Home rows") { HomeRowsEditor(state, onClose) }

/** Show, hide and move the rows of Home. A finger drags them; a remote gets buttons. */
@Composable
private fun HomeRowsEditor(state: PovaAppState, onBack: () -> Unit) {
    val choices = homeRowChoices(state).associateBy { it.key }
    val all = choices.keys.toList()
    val order = state.orderedHomeRowKeys(all)
    val currentOrder by rememberUpdatedState(order)
    val list = rememberLazyListState()
    val isTv = LocalIsTv.current
    var dragged by remember { mutableStateOf<String?>(null) }
    var shift by remember { mutableFloatStateOf(0f) }

    fun settle() {
        val key = dragged ?: return
        val shown = list.layoutInfo.visibleItemsInfo
        val me = shown.firstOrNull { it.key == key } ?: return
        val middle = me.offset + shift + me.size / 2f
        val next = shown.firstOrNull { it.index == me.index + 1 }
        val before = shown.firstOrNull { it.index == me.index - 1 }
        if (next != null && middle > next.offset + next.size / 2f) {
            state.moveHomeRow(key, 1, all); shift -= next.size
        } else if (before != null && middle < before.offset + before.size / 2f) {
            state.moveHomeRow(key, -1, all); shift += before.size
        }
    }
    // Held near an end, the list runs on underneath.
    LaunchedEffect(dragged) {
        while (dragged != null) {
            val info = list.layoutInfo
            val me = info.visibleItemsInfo.firstOrNull { it.key == dragged }
            if (me != null) {
                val top = me.offset + shift
                val step = when {
                    top < info.viewportStartOffset -> -14f
                    top + me.size > info.viewportEndOffset -> 14f
                    else -> 0f
                }
                if (step != 0f) { shift += list.scrollBy(step); settle() }
            }
            delay(16)
        }
    }
    Column(Modifier.fillMaxWidth().padding(PovaSpace.roomy), Arrangement.spacedBy(PovaSpace.roomy)) {
        Row(horizontalArrangement = Arrangement.spacedBy(PovaSpace.medium), verticalAlignment = Alignment.CenterVertically) {
            RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onClick = onBack)
            Column(Modifier.weight(1f)) {
                SerifTitle("Edit Home rows")
                Text(if (isTv) "Move with the arrows. Switch off to hide" else "Drag to move. Switch off to hide", color = Color.White.copy(alpha = 0.74f), fontSize = PovaTextSize.small)
            }
        }
        LazyColumn(Modifier.weight(1f, fill = false).fillMaxWidth().pane(PovaShape.card), list) {
            items(order, key = { it }) { key ->
                val row = choices[key] ?: return@items
                val on = state.isHomeRowVisible(key)
                val lifted = dragged == key
                Row(
                    Modifier
                        .then(if (lifted) Modifier else Modifier.animateItem())
                        .zIndex(if (lifted) 1f else 0f)
                        .graphicsLayer { if (lifted) { translationY = shift; scaleX = 1.02f; scaleY = 1.02f } }
                        .then(if (lifted) Modifier.background(LocalPovaColors.current.glassTint, PovaShape.control).pane(PovaShape.control) else Modifier)
                        .fillMaxWidth()
                        .semantics {
                            customActions = listOf(
                                CustomAccessibilityAction("Move up") { state.moveHomeRow(key, -1, all); true },
                                CustomAccessibilityAction("Move down") { state.moveHomeRow(key, 1, all); true },
                            )
                        }
                        .padding(start = PovaSpace.medium, end = PovaSpace.tight, top = PovaSpace.snug, bottom = PovaSpace.snug),
                    Arrangement.spacedBy(PovaSpace.snug), Alignment.CenterVertically,
                ) {
                    PictureStack(row.pictures, Modifier.graphicsLayer { alpha = if (on) 1f else 0.4f })
                    Column(Modifier.weight(1f).graphicsLayer { alpha = if (on) 1f else 0.5f }) {
                        Text(row.name, color = Color.White, fontSize = PovaTextSize.body, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(row.note, color = Color.White.copy(alpha = 0.66f), fontSize = PovaTextSize.label, maxLines = 1)
                    }
                    PovaSwitch(on, { state.toggleHomeRowVisible(key) })
                    if (isTv) {
                        RoundButton(Icons.Rounded.KeyboardArrowUp, "Move up", size = 32.dp) { state.moveHomeRow(key, -1, all) }
                        RoundButton(Icons.Rounded.KeyboardArrowDown, "Move down", size = 32.dp) { state.moveHomeRow(key, 1, all) }
                    } else {
                        Box(
                            Modifier.size(40.dp, 44.dp).pointerInput(key) {
                                detectDragGestures(
                                    onDragStart = { dragged = key; shift = 0f },
                                    onDragEnd = { dragged = null; shift = 0f },
                                    onDragCancel = { dragged = null; shift = 0f },
                                ) { touch, amount ->
                                    touch.consume()
                                    if (key in currentOrder) { shift += amount.y; settle() }
                                }
                            },
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Rounded.DragHandle, "Drag to move", tint = Color.White.copy(alpha = 0.62f), modifier = Modifier.size(22.dp)) }
                    }
                }
            }
        }
        MainButton("Done", Modifier.fillMaxWidth(), icon = null) { state.toastMessage = "Home row layout saved"; onBack() }
    }
}

/** Two small posters, one peeking out behind the other. */
@Composable
private fun PictureStack(pictures: List<String?>, modifier: Modifier = Modifier) {
    Box(modifier.size(40.dp, 44.dp)) {
        val shape = RoundedCornerShape(8.dp)
        pictures.getOrNull(1)?.let { RealPosterImage(it, "", Modifier.offset(x = 9.dp, y = 4.dp).size(28.dp, 36.dp).graphicsLayer { rotationZ = 7f }.clip(shape)) }
        RealPosterImage(pictures.firstOrNull(), "", Modifier.size(32.dp, 42.dp).clip(shape))
    }
}
