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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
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
import com.pova.ui.data.AniListAccount
import com.pova.ui.data.hasName
import com.pova.ui.data.Site
import com.pova.ui.model.PovaAppState
import com.pova.ui.model.SyncViewModel
import com.pova.ui.theme.LocalPovaColors
import com.pova.ui.theme.PovaDisplayFont
import com.pova.ui.theme.PovaSpace
import com.pova.ui.theme.PovaTextSize

internal fun siteOf(route: String?): Site? = Site.entries.firstOrNull { it.key == route }

private val Site.colour get() = when (this) {
    Site.TRAKT -> Color(0xFFB3323A)
    Site.SIMKL -> Color(0xFF30343A)
    Site.ANILIST -> Color(0xFF2B6CB8)
}

/** The websites, and what they are told. */
@Composable
internal fun SyncPage(state: PovaAppState) = Column(verticalArrangement = Arrangement.spacedBy(PovaSpace.medium)) {
    val sync = state.sync
    GlassGroup(*sync.links.map<_, @Composable () -> Unit> { link -> { SiteRow(link) { state.settingsSubRoute = link.site.key } } }.toTypedArray())
    GroupTitle("What is sent")
    GlassGroup(
        { SwitchRow("Watched titles", "When you finish a film or an episode", sync.sendsWatched, Icons.Rounded.DoneAll) { sync.sendsWatched = it } },
        { SwitchRow("Saved titles", "Your watchlist there is kept the same", sync.sendsSaved, Icons.Rounded.BookmarkBorder) { sync.sendsSaved = it } },
    )
    val c = state.activeProfile
    GlassGroup({
        Row(Modifier.fillMaxWidth().padding(horizontal = PovaSpace.roomy, vertical = PovaSpace.medium), Arrangement.spacedBy(PovaSpace.medium), Alignment.CenterVertically) {
            ProfileCircle(c, 40.dp)
            Column(Modifier.weight(1f), Arrangement.spacedBy(PovaSpace.micro)) {
                Text("Only for ${c.name}", color = Color.White, fontSize = PovaTextSize.strong, fontWeight = FontWeight.SemiBold)
                Text("Every profile connects its own accounts", color = Color.White.copy(alpha = 0.66f), fontSize = PovaTextSize.small)
            }
        }
    })
}

@Composable
private fun SiteRow(link: SyncViewModel.SiteLink, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = PovaSpace.roomy, vertical = PovaSpace.medium),
    Arrangement.spacedBy(PovaSpace.medium), Alignment.CenterVertically,
) {
    SiteSign(link.site, 40.dp)
    Column(Modifier.weight(1f), Arrangement.spacedBy(PovaSpace.micro)) {
        Text(link.site.label, color = Color.White, fontSize = PovaTextSize.strong, fontWeight = FontWeight.SemiBold)
        Text(link.site.covers, color = Color.White.copy(alpha = 0.66f), fontSize = PovaTextSize.small)
    }
    Text(
        if (link.isLinked) "Connected" else if (link.hasEnded) "Connect again" else "Connect",
        color = if (link.isLinked) Color(0xFF5CC673) else Color.White, fontSize = PovaTextSize.body, fontWeight = FontWeight.SemiBold,
    )
}

@Composable
private fun SiteSign(site: Site, size: Dp) = Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(site.colour).border(1.dp, cardRim, RoundedCornerShape(size * 0.3f)), Alignment.Center) {
    SerifName(site.label.take(1), size = (size.value * 0.46f).sp)
}

/** Connects an account at one website, or shows that it is connected. */
@Composable
internal fun SitePage(state: PovaAppState, site: Site) {
    val link = state.sync.of(site)
    DisposableEffect(link) { onDispose { link.stopLinking() } }
    Column(verticalArrangement = Arrangement.spacedBy(PovaSpace.medium)) {
        val code = link.code
        when {
            link.isLinked -> Connected(state, link)
            code != null -> Connecting(state, link, code.userCode, code.url, code.direct)
            else -> {
                CentreCard {
                    SiteSign(site, 78.dp)
                    Heading(if (link.hasEnded) "Connect again" else "All your watching in one place")
                    Words(
                        when (site) {
                            Site.TRAKT -> "Trakt is a free website that remembers what you watched. pova sends what you finish and keeps Saved the same as your watchlist."
                            Site.SIMKL -> "SIMKL is a free website for films, series and anime. pova sends what you finish and keeps Saved the same as your Plan to Watch list."
                            Site.ANILIST -> "AniList is a free website for anime. pova sends the episodes you finish, and puts anime you save on your Planning list."
                        },
                    )
                    if (link.hasEnded) Words("The website asks for a new login. What you watched meanwhile is kept and sent then.")
                    if (link.hasKey && site != Site.ANILIST) MainButton(if (link.isBusy) "Connecting…" else "Connect ${site.label}", Modifier.fillMaxWidth(), icon = null) { if (!link.isBusy) link.link() }
                }
                if (link.hasKey && site == Site.ANILIST) PasteCode(state, link)
                if (!link.isKeyBuiltIn) KeyCard(site, link.hasKey) { id, secret -> link.saveKey(id, secret); state.toastMessage = "Key saved" }
            }
        }
        link.problem?.let { Text(it, Modifier.fillMaxWidth(), color = Color(0xFFFF9C8F), fontSize = PovaTextSize.body, textAlign = TextAlign.Center) }
    }
}

@Composable
private fun Connected(state: PovaAppState, link: SyncViewModel.SiteLink) {
    CentreCard {
        SiteSign(link.site, 78.dp)
        Heading("Connected")
        link.lastFate?.let { (fate, title) ->
            Words(when (fate) {
                AniListAccount.Fate.SENT -> "Last sent: $title"
                AniListAccount.Fate.THERE -> "Already on AniList: $title"
                AniListAccount.Fate.UNSURE -> "Not sent, because the season is not sure: $title"
                AniListAccount.Fate.NOT_ANIME -> "Not found as an anime: $title"
                AniListAccount.Fate.WAITS -> "Waiting to be sent: $title"
            })
        }
        if (link.lastSync > 0L) Words("Last synced " + android.text.format.DateUtils.getRelativeTimeSpanString(link.lastSync).toString())
        MainButton(if (link.isBusy) "Syncing…" else "Sync now", Modifier.fillMaxWidth(), Icons.Rounded.Sync) { link.syncNow() }
    }
    SmallNote(
        if (link.site == Site.ANILIST) "Only anime is sent. A saved series is added with its first season. AniList changes nothing in pova."
        else "Titles are matched by their IMDb number. If an add-on gives none, pova looks it up.",
    )
    if (link.isFull) SmallNote("Your Trakt list is full. Take some titles off it, and the others follow.")
    val left = state.sync.unmatched
    if (link.site != Site.ANILIST && state.sync.sendsSaved && link.lastSync > 0L && !link.isBusy && left.isNotEmpty()) {
        val names = left.filter { it.hasName }.take(5).joinToString(", ") { it.title }
        SmallNote(if (names.isEmpty()) "Some saved titles are not sent, because their add-on gives no name." else "Not sent, because it is not sure which titles these are: $names")
    }
    Row(Modifier.fillMaxWidth(), Arrangement.Center) { GlassPill("Disconnect", danger = true) { link.unlink() } }
}

private fun openPage(context: android.content.Context, state: PovaAppState, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }.onFailure { state.toastMessage = "No browser found" }
}

/** AniList shows a long code after its login page. It is copied from there. */
@Composable
private fun PasteCode(state: PovaAppState, link: SyncViewModel.SiteLink) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var code by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().pictureCard(RoundedCornerShape(24.dp)).padding(PovaSpace.large), Arrangement.spacedBy(PovaSpace.medium)) {
        Text("1. Open AniList, allow pova and copy the code it shows.", color = Color.White.copy(alpha = 0.76f), fontSize = PovaTextSize.body, lineHeight = 20.sp)
        MainButton("Open ${link.site.label}", Modifier.fillMaxWidth(), icon = null) { link.loginPage?.let { openPage(context, state, it) } }
        Text("2. Come back and paste it here.", color = Color.White.copy(alpha = 0.76f), fontSize = PovaTextSize.body, lineHeight = 20.sp)
        KeyField("The code", code, true) { code = it }
        if (code.isBlank()) Row(Modifier.fillMaxWidth(), Arrangement.Center) { GlassPill("Paste") { code = clipboard.getText()?.text.orEmpty().trim() } }
        else MainButton(if (link.isBusy) "Connecting…" else "Connect ${link.site.label}", Modifier.fillMaxWidth(), icon = null) { if (!link.isBusy) link.linkWith(code) }
    }
}

@Composable
private fun Connecting(state: PovaAppState, link: SyncViewModel.SiteLink, code: String, url: String, direct: String) {
    val c = LocalPovaColors.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    fun copy() { clipboard.setText(AnnotatedString(code)); state.toastMessage = "Code copied" }
    CentreCard {
        Words("On any device, open")
        SerifName(url.removePrefix("https://").removePrefix("www."), size = 24.sp, color = c.accent)
        Words("and type this code")
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
            code.forEach { letter ->
                if (letter == '-') Box(Modifier.height(50.dp), Alignment.Center) { SerifName("-", size = 23.sp) }
                else Box(Modifier.weight(1f).height(50.dp).clip(RoundedCornerShape(11.dp)).background(Color.White.copy(alpha = 0.12f)).border(1.dp, cardRim, RoundedCornerShape(11.dp)), Alignment.Center) {
                    SerifName("$letter", size = 23.sp)
                }
            }
        }
        MainButton("Open ${link.site.label}", Modifier.fillMaxWidth(), icon = null) {
            copy()
            openPage(context, state, direct)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(PovaSpace.small)) {
            GlassPill("Copy code") { copy() }
            GlassPill("Cancel") { link.stopLinking() }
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
private fun KeyCard(site: Site, hasKey: Boolean, onSave: (String, String) -> Unit) {
    var id by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    GroupTitle(if (hasKey) "Your key" else "First, your free key")
    Column(Modifier.fillMaxWidth().pictureCard(RoundedCornerShape(24.dp)).padding(PovaSpace.large), Arrangement.spacedBy(PovaSpace.medium)) {
        Text(
            if (hasKey) "A key is saved. Enter a new one to replace it."
            else when (site) {
                Site.TRAKT -> "Make a free app at app.trakt.tv/settings/apps/api, with urn:ietf:wg:oauth:2.0:oob as its redirect address, then copy its Client ID here. New apps have no secret."
                Site.SIMKL -> "Make a free app at simkl.com/settings/developer. Choose the type TV, devices & command line, then copy its Client ID here."
                Site.ANILIST -> "Make a free client at anilist.co/settings/developer, with https://anilist.co/api/v2/oauth/pin as its redirect address, then copy its ID here."
            },
            color = Color.White.copy(alpha = 0.76f), fontSize = PovaTextSize.body, lineHeight = 20.sp,
        )
        KeyField("Client ID", id, false) { id = it }
        if (site == Site.TRAKT) KeyField("Client secret (older apps only)", secret, true) { secret = it }
        if (id.isNotBlank()) MainButton("Save key", Modifier.fillMaxWidth(), icon = null) { onSave(id, secret); id = ""; secret = "" }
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
