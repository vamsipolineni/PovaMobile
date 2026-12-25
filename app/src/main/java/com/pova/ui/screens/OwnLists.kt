package com.pova.ui.screens

import androidx.compose.foundation.border
import androidx.compose.ui.graphics.graphicsLayer
import com.pova.ui.components.SerifName
import com.pova.ui.components.cardRim
import com.pova.ui.components.fieldColors
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import com.pova.ui.components.Icon
import androidx.compose.material3.OutlinedTextField
import com.pova.ui.components.Text
import androidx.compose.material3.Text as NameText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pova.ui.components.DialogButtons
import com.pova.ui.components.EmptyMessageCard
import com.pova.ui.components.GlassDialog
import com.pova.ui.components.GlassQuestion
import com.pova.ui.components.GlassSheet
import com.pova.ui.components.RealPosterImage
import com.pova.ui.components.RoundButton
import com.pova.ui.components.accentFill
import com.pova.ui.components.pane
import com.pova.ui.data.eachOnce
import com.pova.ui.data.CatalogItem
import com.pova.ui.model.OwnList
import com.pova.ui.model.PovaAppState
import com.pova.ui.theme.LocalPovaColors
import com.pova.ui.theme.PovaDisplayFont
import com.pova.ui.theme.PovaShape
import com.pova.ui.theme.PovaSpace
import com.pova.ui.theme.PovaTextSize

private fun countText(count: Int) = if (count == 1) "1 title" else "$count titles"

/** The Lists part of the Library: all lists, or one of them. */
@Composable
internal fun OwnLists(state: PovaAppState) {
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    var naming by remember { mutableStateOf(false) }
    val lists = state.library.lists
    val open = lists.firstOrNull { it.id == openId }
    if (open != null) {
        androidx.activity.compose.BackHandler { openId = null }
        OneList(state, open) { openId = null }
        return
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(156.dp),
        horizontalArrangement = Arrangement.spacedBy(PovaSpace.medium), verticalArrangement = Arrangement.spacedBy(PovaSpace.medium),
        contentPadding = PaddingValues(bottom = PovaSpace.dock),
    ) {
        items(lists, key = { it.id }) { list -> ListCard(list, state.itemsOf(list)) { openId = list.id } }
        if (!state.isKids) item(key = "new", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
            Row(
                Modifier.fillMaxWidth().pane(PovaShape.card).clickable { naming = true }.padding(vertical = PovaSpace.roomy),
                Arrangement.spacedBy(PovaSpace.small, Alignment.CenterHorizontally), Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Add, null, tint = LocalPovaColors.current.accent, modifier = Modifier.size(22.dp))
                Text(if (lists.isEmpty()) "New list, such as Weekend" else "New list", color = Color.White, fontSize = PovaTextSize.strong, fontWeight = FontWeight.Bold)
            }
        }
    }
    if (naming) NameDialog("New list", "", "Create", { naming = false }) { name -> if (state.library.createList(name) != null) naming = false }
}

@Composable
private fun ListCard(list: OwnList, items: List<CatalogItem>, onClick: () -> Unit) {
    val c = LocalPovaColors.current
    Column(
        Modifier.fillMaxWidth().pane(PovaShape.card).clickable(onClick = onClick).padding(horizontal = PovaSpace.snug, vertical = PovaSpace.roomy),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(136.dp, 112.dp), Alignment.Center) {
            if (items.isEmpty()) Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, null, tint = c.accent, modifier = Modifier.size(40.dp))
            // The first one lies on top, the others fan out behind it.
            else listOf(2, 1, 0).forEach { place ->
                val item = items.getOrNull(place) ?: return@forEach
                val side = when (place) { 0 -> 0f; 1 -> -1f; else -> 1f }
                RealPosterImage(
                    item.posterUrl ?: item.backgroundUrl, item.title,
                    Modifier.size(66.dp, 96.dp).graphicsLayer {
                        rotationZ = side * 13f
                        translationX = side * 30.dp.toPx()
                        translationY = if (place == 0) 0f else 5.dp.toPx()
                    }.clip(PovaShape.small).border(1.dp, cardRim, PovaShape.small),
                )
            }
        }
        SerifName(list.name, Modifier.padding(top = PovaSpace.small), size = PovaTextSize.title)
        Text(countText(items.size), color = c.textMuted, fontSize = PovaTextSize.small)
    }
}

@Composable
private fun OneList(state: PovaAppState, list: OwnList, onBack: () -> Unit) {
    val items = state.itemsOf(list)
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(PovaSpace.medium)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PovaSpace.small)) {
            RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onClick = onBack)
            Column(Modifier.weight(1f)) {
                NameText(list.name, color = Color.White, fontFamily = PovaDisplayFont, fontSize = PovaTextSize.heading, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(countText(items.size), color = LocalPovaColors.current.textMuted, fontSize = PovaTextSize.small)
            }
            if (!state.isKids) {
                RoundButton(Icons.Rounded.Edit, "Rename") { renaming = true }
                RoundButton(Icons.Rounded.DeleteOutline, "Delete list", tint = Color(0xFFF87171)) { deleting = true }
            }
        }
        if (items.isEmpty()) EmptyMessageCard("Nothing in this list yet", "Open a title and tap Lists, or hold a poster and choose Add to a list.", "")
        else LazyVerticalGrid(
            columns = GridCells.Adaptive(108.dp),
            horizontalArrangement = Arrangement.spacedBy(PovaSpace.snug), verticalArrangement = Arrangement.spacedBy(PovaSpace.roomy),
            contentPadding = PaddingValues(bottom = PovaSpace.dock),
        ) { items(items.eachOnce(), key = { "${it.type}:${it.id}" }) { PosterTile(state, it) } }
    }
    if (renaming) NameDialog("Rename list", list.name, "Save", { renaming = false }) { state.library.renameList(list, it); renaming = false }
    if (deleting) GlassQuestion(
        "Delete ${list.name}?", "The titles stay in pova, only the list goes away.", "Delete",
        onConfirm = { deleting = false; onBack(); state.library.deleteList(list) }, onDismiss = { deleting = false },
    )
}

@Composable
private fun NameDialog(title: String, start: String, confirm: String, onDismiss: () -> Unit, onName: (String) -> Unit) {
    var name by remember { mutableStateOf(start) }
    GlassDialog(onDismiss, title) {
        ListNameField(name, { name = it }) { if (name.isNotBlank()) onName(name) }
        DialogButtons(confirm, { onName(name) }, onDismiss, enabled = name.isNotBlank())
    }
}

@Composable
private fun ListNameField(name: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, onDone: () -> Unit) {
    val c = LocalPovaColors.current
    OutlinedTextField(
        name, onChange, modifier.fillMaxWidth().pane(CircleShape), singleLine = true, shape = CircleShape,
        placeholder = { Text("Name of the list", color = Color.White.copy(alpha = 0.45f)) },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { onDone() }),
        colors = fieldColors(),
    )
}

/** Puts one title on lists, or takes it off. */
@Composable
internal fun ListsSheet(state: PovaAppState, item: CatalogItem) {
    val c = LocalPovaColors.current
    var name by remember { mutableStateOf("") }
    fun create() {
        state.library.createList(name)?.let { state.library.toggleInList(it, item); name = "" }
    }
    GlassSheet({ state.shell.listsFor = null }, "Add to a list") {
        Column(Modifier.padding(horizontal = PovaSpace.page).padding(bottom = PovaSpace.roomy), Arrangement.spacedBy(PovaSpace.medium)) {
            Text("Add to a list", color = Color.White, fontFamily = PovaDisplayFont, fontSize = PovaTextSize.heading, fontWeight = FontWeight.SemiBold)
            NameText(item.title, color = c.textMuted, fontSize = PovaTextSize.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
            LazyColumn(Modifier.heightIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(PovaSpace.small)) {
                items(state.library.lists, key = { it.id }) { list ->
                    val on = state.library.isIn(list, item)
                    Row(
                        Modifier.fillMaxWidth().pane(PovaShape.control).clickable { state.library.toggleInList(list, item) }.padding(PovaSpace.medium),
                        Arrangement.spacedBy(PovaSpace.medium), Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            NameText(list.name, color = Color.White, fontSize = PovaTextSize.strong, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(countText(state.library.itemsOf(list).size), color = c.textMuted, fontSize = PovaTextSize.small)
                        }
                        Box(Modifier.size(26.dp).clip(CircleShape).then(if (on) Modifier.accentFill() else Modifier.background(Color.White.copy(alpha = 0.10f))), Alignment.Center) {
                            if (on) Icon(Icons.Rounded.Check, "On this list", tint = c.onAccent, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(PovaSpace.small), verticalAlignment = Alignment.CenterVertically) {
                ListNameField(name, { name = it }, Modifier.weight(1f)) { create() }
                RoundButton(Icons.Rounded.Add, "Create list", tint = c.accent, size = 48.dp) { create() }
            }
        }
    }
}
