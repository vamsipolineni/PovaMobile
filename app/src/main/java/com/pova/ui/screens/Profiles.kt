package com.pova.ui.screens

import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.animation.animateColorAsState
import androidx.compose.runtime.State
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.toArgb
import com.pova.ui.components.look
import com.pova.ui.theme.PovaLook
import com.pova.ui.theme.pageTones
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.pova.ui.components.Icon
import com.pova.ui.components.PovaButton
import androidx.compose.ui.unit.sp
import com.pova.ui.R
import com.pova.ui.components.GlassDialog
import com.pova.ui.components.GlassQuestion
import com.pova.ui.components.GlassRow
import com.pova.ui.components.LocalIsTv
import com.pova.ui.components.MainButton
import com.pova.ui.components.PictureButton
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.layout.ContentScale
import com.pova.ui.components.SegmentTrack
import androidx.compose.material.icons.rounded.PhotoCamera
import com.pova.ui.components.PictureKind
import com.pova.ui.components.ProfileCircle
import com.pova.ui.components.ProfilePhoto
import com.pova.ui.components.ProfilePicture
import com.pova.ui.components.SerifName
import com.pova.ui.components.SerifTitle
import com.pova.ui.components.Text
import com.pova.ui.components.fieldColors
import com.pova.ui.components.pictureCard
import com.pova.ui.components.profileFill
import com.pova.ui.components.softened
import com.pova.ui.model.PovaAppState
import com.pova.ui.model.UserProfile
import com.pova.ui.theme.LocalPovaColors
import com.pova.ui.theme.PovaSpace
import com.pova.ui.theme.PovaTextSize
import kotlinx.coroutines.launch

internal val profileColours = listOf(0xFFF59E0B, 0xFFE8604C, 0xFFE0559A, 0xFFA855F7, 0xFF5B6CF0, 0xFF3B82F6, 0xFF14B8A6, 0xFF48B861).map { Color(it) }

/** How long the last one has before they go in by themselves. */
private const val WAIT_NS = 10_000_000_000L

/** The colours of the first screen. With the Artwork theme they come from the picture of [person], in the other themes from the theme. */
@Composable
internal fun whoColour(person: UserProfile): State<Color> {
    val c = LocalPovaColors.current
    return animateColorAsState(if (c.look == PovaLook.ARTWORK) person.look.softened() else c.accent, tween(420), label = "whose colour")
}

/** Strong enough for a line or a dot on a dark page. */
internal fun Color.asLine(): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(toArgb(), hsv)
    hsv[1] = hsv[1].coerceAtMost(0.62f)
    hsv[2] = hsv[2].coerceAtLeast(0.86f)
    return Color(android.graphics.Color.HSVToColor(hsv))
}

/** The background of the first screen. [colour] is read while drawing, so that a fade builds nothing again. */
@Composable
internal fun Modifier.whoLight(colour: State<Color>): Modifier {
    val c = LocalPovaColors.current
    val byArtwork = c.look == PovaLook.ARTWORK
    return drawBehind {
        drawRect(if (byArtwork) pageTones(c.look, colour.value).second else c.background)
        drawRect(Brush.radialGradient(0f to (if (byArtwork) colour.value.copy(alpha = 0.72f) else colour.value.softened().copy(alpha = 0.40f)), 1f to Color.Transparent, center = Offset(size.width / 2, size.height * 0.12f), radius = maxOf(size.width * 0.9f, size.height * 0.6f)))
    }
}

/** A face, with a small lock when it takes a PIN. */
@Composable
internal fun LockedCircle(person: UserProfile, size: Dp, locked: Boolean, line: Color = LocalPovaColors.current.accent) = Box {
    ProfileCircle(person, size)
    if (locked) Box(
        Modifier.align(Alignment.BottomEnd).offset(size * 0.06f, size * 0.03f).size(size * 0.36f).clip(CircleShape).background(Color(0xFF101114))
            .border(1.5.dp, line, CircleShape),
        Alignment.Center,
    ) { Icon(Icons.Rounded.Lock, "Takes a PIN", tint = Color.White, modifier = Modifier.size(size * 0.18f)) }
}

/** Everybody at once. At the start the one who watched last goes in by themselves after ten seconds, unless somebody touches the screen. */
@Composable
fun WhoIsWatchingScreen(state: PovaAppState, onSelect: () -> Unit, onManage: () -> Unit) {
    val isTv = LocalIsTv.current
    val context = LocalContext.current
    val people = state.profiles
    val last = remember { people.firstOrNull { it.id == state.activeProfile.id } ?: people.first() }
    var chosen by remember { mutableStateOf<UserProfile?>(null) }
    // A remote shows who would be chosen.
    var pointed by remember { mutableStateOf<UserProfile?>(null) }
    val colour = whoColour(chosen ?: pointed ?: last)
    val shown = remember { Animatable(1f) }
    val start = remember { FocusRequester() }
    var counts by remember {
        // Ten seconds are not enough for somebody who has the names read out.
        val listens = context.getSystemService(android.view.accessibility.AccessibilityManager::class.java)?.isTouchExplorationEnabled == true
        mutableStateOf(state.shell.whoOpensItself && state.profilesModel.opensItself && people.size > 1 && !listens && state.opensFreely(last))
    }
    val waited = remember { mutableLongStateOf(0L) }
    val seconds by remember { derivedStateOf { ((WAIT_NS - waited.longValue + 999_999_999L) / 1_000_000_000L).coerceIn(1L, 10L) } }
    fun choose(person: UserProfile) {
        counts = false
        if (chosen == null) state.switchTo(person) { chosen = person }
    }
    LaunchedEffect(chosen) {
        if (chosen == null) return@LaunchedEffect
        shown.animateTo(0f, tween(260))
        onSelect()
    }
    if (isTv) LaunchedEffect(Unit) { runCatching { start.requestFocus() } }
    val lifecycle = LocalLifecycleOwner.current
    if (counts) LaunchedEffect(lifecycle) {
        // Counted by hand: it waits while pova is in the background, and phones without animations have ten seconds too.
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var before = withFrameNanos { it }
            while (waited.longValue < WAIT_NS) withFrameNanos { waited.longValue += (it - before).coerceIn(0L, 200_000_000L); before = it }
            choose(last)
        }
    }
    BoxWithConstraints(
        Modifier.fillMaxSize().graphicsLayer { alpha = shown.value }.whoLight(colour).clickable(enabled = false) {}
            // Any touch or button means that somebody is choosing.
            .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial); counts = false } }
            .onPreviewKeyEvent { if (it.type == KeyEventType.KeyDown) counts = false; false },
    ) {
        val isLow = maxHeight < 600.dp
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).statusBarsPadding().navigationBarsPadding().padding(vertical = if (isLow) 18.dp else 40.dp),
            Arrangement.spacedBy(if (isLow) PovaSpace.large else 44.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(PovaSpace.medium)) {
                Image(painterResource(R.drawable.pova_logo), "POVA", Modifier.size(48.dp))
                SerifTitle("Who's watching?", size = 32.sp)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (isLow) PovaSpace.medium else 26.dp)) {
                people.chunked(if (this@BoxWithConstraints.maxWidth > 560.dp) 4 else 2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(PovaSpace.small)) {
                        row.forEach { person ->
                            WhoFace(person, state.isLocked(person), { if (counts && person.id == last.id) waited.longValue / WAIT_NS.toFloat() else -1f }, { colour.value.asLine() }, (if (person.id == last.id) Modifier.focusRequester(start) else Modifier).onFocusChanged { if (isTv && it.isFocused) pointed = person }) { choose(person) }
                        }
                    }
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(PovaSpace.large)) {
                Text(if (counts) "${last.name} opens in $seconds s" else if (isTv) "Choose a face to start" else "Tap a face to start", color = Color.White.copy(alpha = 0.70f), fontSize = PovaTextSize.body)
                GlassPill("Manage profiles", Icons.Rounded.Edit) { counts = false; onManage() }
            }
        }
    }
}

/** [progress] is read while drawing, so that the line moves without building anything again. Below zero there is no line. */
@Composable
private fun WhoFace(person: UserProfile, locked: Boolean, progress: () -> Float, line: () -> Color, modifier: Modifier, onClick: () -> Unit) {
    val own = LocalPovaColors.current.run { if (look == PovaLook.ARTWORK) person.look.softened().asLine() else accent }
    Column(
        modifier.width(124.dp).clip(RoundedCornerShape(24.dp)).clickable(onClick = onClick).padding(vertical = PovaSpace.small),
        Arrangement.spacedBy(PovaSpace.small), Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(96.dp).drawBehind {
                val part = progress()
                if (part < 0f) return@drawBehind
                val wide = Stroke(3.dp.toPx(), cap = StrokeCap.Round)
                val edge = wide.width / 2
                val room = Size(size.width - wide.width, size.height - wide.width)
                drawCircle(Color.White.copy(alpha = 0.22f), room.width / 2, style = wide)
                drawArc(line(), -90f, 360f * part.coerceAtMost(1f), false, Offset(edge, edge), room, style = wide)
            },
            Alignment.Center,
        ) { LockedCircle(person, 80.dp, locked, own) }
        SerifName(person.name, Modifier.padding(horizontal = PovaSpace.tight), size = 18.sp, align = TextAlign.Center)
    }
}

/** Everybody on this device. A tap switches, the pencil changes. */
@Composable
internal fun ProfilesPage(state: PovaAppState) = Column(verticalArrangement = Arrangement.spacedBy(PovaSpace.medium)) {
    var editing by remember { mutableStateOf<UserProfile?>(null) }
    GlassGroup(*state.profiles.map { person ->
        @Composable {
            val now = person.id == state.activeProfile.id
            Row(
                Modifier.fillMaxWidth().clickable(enabled = !now) { state.switchTo(person) { state.toastMessage = "Switched to ${person.name}" } }
                    .padding(horizontal = PovaSpace.roomy, vertical = PovaSpace.medium),
                Arrangement.spacedBy(PovaSpace.roomy), Alignment.CenterVertically,
            ) {
                LockedCircle(person, 52.dp, state.isLocked(person))
                Column(Modifier.weight(1f), Arrangement.spacedBy(PovaSpace.micro)) {
                    SerifName(person.name, size = 18.sp)
                    Text(
                        listOfNotNull("Watching now".takeIf { now }, "Kids · only titles for children".takeIf { person.kids }, "Tap to switch".takeIf { !now && !person.kids }).joinToString(" · "),
                        color = Color.White.copy(alpha = 0.66f), fontSize = PovaTextSize.small,
                    )
                }
                PictureButton(Icons.Rounded.Edit, "Edit ${person.name}") { if (now) editing = person else state.afterPinOf(person) { editing = person } }
            }
        }
    }.toTypedArray())
    GlassGroup({
        GlassRow("PIN for grown-ups", if (state.pin.isSet) "A PIN is set · Change it" else "Without one, kids can leave their profile", Icons.Rounded.Lock, state::chooseGrownUpsPin)
    }, {
        SwitchRow("Open the last profile by itself", "Ten seconds after pova starts. Never one with a PIN", state.profilesModel.opensItself, Icons.Rounded.Timer) { state.profilesModel.opensItself = it }
    })
    Column(Modifier.fillMaxWidth().pictureCard(RoundedCornerShape(24.dp)).padding(PovaSpace.large), Arrangement.spacedBy(PovaSpace.tight)) {
        SerifTitle("Kids profiles", size = 18.sp)
        Text(
            "They only show titles made for children. Leaving one needs your PIN. Hold a poster in your own profile to allow a title for kids.",
            color = Color.White.copy(alpha = 0.72f), fontSize = PovaTextSize.body, lineHeight = 19.sp,
        )
    }
    editing?.let { ProfileEditor(state, it) { editing = null } }
}

/** Name, picture and kids. Without a [profile] it makes a new one. */
@Composable
internal fun ProfileEditor(state: PovaAppState, profile: UserProfile?, onClose: () -> Unit) {
    var name by remember { mutableStateOf(profile?.name.orEmpty()) }
    // A new profile starts with a colour nobody has yet.
    var colour by remember { mutableStateOf(profile?.color ?: profileColours.firstOrNull { c -> state.profiles.none { it.color == c } } ?: profileColours.first()) }
    var kids by remember { mutableStateOf(profile?.kids ?: false) }
    var deleting by remember { mutableStateOf(false) }
    var picture by remember { mutableStateOf(profile?.picture.orEmpty()) }
    var kind by remember { mutableStateOf(ProfilePicture.of(picture)?.kind ?: if (ProfilePhoto.isPhoto(picture)) PictureKind.CHARACTERS else PictureKind.LETTER) }
    var photo by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    val context = LocalContext.current
    val isTv = LocalIsTv.current
    val scope = rememberCoroutineScope()
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { from ->
        if (from != null) scope.launch {
            photo = ProfilePhoto.read(context, from)
            if (photo != null) picture = ProfilePhoto.mark() else state.toastMessage = "This photo could not be opened"
        }
    }
    GlassDialog(onClose, if (profile == null) "New profile" else "Name and picture") {
        Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(PovaSpace.roomy), Alignment.CenterHorizontally) {
            ProfileCircle(UserProfile(profile?.id.orEmpty(), name, name.trim().take(1).uppercase().ifBlank { "?" }, colour, kids, picture), 92.dp, justPicked = photo)
            OutlinedTextField(
                name, { name = it.take(20) }, Modifier.fillMaxWidth().clip(CircleShape).background(Color.Black.copy(alpha = 0.22f)).border(1.dp, Color.White.copy(alpha = 0.10f), CircleShape),
                placeholder = { Text("Name", color = Color.White.copy(alpha = 0.45f)) }, singleLine = true, shape = CircleShape, colors = fieldColors(),
                textStyle = TextStyle(fontSize = PovaTextSize.title, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center),
            )
            SegmentTrack(PictureKind.entries, kind, { it.label }, textSize = PovaTextSize.label) { kind = it }
            if (kind == PictureKind.LETTER) {
                // Older profiles may have a colour that is not among these: it stays until another one is chosen.
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    profileColours.forEachIndexed { index, each ->
                        val on = each == colour
                        Box(
                            Modifier.size(33.dp).then(if (on) Modifier.border(2.dp, Color.White, CircleShape) else Modifier).padding(if (on) 4.dp else 1.dp).clip(CircleShape)
                                .background(each.profileFill()).clickable { colour = each; picture = "" }.semantics { contentDescription = "Colour ${index + 1}"; selected = on },
                        )
                    }
                }
                // Someone with a picture goes back to the letter by choosing a colour, or here.
                if (picture.isNotEmpty()) GlassPill("Use the letter") { picture = "" }
            } else Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(PovaSpace.medium)) {
                ProfilePicture.entries.filter { it.kind == kind }.chunked(4).forEach { four ->
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                        four.forEach { each ->
                            val on = each.key == picture
                            Image(
                                painterResource(each.image), each.label,
                                Modifier.size(62.dp).then(if (on) Modifier.border(3.dp, LocalPovaColors.current.accent, CircleShape) else Modifier).padding(if (on) 5.dp else 1.dp)
                                    .clip(CircleShape).selectable(on) { picture = each.key },
                                contentScale = ContentScale.Crop,
                            )
                        }
                    }
                }
            }
            // A television has no photos to choose from.
            if (!isTv) Box(Modifier.fillMaxWidth().pictureCard(RoundedCornerShape(20.dp))) {
                GlassRow("Your own photo", "Stays on this device", Icons.Rounded.PhotoCamera, { pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) })
            }
            Box(Modifier.fillMaxWidth().pictureCard(RoundedCornerShape(20.dp))) { SwitchRow("Kids profile", "Only titles for children", kids) { kids = it } }
            if (profile != null) Box(Modifier.fillMaxWidth().pictureCard(RoundedCornerShape(20.dp))) {
                val locked = state.isLocked(profile)
                GlassRow(
                    "Own PIN", if (locked) "Change it" else "Off · Everybody can open it", Icons.Rounded.Lock,
                    { state.afterPinOf(profile) { state.shell.choosingPinOf = profile } },
                    if (!locked) null else ({ PovaButton("Remove", main = false) { state.afterPinOf(profile) { state.profilesModel.lock(profile, null); state.toastMessage = "PIN removed" } } }),
                )
            }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(PovaSpace.small), Alignment.CenterVertically) {
                MainButton(if (profile == null) "Create profile" else "Save", Modifier.weight(1f), icon = null) {
                    if (state.profilesModel.save(profile, name, colour, kids, picture, photo.takeIf { ProfilePhoto.isPhoto(picture) })) {
                        // A kids profile is made by a grown-up, who still has to choose the PIN.
                        if (kids && !state.pin.isSet) state.chooseGrownUpsPin()
                        onClose()
                    }
                }
                if (profile != null && state.profiles.size > 1) PictureButton(Icons.Rounded.DeleteOutline, "Delete", size = 48.dp) { deleting = true }
            }
        }
    }
    if (deleting && profile != null) GlassQuestion("Delete ${profile.name}?", "This removes the profile with its saved titles, lists and progress.", "Delete", {
        deleting = false
        onClose()
        state.deleteProfile(profile)
    }, { deleting = false })
}
