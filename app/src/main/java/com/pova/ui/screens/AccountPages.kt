package com.pova.ui.screens

import com.pova.ui.model.MainTab
import androidx.compose.material.icons.rounded.Download
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mail
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Text as NameText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pova.ui.BuildConfig
import com.pova.ui.R
import com.pova.ui.components.GlassDialog
import com.pova.ui.components.GlassRow
import com.pova.ui.components.Icon
import com.pova.ui.components.LocalIsTv
import com.pova.ui.components.MainButton
import com.pova.ui.components.SegmentTrack
import com.pova.ui.components.SerifName
import com.pova.ui.components.SerifTitle
import com.pova.ui.components.Text
import com.pova.ui.components.cardRim
import com.pova.ui.components.pane
import com.pova.ui.data.Lang
import com.pova.ui.model.PovaAppState
import com.pova.ui.theme.LocalPovaColors
import com.pova.ui.theme.PovaBodyFont
import com.pova.ui.theme.PovaSpace
import com.pova.ui.theme.PovaTextSize

private enum class Way(val label: String, val title: String) { SIGN_UP("Sign up", "Create your account"), LOG_IN("Log in", "Welcome back") }

/** Scenes drawn for pova. Another one each time the page opens. */
private val scenes = listOf(
    R.drawable.scene_harbour, R.drawable.scene_space, R.drawable.scene_reef, R.drawable.scene_forest,
    R.drawable.scene_dunes, R.drawable.scene_road, R.drawable.scene_city, R.drawable.scene_rose,
)

/** Sign up and log in on one glass card, over a film scene that fades into the page. */
@Composable
fun AccountScreen(state: PovaAppState, scene: Int? = null, onDone: () -> Unit) {
    val account = state.account
    val without = { account.wasAsked(); account.problem = null; onDone() }
    val picture = rememberSaveable { scene ?: scenes.indices.random() }
    BackHandler { without() }
    val c = LocalPovaColors.current
    BoxWithConstraints(Modifier.fillMaxSize().background(c.background).pointerInput(Unit) {}) {
        val isWide = maxWidth > maxHeight && maxWidth >= 600.dp
        // Once is enough: a picture that never rests would keep the phone busy.
        val drift = remember { Animatable(0f) }
        LaunchedEffect(Unit) { drift.animateTo(1f, tween(26_000, easing = LinearEasing)) }
        val page = lerp(c.background, Color.Black, 0.25f)
        Box(if (isWide) Modifier.fillMaxSize().clipToBounds() else Modifier.fillMaxWidth().fillMaxHeight(0.62f).clipToBounds()) {
            Image(
                painterResource(scenes[picture % scenes.size]), null,
                Modifier.fillMaxSize().graphicsLayer { val move = drift.value; val s = 1.04f + 0.08f * move; scaleX = s; scaleY = s; translationX = size.width * 0.018f * (move - 0.5f) },
                contentScale = ContentScale.Crop,
            )
            Box(
                Modifier.fillMaxSize().background(
                    if (isWide) Brush.horizontalGradient(0f to Color.Black.copy(alpha = 0.10f), 0.42f to page.copy(alpha = 0.40f), 0.85f to page.copy(alpha = 0.94f))
                    else Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.34f), 0.30f to Color.Transparent, 0.52f to page.copy(alpha = 0.20f), 1f to page),
                ),
            )
        }
        if (!isWide) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.385f).background(page))
        val room = maxHeight
        if (isWide) Row(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().padding(horizontal = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f), Alignment.Center) { Sign(44) }
            Column(Modifier.widthIn(max = 420.dp).verticalScroll(rememberScrollState()).padding(vertical = PovaSpace.large)) { EntryCard(state, onDone, without) }
        } else BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            // The card sits at the bottom. When the keyboard leaves no room, the page scrolls.
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(horizontal = PovaSpace.large),
                Arrangement.SpaceBetween, Alignment.CenterHorizontally,
            ) {
                Box(Modifier.height((room * 0.28f).coerceAtLeast(96.dp)), Alignment.Center) { Sign(38) }
                Column(Modifier.widthIn(max = 460.dp).padding(bottom = PovaSpace.large)) { EntryCard(state, onDone, without) }
            }
        }
    }
}

@Composable
private fun Sign(size: Int) = Row(horizontalArrangement = Arrangement.spacedBy(PovaSpace.small), verticalAlignment = Alignment.CenterVertically) {
    Image(painterResource(R.drawable.pova_logo), null, Modifier.size(size.dp))
    NameText(
        buildAnnotatedString { append("POVA"); withStyle(SpanStyle(color = Color(0xFFE50914))) { append(".") } },
        color = Color.White, fontSize = (size * 0.66f).sp, fontFamily = PovaBodyFont, fontWeight = FontWeight.ExtraBold, letterSpacing = (size * 0.12f).sp,
    )
}

@Composable
private fun EntryCard(state: PovaAppState, onDone: () -> Unit, without: () -> Unit) {
    val c = LocalPovaColors.current
    val account = state.account
    var way by rememberSaveable { mutableStateOf(Way.LOG_IN) }
    var forgot by rememberSaveable { mutableStateOf(false) }
    var email by rememberSaveable { mutableStateOf("") }
    // Never written down, not even while the phone is turned.
    var password by remember { mutableStateOf("") }
    val go = {
        when {
            forgot -> account.sendPasswordEmail(email) { forgot = false }
            way == Way.SIGN_UP -> account.signUp(email, password, onDone)
            else -> account.logIn(email, password, onDone)
        }
    }
    val fill = lerp(c.glassTint, Color.Black, 0.10f)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Brush.verticalGradient(listOf(fill.copy(alpha = 0.72f), fill.copy(alpha = 0.92f)))).border(1.dp, cardRim, RoundedCornerShape(30.dp)).padding(PovaSpace.roomy),
        Arrangement.spacedBy(PovaSpace.medium),
    ) {
        if (!forgot) SegmentTrack(Way.entries, way, { it.label }) { way = it; account.problem = null }
        SerifTitle(if (forgot) "New password" else way.title, Modifier.padding(top = PovaSpace.micro), size = 26.sp)
        if (forgot) Text("We send you an email with a link to choose a new one.", color = Color.White.copy(alpha = 0.76f), fontSize = PovaTextSize.body, lineHeight = 20.sp)
        EntryField("Email", email, Icons.Rounded.Mail, KeyboardType.Email, last = forgot, go) { email = it }
        if (!forgot) EntryField("Password", password, Icons.Rounded.Lock, KeyboardType.Password, last = true, go) { password = it }
        account.problem?.let {
            Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = Color(0xFFFFB3A8), fontSize = PovaTextSize.body, lineHeight = 19.sp)
        }
        if (!forgot && way == Way.LOG_IN) Row(Modifier.fillMaxWidth(), Arrangement.End) {
            Text(
                "Forgot password?", Modifier.clip(CircleShape).clickable { forgot = true; account.problem = null }.padding(horizontal = PovaSpace.small, vertical = PovaSpace.small),
                color = c.accent, fontSize = PovaTextSize.body, fontWeight = FontWeight.SemiBold,
            )
        }
        if (!forgot && way == Way.SIGN_UP) Text("At least 8 characters", color = Color.White.copy(alpha = 0.62f), fontSize = PovaTextSize.small)
        MainButton(if (account.isBusy) "One moment…" else if (forgot) "Send email" else way.label, Modifier.fillMaxWidth(), icon = null, height = 52.dp) { go() }
        Row(
            Modifier.fillMaxWidth().height(50.dp).pane(CircleShape).clickable { if (forgot) { forgot = false; account.problem = null } else without() }.padding(horizontal = PovaSpace.medium),
            Arrangement.Center, Alignment.CenterVertically,
        ) { Text(if (forgot) "Back" else "Use without an account", color = Color.White, fontSize = PovaTextSize.strong, fontWeight = FontWeight.SemiBold, maxLines = 1) }
        if (way == Way.SIGN_UP && !forgot) PrivacyLink(state)
    }
}

@Composable
private fun openPrivacy(state: PovaAppState): () -> Unit {
    val context = LocalContext.current
    return { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.PRIVACY_URL))) }.onFailure { state.toastMessage = BuildConfig.PRIVACY_URL } }
}

@Composable
private fun PrivacyLink(state: PovaAppState) {
    if (BuildConfig.PRIVACY_URL.isBlank()) return
    Text(
        "What pova keeps about you", Modifier.fillMaxWidth().clip(CircleShape).clickable(onClick = openPrivacy(state)).padding(PovaSpace.small),
        color = Color.White.copy(alpha = 0.72f), fontSize = PovaTextSize.small, textAlign = TextAlign.Center,
    )
}

/** Up and down go to the next field. Some remotes would only move the cursor. */
@Composable
private fun Modifier.leavesWithRemote(hasEye: Boolean): Modifier {
    val focus = LocalFocusManager.current
    return onPreviewKeyEvent {
        val way = when (it.key) { Key.DirectionDown -> FocusDirection.Down; Key.DirectionUp -> FocusDirection.Up; Key.DirectionRight -> FocusDirection.Right.takeIf { hasEye }; else -> null }
        way != null && it.type == KeyEventType.KeyDown && focus.moveFocus(way)
    }
}

/** An icon, a small name and what was typed. */
@Composable
internal fun EntryField(label: String, value: String, icon: ImageVector, type: KeyboardType, last: Boolean, onGo: () -> Unit, onChange: (String) -> Unit) {
    val c = LocalPovaColors.current
    val isSecret = type == KeyboardType.Password
    var open by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(18.dp)
    val name = Lang.t(label)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 58.dp).clip(shape).background(Color.White.copy(alpha = 0.10f))
            .border(if (focused) 2.dp else 1.dp, if (focused) c.accent else Color.White.copy(alpha = 0.18f), shape).padding(start = PovaSpace.roomy, end = PovaSpace.hair),
        Arrangement.spacedBy(PovaSpace.medium), Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = if (value.isEmpty()) Color.White.copy(alpha = 0.70f) else c.accent, modifier = Modifier.size(20.dp))
        BasicTextField(
            value, onChange, Modifier.weight(1f).leavesWithRemote(isSecret && LocalIsTv.current).padding(vertical = PovaSpace.small).onFocusChanged { focused = it.isFocused }.semantics { contentDescription = name },
            singleLine = true, cursorBrush = SolidColor(c.accent),
            textStyle = TextStyle(color = Color.White, fontSize = PovaTextSize.strong, fontFamily = PovaBodyFont, fontWeight = FontWeight.SemiBold),
            visualTransformation = if (isSecret && !open) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = type, imeAction = if (last) ImeAction.Done else ImeAction.Next, autoCorrectEnabled = false),
            keyboardActions = if (last) KeyboardActions(onDone = { onGo() }) else KeyboardActions.Default,
            decorationBox = { field ->
                val small = focused || value.isNotEmpty()
                Column(verticalArrangement = Arrangement.spacedBy(PovaSpace.micro, Alignment.CenterVertically)) {
                    if (small) Text(label, color = Color.White.copy(alpha = 0.66f), fontSize = PovaTextSize.label)
                    Box { if (!small) Text(label, color = Color.White.copy(alpha = 0.66f), fontSize = PovaTextSize.strong); field() }
                }
            },
        )
        if (isSecret) Box(Modifier.size(48.dp).clip(CircleShape).clickable { open = !open }, Alignment.Center) {
            Icon(if (open) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (open) "Hide password" else "Show password", tint = Color.White.copy(alpha = 0.70f), modifier = Modifier.size(21.dp))
        }
    }
}

/** The account in Settings: what it keeps, and the ways out. */
@Composable
internal fun AccountPage(state: PovaAppState) = Column(verticalArrangement = Arrangement.spacedBy(PovaSpace.medium)) {
    val account = state.account
    val email = account.email
    var deleting by remember { mutableStateOf(false) }
    CentreCard {
        BigSign(if (email == null) Icons.Rounded.CloudOff else Icons.Rounded.CloudDone)
        if (email == null) {
            Heading("The same on all your devices")
            Words("With a free account, your lists and your place in each film follow you to a new phone.")
            MainButton("Sign up or log in", Modifier.fillMaxWidth(), icon = null) { account.problem = null; state.showAuth = true }
        } else {
            SerifName(email, size = 21.sp, lines = 2, align = TextAlign.Center)
            if (account.lastSync > 0L) Words("Last synced " + android.text.format.DateUtils.getRelativeTimeSpanString(account.lastSync).toString())
            account.problem?.let { Words(it) }
            MainButton(if (account.isBusy) "Syncing…" else "Sync now", Modifier.fillMaxWidth(), Icons.Rounded.Sync) { account.syncNow() }
        }
    }
    val library = { shelf: String -> { state.settingsSubRoute = null; state.librarySubTab = shelf; state.currentTab = MainTab.LIBRARY } }
    val people = { state.settingsSubRoute = "profiles" }
    GroupTitle("What it keeps")
    GlassGroup(
        { GlassRow("Profiles", "Names, colours and drawn pictures", Icons.Rounded.Group, people) },
        { GlassRow("Your library", "Saved, watched, your lists and your place in each title", Icons.Rounded.BookmarkBorder, library("Saved")) },
    )
    GroupTitle("What stays on this device")
    GlassGroup(
        { GlassRow("Sources", "Add them once on each device", Icons.Rounded.Extension, { state.settingsSubRoute = "discovery" }) },
        { GlassRow("Photos and PINs", "Your own photos and the PIN of each profile", Icons.Rounded.Lock, people) },
        { GlassRow("Downloads", "Offline films and episodes", Icons.Rounded.Download, library("Downloads")) },
        if (BuildConfig.PRIVACY_URL.isBlank()) null else ({ GlassRow("What pova keeps about you", BuildConfig.PRIVACY_URL.removePrefix("https://"), Icons.Rounded.PrivacyTip, openPrivacy(state)) }),
    )
    if (email != null) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(PovaSpace.small, Alignment.CenterHorizontally)) {
            GlassPill("Log out") { account.logOut() }
            GlassPill("Delete account", danger = true) { account.problem = null; deleting = true }
        }
    }
    if (deleting) DeleteAccount(state) { deleting = false; account.problem = null }
}

@Composable
private fun DeleteAccount(state: PovaAppState, close: () -> Unit) = GlassDialog(close, "Delete account") {
    var password by remember { mutableStateOf("") }
    val account = state.account
    Text("Everything kept online is deleted for good. What is on this device stays. Type your password to go on.", color = Color.White.copy(alpha = 0.76f), fontSize = PovaTextSize.body, lineHeight = 20.sp)
    val go = { if (password.isNotEmpty()) account.delete(password, close) }
    EntryField("Password", password, Icons.Rounded.Lock, KeyboardType.Password, last = true, go) { password = it }
    account.problem?.let { Text(it, color = Color(0xFFFFB3A8), fontSize = PovaTextSize.body) }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(PovaSpace.small, Alignment.CenterHorizontally)) {
        GlassPill("Keep it") { close() }
        GlassPill(if (account.isBusy) "One moment…" else "Delete for good", danger = true) { go() }
    }
}
