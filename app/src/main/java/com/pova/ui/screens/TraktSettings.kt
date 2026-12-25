package com.pova.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.sp
import com.pova.ui.components.GlassRow
import com.pova.ui.components.Icon
import com.pova.ui.components.MainButton
import com.pova.ui.components.ProfileCircle
import com.pova.ui.components.SerifName
import com.pova.ui.components.Text
import com.pova.ui.components.cardRim
import com.pova.ui.components.fieldColors
import com.pova.ui.components.pictureCard
import com.pova.ui.model.PovaAppState
import com.pova.ui.theme.LocalPovaColors
import com.pova.ui.theme.PovaDisplayFont
import com.pova.ui.theme.PovaSpace
import com.pova.ui.theme.PovaTextSize

/** Connects a Trakt account, or shows that it is connected. */
@Composable
internal fun TraktSettings(state: PovaAppState) {
    val trakt = state.trakt
    DisposableEffect(Unit) { onDispose { trakt.stopLinking() } }
    Column(verticalArrangement = Arrangement.spacedBy(PovaSpace.medium)) {
        val code = trakt.code
        when {
            trakt.isLinked -> Connected(state)
            code != null -> Connecting(state, code.userCode, code.url)
            else -> {
                CentreCard {
                    BigSign()
                    Heading("All your watching in one place")
                    Words("Trakt is a free website that remembers what you watched. pova sends what you finish and keeps Saved the same as your watchlist.")
                    if (trakt.hasKey) MainButton(if (trakt.isBusy) "Connecting…" else "Connect Trakt", Modifier.fillMaxWidth(), icon = null) { if (!trakt.isBusy) trakt.link() }
                }
                if (!trakt.isKeyBuiltIn) KeyCard(trakt.hasKey) { id, secret -> trakt.saveKey(id, secret); state.toastMessage = "Key saved" }
            }
        }
        trakt.problem?.let { Text(it, Modifier.fillMaxWidth(), color = Color(0xFFFF9C8F), fontSize = PovaTextSize.body, textAlign = TextAlign.Center) }
    }
}

@Composable
private fun Connected(state: PovaAppState) {
    val trakt = state.trakt
    CentreCard {
        BigSign()
        Heading("Connected")
        if (trakt.lastSync > 0L) Words("Last synced " + android.text.format.DateUtils.getRelativeTimeSpanString(trakt.lastSync).toString())
        MainButton(if (trakt.isBusy) "Syncing…" else "Sync now", Modifier.fillMaxWidth(), Icons.Rounded.Sync) { trakt.syncNow() }
    }
    val owner = state.profiles.firstOrNull { it.name == trakt.linkedName }
    GlassGroup(
        owner?.let {
            {
                Row(Modifier.fillMaxWidth().padding(horizontal = PovaSpace.roomy, vertical = PovaSpace.medium), Arrangement.spacedBy(PovaSpace.medium), Alignment.CenterVertically) {
                    ProfileCircle(it, 40.dp)
                    Column(Modifier.weight(1f), Arrangement.spacedBy(PovaSpace.micro)) {
                        Text("Used by ${it.name}", color = Color.White, fontSize = PovaTextSize.strong, fontWeight = FontWeight.SemiBold)
                        Text("Other profiles are not sent", color = Color.White.copy(alpha = 0.66f), fontSize = PovaTextSize.small)
                    }
                }
            }
        },
        { GlassRow("Watched", "Sent when you finish a title", Icons.Rounded.DoneAll) },
        { GlassRow("Saved", "Kept the same as your watchlist", Icons.Rounded.BookmarkBorder) },
    )
    SmallNote("Only titles with an IMDb number can be matched.")
    Row(Modifier.fillMaxWidth(), Arrangement.Center) { GlassPill("Disconnect", danger = true) { trakt.unlink() } }
}

@Composable
private fun Connecting(state: PovaAppState, code: String, url: String) {
    val c = LocalPovaColors.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    fun copy() { clipboard.setText(AnnotatedString(code)); state.toastMessage = "Code copied" }
    CentreCard {
        Words("On any device, open")
        SerifName("trakt.tv/activate", size = 24.sp, color = c.accent)
        Words("and type this code")
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
            code.forEach { letter ->
                Box(Modifier.weight(1f).height(50.dp).clip(RoundedCornerShape(11.dp)).background(Color.White.copy(alpha = 0.12f)).border(1.dp, cardRim, RoundedCornerShape(11.dp)), Alignment.Center) {
                    SerifName("$letter", size = 23.sp)
                }
            }
        }
        MainButton("Open Trakt", Modifier.fillMaxWidth(), icon = null) {
            copy()
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }.onFailure { state.toastMessage = "No browser found" }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(PovaSpace.small)) {
            GlassPill("Copy code") { copy() }
            GlassPill("Cancel") { state.trakt.stopLinking() }
        }
    }
    SmallNote("This page notices by itself when you are done.")
}

@Composable
internal fun CentreCard(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxWidth().pictureCard(RoundedCornerShape(26.dp)).padding(PovaSpace.page), Arrangement.spacedBy(PovaSpace.medium), Alignment.CenterHorizontally, content,
)

@Composable
internal fun BigSign(icon: ImageVector = Icons.Rounded.Sync) = Box(Modifier.size(78.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f)).border(1.dp, cardRim, CircleShape), Alignment.Center) {
    Icon(icon, null, tint = Color.White, modifier = Modifier.size(34.dp))
}

@Composable
internal fun Heading(text: String) = Text(
    text, color = Color.White, fontSize = 24.sp, lineHeight = 29.sp, fontFamily = PovaDisplayFont, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
)

@Composable
internal fun Words(text: String) = Text(text, color = Color.White.copy(alpha = 0.76f), fontSize = PovaTextSize.body, lineHeight = 20.sp, textAlign = TextAlign.Center)

@Composable
private fun KeyCard(hasKey: Boolean, onSave: (String, String) -> Unit) {
    var id by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    GroupTitle(if (hasKey) "Your key" else "First, your free key")
    Column(Modifier.fillMaxWidth().pictureCard(RoundedCornerShape(24.dp)).padding(PovaSpace.large), Arrangement.spacedBy(PovaSpace.medium)) {
        Text(
            if (hasKey) "A key is saved. Enter a new one to replace it."
            else "Make a free app at trakt.tv/oauth/applications, with urn:ietf:wg:oauth:2.0:oob as its redirect address, then copy its two codes here.",
            color = Color.White.copy(alpha = 0.76f), fontSize = PovaTextSize.body, lineHeight = 20.sp,
        )
        KeyField("Client ID", id, false) { id = it }
        KeyField("Client secret", secret, true) { secret = it }
        if (id.isNotBlank() && secret.isNotBlank()) MainButton("Save key", Modifier.fillMaxWidth(), icon = null) { onSave(id, secret); id = ""; secret = "" }
    }
    SmallNote("The key stays on this device.", Icons.Rounded.Lock)
}

@Composable
private fun KeyField(label: String, value: String, hidden: Boolean, onChange: (String) -> Unit) = OutlinedTextField(
    value, onChange, Modifier.fillMaxWidth().clip(CircleShape).background(Color.Black.copy(alpha = 0.22f)).border(1.dp, Color.White.copy(alpha = 0.10f), CircleShape), singleLine = true, shape = CircleShape,
    placeholder = { Text(label, color = Color.White.copy(alpha = 0.45f)) },
    visualTransformation = if (hidden) PasswordVisualTransformation() else VisualTransformation.None,
    colors = fieldColors(),
)
