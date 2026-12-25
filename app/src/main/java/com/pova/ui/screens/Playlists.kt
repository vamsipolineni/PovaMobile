package com.pova.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pova.ui.components.GlassMenu
import com.pova.ui.components.GlassQuestion
import com.pova.ui.components.Icon
import com.pova.ui.components.MainButton
import com.pova.ui.components.PovaButton
import com.pova.ui.components.PovaInfinityLoader
import com.pova.ui.components.RoundButton
import com.pova.ui.components.Text
import com.pova.ui.components.cardRim
import com.pova.ui.components.fieldColors
import com.pova.ui.components.pictureCard
import com.pova.ui.data.Playlist
import com.pova.ui.model.LiveViewModel
import com.pova.ui.model.MainTab
import com.pova.ui.model.PovaAppState
import com.pova.ui.theme.LocalPovaColors
import com.pova.ui.theme.PovaSpace
import com.pova.ui.theme.PovaTextSize

/** Settings → Sources → Live TV: add a playlist, and look after those that are there. */
internal fun LazyListScope.playlistsPage(state: PovaAppState) {
    item { SmallNote("Use a playlist you have the right to watch, for example from your TV provider.") }
    item { AddPlaylist(state) }
    if (state.live.playlists.isNotEmpty()) {
        item { GroupTitle("Your playlists") }
        item { GlassGroup(*state.live.playlists.map<Playlist, @Composable () -> Unit> { { PlaylistRow(state, it) } }.toTypedArray()) }
        if (state.showLiveTv) item { PovaButton("Watch Live TV", Modifier.fillMaxWidth(), main = false) { state.settingsSubRoute = null; state.currentTab = MainTab.LIVE } }
    }
}

@Composable
private fun Field(value: String, label: String, hint: String, isLink: Boolean, onChange: (String) -> Unit) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(PovaSpace.tight)) {
    // The name stands above: inside the field's own line it would push that line away from the glass behind it.
    Text(label, Modifier.padding(start = PovaSpace.tight), color = Color.White.copy(alpha = 0.62f), fontSize = PovaTextSize.small, fontWeight = FontWeight.SemiBold)
    OutlinedTextField(
        value, onChange,
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.Black.copy(alpha = 0.18f)).border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(16.dp)).semantics { contentDescription = label },
        placeholder = { Text(hint, color = Color.White.copy(alpha = 0.40f), fontSize = PovaTextSize.strong) },
        singleLine = true, shape = RoundedCornerShape(16.dp), colors = fieldColors(),
        keyboardOptions = if (isLink) KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false) else KeyboardOptions.Default,
    )
}

@Composable
private fun AddPlaylist(state: PovaAppState) {
    val live = state.live
    var name by rememberSaveable { mutableStateOf("") }
    var link by rememberSaveable { mutableStateOf("") }
    var guide by rememberSaveable { mutableStateOf("") }
    val clear = {
        name = ""; link = ""; guide = ""
        // Who adds channels wants to see them.
        if (!state.showLiveTv) { state.showLiveTv = true; state.persistPrefs() }
    }
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { file -> if (file != null) live.add(name, "", guide, file, clear) }
    Column(Modifier.fillMaxWidth().pictureCard(RoundedCornerShape(24.dp)).padding(PovaSpace.large), Arrangement.spacedBy(PovaSpace.medium)) {
        Field(name, "Name", "My TV", false) { name = it }
        Field(link, "Playlist link (M3U)", "https://", true) { link = it.trim(); live.problem = null }
        Field(guide, "TV guide link (optional)", "Found in the playlist", true) { guide = it.trim(); live.problem = null }
        live.problem?.let { Text(it, color = Color(0xFFFF9C9C), fontSize = PovaTextSize.body) }
        if (live.busy == LiveViewModel.NEW) Row(Modifier.fillMaxWidth().padding(vertical = PovaSpace.medium), Arrangement.spacedBy(PovaSpace.medium, Alignment.CenterHorizontally), Alignment.CenterVertically) {
            PovaInfinityLoader(width = 42.dp, height = 20.dp)
            Text("Loading channels…", color = Color.White.copy(alpha = 0.76f), fontSize = PovaTextSize.body)
        } else {
            MainButton("Add playlist", Modifier.fillMaxWidth(), icon = null) { live.add(name, link, guide, null, clear) }
            PovaButton("Choose a file instead", Modifier.fillMaxWidth(), main = false) {
                // Phones know this kind of file under many names, so all are offered; what is not a playlist is refused when it is read.
                runCatching { files.launch(arrayOf("*/*")) }.onFailure { live.problem = "No app to choose files with" }
            }
        }
    }
}

@Composable
private fun PlaylistRow(state: PovaAppState, playlist: Playlist) {
    val live = state.live
    val c = LocalPovaColors.current
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start = PovaSpace.roomy, end = PovaSpace.small, top = PovaSpace.medium, bottom = PovaSpace.medium), Arrangement.spacedBy(PovaSpace.medium), Alignment.CenterVertically) {
        Box(Modifier.size(52.dp, 42.dp).clip(RoundedCornerShape(9.dp)).background(c.accent.copy(alpha = 0.22f)).border(1.dp, cardRim, RoundedCornerShape(9.dp)), Alignment.Center) {
            Icon(Icons.Rounded.LiveTv, null, tint = c.accent, modifier = Modifier.size(22.dp))
        }
        Column(Modifier.weight(1f), Arrangement.spacedBy(PovaSpace.micro)) {
            NameText(playlist.name, color = Color.White, fontSize = PovaTextSize.strong, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${playlist.channels} channels · ${playlist.groups} groups", color = Color.White.copy(alpha = 0.66f), fontSize = PovaTextSize.small, maxLines = 1)
            val updated = remember(playlist.updatedAt) { android.text.format.DateUtils.formatDateTime(context, playlist.updatedAt, android.text.format.DateUtils.FORMAT_SHOW_DATE or android.text.format.DateUtils.FORMAT_SHOW_TIME or android.text.format.DateUtils.FORMAT_ABBREV_ALL) }
            Text(if (live.busy == playlist.id) "Updating…" else "Updated $updated", color = Color.White.copy(alpha = 0.50f), fontSize = PovaTextSize.small, maxLines = 1)
        }
        Box {
            RoundButton(Icons.Rounded.MoreVert, "Options") { menu = true }
            GlassMenu(menu, { menu = false }, listOf("Update now", "Remove"), "", { it }) { if (it == "Remove") asking = true else live.refresh(playlist) }
        }
    }
    if (asking) GlassQuestion("Remove this playlist?", "Its channels leave Live TV. You can add it again at any time.", "Remove", { asking = false; live.remove(playlist) }, { asking = false })
}
