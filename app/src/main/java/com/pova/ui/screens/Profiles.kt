package com.pova.ui.screens

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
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
import com.pova.ui.components.look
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
import kotlin.math.absoluteValue

internal val profileColours = listOf(0xFFF59E0B, 0xFFE8604C, 0xFFE0559A, 0xFFA855F7, 0xFF5B6CF0, 0xFF3B82F6, 0xFF14B8A6, 0xFF48B861).map { Color(it) }

/** One person at a time, in the light of their colour. */
@Composable
fun WhoIsWatchingScreen(state: PovaAppState, onSelect: () -> Unit, onManage: () -> Unit) {
    val c = LocalPovaColors.current
    val isTv = LocalIsTv.current
    val scope = rememberCoroutineScope()
    val people = state.profiles
    val pager = rememberPagerState(people.indexOfFirst { it.id == state.activeProfile.id }.coerceAtLeast(0)) { people.size }
    val person = people.getOrNull(pager.currentPage) ?: people.first()
    var chosen by remember { mutableStateOf<UserProfile?>(null) }
    val shown = remember { Animatable(1f) }
    val start = remember { FocusRequester() }
    LaunchedEffect(chosen) {
        if (chosen == null) return@LaunchedEffect
        shown.animateTo(0f, tween(260))
        onSelect()
    }
    if (isTv) LaunchedEffect(Unit) { runCatching { start.requestFocus() } }
    val light by animateColorAsState(person.look.softened(), tween(380), label = "their colour")
    fun turn(by: Int): Boolean {
        val to = pager.currentPage + by
        if (to in people.indices) scope.launch { pager.animateScrollToPage(to) }
        return true
    }
    BoxWithConstraints(
        Modifier.fillMaxSize().graphicsLayer { alpha = shown.value }.background(c.background).drawBehind {
            drawRect(Brush.radialGradient(0f to light.copy(alpha = 0.62f), 1f to Color.Transparent, center = Offset(size.width / 2, size.height * 0.42f), radius = maxOf(size.width * 0.9f, size.height * 0.5f)))
        }.clickable(enabled = false) {},
        Alignment.Center,
    ) {
        // Low, wide screens such as a TV have less height for the circle.
        val circle = (maxHeight * 0.32f).coerceAtMost(220.dp).coerceAtMost(maxWidth * 0.56f)
        val side = (maxWidth - circle) / 2
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(vertical = if (maxHeight < 600.dp) 18.dp else 48.dp),
            Arrangement.SpaceEvenly, Alignment.CenterHorizontally,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(PovaSpace.medium)) {
                Image(painterResource(R.drawable.pova_logo), "POVA", Modifier.size(48.dp))
                SerifTitle("Who's watching?", size = 32.sp)
            }
            HorizontalPager(
                pager, Modifier.fillMaxWidth().height(circle + 16.dp), contentPadding = PaddingValues(horizontal = side), pageSize = PageSize.Fixed(circle),
                pageSpacing = 0.dp, beyondViewportPageCount = 1, userScrollEnabled = people.size > 1,
            ) { page ->
                val offset = { (pager.currentPage - page) + pager.currentPageOffsetFraction }
                val away = { offset().absoluteValue.coerceAtMost(1f) }
                // The neighbours come in from the side until half of them shows.
                val pull = (circle - circle / 2 - side).coerceAtLeast(0.dp)
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        val size = 1f - away() * 0.42f
                        scaleX = size
                        scaleY = size
                        alpha = 1f - away() * 0.45f
                        translationX = offset().coerceIn(-1f, 1f) * pull.toPx()
                    }.clip(CircleShape).then(if (isTv) Modifier else Modifier.clickable(onClickLabel = people[page].name) { scope.launch { pager.animateScrollToPage(page) } }),
                    Alignment.Center,
                ) { ProfileCircle(people[page], circle) }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(PovaSpace.hair)) {
                SerifName(person.name, Modifier.padding(horizontal = PovaSpace.page), size = 38.sp, align = TextAlign.Center)
                Text(
                    listOfNotNull("Kids".takeIf { person.kids }, (if (isTv) "Left or right to change" else "Swipe to change").takeIf { people.size > 1 }).joinToString(" · "),
                    color = Color.White.copy(alpha = 0.70f), fontSize = PovaTextSize.body,
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(PovaSpace.large)) {
                MainButton(
                    "Start watching",
                    Modifier.width(250.dp).focusRequester(start).then(
                        if (!isTv) Modifier else Modifier.onPreviewKeyEvent {
                            val key = it.nativeKeyEvent
                            val by = when (key.keyCode) {
                                android.view.KeyEvent.KEYCODE_DPAD_LEFT -> -1
                                android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> 1
                                else -> 0
                            }
                            if (by != 0 && key.action == android.view.KeyEvent.ACTION_DOWN) turn(by)
                            by != 0
                        },
                    ),
                    height = 52.dp,
                ) { if (chosen == null) state.switchTo(person) { chosen = person } }
                GlassPill("Manage profiles", Icons.Rounded.Edit, onClick = onManage)
            }
        }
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
                ProfileCircle(person, 52.dp)
                Column(Modifier.weight(1f), Arrangement.spacedBy(PovaSpace.micro)) {
                    SerifName(person.name, size = 18.sp)
                    Text(
                        listOfNotNull("Watching now".takeIf { now }, "Kids · only titles for children".takeIf { person.kids }, "Tap to switch".takeIf { !now && !person.kids }).joinToString(" · "),
                        color = Color.White.copy(alpha = 0.66f), fontSize = PovaTextSize.small,
                    )
                }
                PictureButton(Icons.Rounded.Edit, "Edit ${person.name}") { editing = person }
            }
        }
    }.toTypedArray())
    GlassGroup({
        GlassRow("PIN for grown-ups", if (state.pin.isSet) "A PIN is set · Change it" else "Without one, kids can leave their profile", Icons.Rounded.Lock, { state.shell.choosingPin = true })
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
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(PovaSpace.small), Alignment.CenterVertically) {
                MainButton(if (profile == null) "Create profile" else "Save", Modifier.weight(1f), icon = null) {
                    if (state.profilesModel.save(profile, name, colour, kids, picture, photo.takeIf { ProfilePhoto.isPhoto(picture) })) {
                        // A kids profile is made by a grown-up, who still has to choose the PIN.
                        if (kids && !state.pin.isSet) state.shell.choosingPin = true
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
