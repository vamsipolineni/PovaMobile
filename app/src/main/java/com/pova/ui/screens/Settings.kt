@file:kotlin.OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.pova.ui.screens

import com.pova.ui.components.christmasSnow
import com.pova.ui.components.christmasLights
import com.pova.ui.components.LocalChristmas
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Widgets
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
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pova.ui.R
import com.pova.ui.components.GlassRow
import com.pova.ui.components.Icon
import com.pova.ui.components.MainButton
import com.pova.ui.components.OptPill
import com.pova.ui.components.PageTitle
import com.pova.ui.components.PovaButton
import com.pova.ui.components.PovaSwitch
import com.pova.ui.components.ProfileCircle
import com.pova.ui.components.RowLine
import com.pova.ui.components.ScreenTitle
import com.pova.ui.components.SerifName
import com.pova.ui.components.SerifTitle
import com.pova.ui.components.Text
import com.pova.ui.components.cardRim
import com.pova.ui.components.pane
import com.pova.ui.components.pictureCard
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import com.pova.ui.model.CardCorners
import com.pova.ui.model.HeroStyle
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import com.pova.ui.model.RowStyle
import com.pova.ui.model.PosterSize
import com.pova.ui.model.PovaAppState
import com.pova.ui.model.TopTenLook
import com.pova.ui.theme.LocalPovaColors
import com.pova.ui.theme.PovaMotion
import com.pova.ui.theme.PovaSpace
import com.pova.ui.theme.PovaTextSize
import com.pova.ui.theme.isWide
import com.pova.ui.theme.pageMargin
import kotlinx.coroutines.launch

/** Where Back leads from a settings page: null is the main one. */
internal fun settingsParent(route: String?): String? = when {
    route == "subtitles" -> "playback"
    route == "hero" -> "layout"
    siteOf(route) != null -> "sync"
    route == "top10" || route == "services" -> "extras"
    route == "extras" || route == "live" || route?.startsWith("addon:") == true -> "discovery"
    route?.startsWith("licence:") == true -> "licences"
    else -> null
}

private fun depth(route: String?): Int = if (route == null) 0 else 1 + depth(settingsParent(route))

@Composable
fun SettingsScreen(state: PovaAppState) = AnimatedContent(
    state.settingsSubRoute, transitionSpec = { if (depth(targetState) > depth(initialState)) PovaMotion.open() else PovaMotion.close() }, label = "settings page",
) { route -> if (route == null) SettingsHome(state) else SettingsPage(route, state) }

// ---- Pieces shared by the settings pages

/** Rows on one glass card, with a hairline between them. Rows that are null do not exist. */
@Composable
internal fun GlassGroup(vararg rows: (@Composable () -> Unit)?) = Column(Modifier.fillMaxWidth().pictureCard(RoundedCornerShape(24.dp))) {
    rows.filterNotNull().forEachIndexed { index, row ->
        if (index > 0) RowLine()
        row()
    }
}

@Composable
internal fun GroupTitle(text: String) = SerifTitle(text, Modifier.padding(start = 4.dp, top = PovaSpace.small), size = 18.sp)

/** The whole row is the switch, so there is one place to tap or to stop with a keyboard. */
@Composable
internal fun SwitchRow(title: String, note: String, checked: Boolean, icon: ImageVector? = null, onChange: (Boolean) -> Unit) = Box(
    Modifier.toggleable(checked, role = Role.Switch, onValueChange = onChange),
) {
    GlassRow(title, note, icon, end = { PovaSwitch(checked, onChange, Modifier.focusProperties { canFocus = false }.clearAndSetSemantics { }) })
}

@Composable
internal fun <T> ChoiceRow(title: String, options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) = Column(
    Modifier.fillMaxWidth().padding(horizontal = PovaSpace.roomy, vertical = PovaSpace.medium), Arrangement.spacedBy(PovaSpace.snug),
) {
    Text(title, color = Color.White, fontSize = PovaTextSize.strong, fontWeight = FontWeight.SemiBold)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(PovaSpace.small), verticalArrangement = Arrangement.spacedBy(PovaSpace.small)) {
        options.forEach { option -> OptPill(label(option), option == selected) { onSelect(option) } }
    }
}

@Composable
internal fun SmallNote(text: String, icon: ImageVector? = null) = Row(
    Modifier.fillMaxWidth().padding(horizontal = PovaSpace.small), Arrangement.spacedBy(PovaSpace.medium, Alignment.CenterHorizontally),
) {
    if (icon != null) Icon(icon, null, tint = LocalPovaColors.current.accent, modifier = Modifier.size(18.dp))
    Text(text, Modifier.weight(1f, fill = icon != null), color = Color.White.copy(alpha = 0.62f), fontSize = PovaTextSize.small, lineHeight = 17.sp, textAlign = if (icon == null) TextAlign.Center else TextAlign.Start)
}

@Composable
internal fun Scene(id: Int, modifier: Modifier) = Image(painterResource(id), null, modifier, contentScale = ContentScale.Crop)

@Composable
private fun Page(content: LazyListScope.() -> Unit) = LazyColumn(
    Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = pageMargin()),
    verticalArrangement = Arrangement.spacedBy(PovaSpace.medium), contentPadding = PaddingValues(top = PovaSpace.small, bottom = PovaSpace.dock), content = content,
)

// ---- The main page

@Composable
private fun SettingsHome(state: PovaAppState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val activity = androidx.activity.compose.LocalActivity.current
    val version = remember { com.pova.ui.data.AppUpdater.getCurrentVersion(context) }
    fun open(route: String): () -> Unit = { state.settingsSubRoute = route }
    Page {
        item { ScreenTitle("Settings", Modifier.fillMaxWidth().christmasLights(reach = pageMargin(), up = PovaSpace.small).padding(top = if (LocalChristmas.current.isOn) 18.dp else 0.dp)) }
        item { ProfileBand(state) }
        item {
            val addons = state.installedAddons.count { it.enabled }
            val people = state.profiles.size
            val tiles = listOf(
                Tile("Appearance", "Theme, language, glass", Icons.Rounded.Palette, open("appearance")),
                Tile("Layout", "Hero, rows and menu", Icons.Rounded.Widgets, open("layout")),
                Tile("Sources", if (addons == 1) "1 add-on on" else "$addons add-ons on", Icons.Rounded.Extension, open("discovery")),
                Tile("Playback", "Sound, subtitles", Icons.Rounded.PlayCircle, open("playback")),
                Tile("Profiles", (if (people == 1) "1 person" else "$people people") + if (state.pin.isSet) " · PIN is set" else "", Icons.Rounded.Group, open("profiles")),
                Tile("Your year", "A card to share", Icons.Rounded.Celebration, open("year")),
            )
            Column(verticalArrangement = Arrangement.spacedBy(PovaSpace.medium)) {
                tiles.chunked(if (isWide) 3 else 2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(PovaSpace.medium)) { row.forEach { TileCard(it, Modifier.weight(1f)) } }
                }
            }
        }
        item { GroupTitle("You") }
        item {
            GlassGroup(
                { GlassRow("Your profile", "Saved and watched", Icons.Rounded.Person, open("account")) },
                if (state.account.isReady) ({ GlassRow("Account", state.account.email ?: "Not logged in", Icons.Rounded.CloudQueue, open("login")) }) else null,
                { GlassRow("Keep in sync", state.sync.links.filter { it.isLinked }.joinToString { it.site.label }.ifEmpty { "Trakt, SIMKL and AniList" }, Icons.Rounded.Sync, open("sync")) },
            )
        }
        item { GroupTitle("Alerts and feel") }
        item {
            GlassGroup(
                {
                    SwitchRow("New episode alerts", "For series you saved", state.episodeAlerts, Icons.Rounded.Notifications) {
                        state.episodeAlerts = it
                        state.persistPrefs()
                        if (it) com.pova.ui.work.askToNotify(activity)
                    }
                },
                {
                    SwitchRow("Vibration", "A light tap on buttons", state.haptics, Icons.Rounded.Vibration) {
                        state.haptics = it
                        state.persistPrefs()
                        state.tap()
                    }
                },
            )
        }
        item { GroupTitle("App") }
        item {
            GlassGroup(
                {
                    GlassRow("Updates", "You have version $version", Icons.Rounded.SystemUpdate) {
                        PovaButton(if (state.isCheckingUpdate) "Checking…" else "Check", main = false) { scope.launch { state.checkForUpdates(version, manual = true) } }
                    }
                },
                {
                    SwitchRow("Test versions", "Get new things early", state.betaAccessEnabled, Icons.Rounded.Science) {
                        state.betaAccessEnabled = it
                        state.saveIntegrationPrefs()
                    }
                },
                { GlassRow("Backup & Restore", "Settings and library", Icons.Rounded.Backup, open("backup")) },
                { ClearCacheRow(state) },
                { GlassRow("Licences", "TMDB and open source", Icons.Rounded.Description, open("licences")) },
            )
        }
        item { Maker() }
    }
}

/** Shows how much is kept, and gives the space back. */
@Composable
private fun ClearCacheRow(state: PovaAppState) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var size by remember { mutableStateOf<Long?>(null) }
    var asking by remember { mutableStateOf(false) }
    var working by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { size = com.pova.ui.data.PhoneCache.size(context) }
    GlassRow("Clear cache", size?.let { "Using ${com.pova.ui.data.PhoneCache.label(it)}" } ?: "Pictures and logos", Icons.Rounded.CleaningServices) {
        PovaButton(if (working) "Clearing…" else "Clear", main = false) { if (!working) asking = true }
    }
    if (asking) com.pova.ui.components.GlassQuestion(
        "Clear cache?",
        "Pictures and logos load again the next time you see them. Your add-ons, library, progress, settings and downloads stay.",
        "Clear",
        {
            asking = false
            working = true
            scope.launch {
                com.pova.ui.data.PhoneCache.clear(context)
                state.details.forgetPages()
                com.pova.ui.components.GonePictures.forget()
                size = com.pova.ui.data.PhoneCache.size(context)
                working = false
                state.toastMessage = "Cache cleared"
            }
        },
        { asking = false }, risky = false,
    )
}

private class Tile(val title: String, val note: String, val icon: ImageVector, val onClick: () -> Unit)

@Composable
private fun TileCard(tile: Tile, modifier: Modifier) = Column(
    modifier.pictureCard(RoundedCornerShape(22.dp)).clickable(onClick = tile.onClick).padding(PovaSpace.roomy), Arrangement.spacedBy(PovaSpace.micro),
) {
    Box(Modifier.padding(bottom = PovaSpace.small).size(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.11f)), Alignment.Center) {
        Icon(tile.icon, null, tint = LocalPovaColors.current.accent, modifier = Modifier.size(21.dp))
    }
    Text(tile.title, color = Color.White, fontSize = PovaTextSize.strong, fontWeight = FontWeight.Bold)
    Text(tile.note, color = Color.White.copy(alpha = 0.66f), fontSize = PovaTextSize.small, maxLines = 2)
}

/** Everything this profile watched since counting began. */
@Composable
private fun hoursWatched(state: PovaAppState): Long {
    val id = state.activeProfile.id
    var time by remember(id) { mutableStateOf(0L) }
    LaunchedEffect(id) { time = state.storage.loadWatchTime().filter { it.profileId == id }.sumOf { it.watchedMs } }
    return time / 3_600_000L
}

@Composable
private fun ProfileBand(state: PovaAppState) {
    val profile = state.activeProfile
    val hours = hoursWatched(state)
    Row(
        Modifier.fillMaxWidth().pictureCard(RoundedCornerShape(24.dp)).christmasSnow(24.dp)
            .clickable { state.settingsSubRoute = "account" }.padding(PovaSpace.large),
        Arrangement.spacedBy(PovaSpace.roomy), Alignment.CenterVertically,
    ) {
        ProfileCircle(profile, 60.dp)
        Column(Modifier.weight(1f), Arrangement.spacedBy(PovaSpace.micro)) {
            SerifName(profile.name, size = 24.sp)
            val titles = state.watchedKeys.size
            Text(
                (if (titles == 1) "1 title" else "$titles titles") + if (hours > 0) " · " + (if (hours == 1L) "1 hour" else "$hours hours") else "",
                color = Color.White.copy(alpha = 0.86f), fontSize = PovaTextSize.small,
            )
        }
        PovaButton("Switch", main = false) { if (state.profiles.size > 1) { state.shell.whoOpensItself = false; state.showWhoWatching = true } else state.settingsSubRoute = "profiles" }
    }
}

@Composable
private fun Maker() = Column(
    Modifier.fillMaxWidth().padding(vertical = PovaSpace.roomy), Arrangement.spacedBy(PovaSpace.small), Alignment.CenterHorizontally,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(PovaSpace.small), verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(R.drawable.pova_logo), "POVA", Modifier.size(24.dp))
        Text(
            buildAnnotatedString { append("POVA"); withStyle(SpanStyle(color = Color(0xFFE50914))) { append(".") } },
            color = Color.White, fontSize = PovaTextSize.large, fontWeight = FontWeight.ExtraBold, letterSpacing = 3.5.sp,
        )
    }
    Text(
        buildAnnotatedString { append("Made by "); withStyle(SpanStyle(color = Color.White.copy(alpha = 0.88f), fontWeight = FontWeight.Bold)) { append("vamsipolineni") } },
        color = Color.White.copy(alpha = 0.56f), fontSize = PovaTextSize.small,
    )
}

// ---- The pages behind it

@Composable
private fun SettingsPage(route: String, state: PovaAppState) {
    val back = { state.settingsSubRoute = settingsParent(route) }
    val addon = if (route.startsWith("addon:")) state.installedAddons.firstOrNull { it.manifestUrl == route.removePrefix("addon:") } else null
    // An add-on that was just removed has no page any more.
    if (route.startsWith("addon:") && addon == null) LaunchedEffect(route) { state.settingsSubRoute = "discovery" }
    val licence = licences.firstOrNull { route == it.route }
    val licenceText = if (licence != null) licenceText(licence.files.asList()) else emptyList()
    Page {
        item {
            when {
                addon != null -> PageTitle(addon.name, back)
                licence != null -> PageTitle(licence.note, back)
                route == "profiles" -> Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(PovaSpace.small), Alignment.CenterVertically) {
                    PageTitle("Profiles", back, Modifier.weight(1f))
                    com.pova.ui.components.RoundButton(Icons.Rounded.Add, "Add profile", tint = LocalPovaColors.current.accent) { state.showAddProfile = true }
                }
                else -> PageTitle(
                    when (route) {
                        "appearance" -> "Appearance"
                        "layout" -> "Layout"
                        "hero" -> "Hero shows"
                        "discovery" -> "Sources"
                        "extras" -> "Extras"
                        "top10" -> "Daily Top 10"
                        "services" -> "Streaming services"
                        "live" -> "Add a playlist"
                        "subtitles" -> "Subtitles"
                        "account" -> "Your profile"
                        "year" -> "Your year"
                        "sync" -> "Keep in sync"
                        "trakt" -> "Trakt"
                        "simkl" -> "SIMKL"
                        "anilist" -> "AniList"
                        "login" -> "Account"
                        "backup" -> "Backup & Restore"
                        "licences" -> "Licences"
                        else -> "Playback"
                    }, back,
                )
            }
        }
        when {
            addon != null -> addonPage(addon, state)
            licence != null -> licencePage(licenceText)
            route == "licences" -> licencesPage(state)
            route == "appearance" -> item { Appearance(state) }
            route == "layout" -> layoutPage(state)
            route == "hero" -> item { HeroChoice(state) }
            route == "discovery" -> sourcesPage(state)
            route == "live" -> playlistsPage(state)
            route == "extras" -> item { Extras(state) }
            route == "top10" -> item { TopTenPage(state) }
            route == "services" -> item { ServicesPage(state) }
            route == "subtitles" -> item { SubtitlePage(state) }
            route == "account" -> item { ProfilePage(state) }
            route == "profiles" -> item { ProfilesPage(state) }
            route == "year" -> item { YearInPova(state) }
            route == "login" -> item { AccountPage(state) }
            route == "sync" -> item { SyncPage(state) }
            siteOf(route) != null -> item { SitePage(state, siteOf(route)!!) }
            route == "backup" -> item { BackupPage(state) }
            route == "playback" -> playbackPage(state)
        }
    }
}

private fun LazyListScope.layoutPage(state: PovaAppState) {
    item { GroupTitle("Hero") }
    item {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(PovaSpace.snug)) {
            HeroStyle.entries.forEach { style ->
                StylePicture(style.label, state.heroStyle == style, Modifier.weight(1f), { state.heroStyle = style; state.persistPrefs() }) { HeroDrawing(style) }
            }
        }
    }
    item {
        GlassGroup(
            { SwitchRow("Show hero", "Large film cards at the top", state.showHero) { state.showHero = it; state.persistPrefs() } },
            { SwitchRow("Cinematic background", "The film picture, softly, behind the top of Home", state.heroCinematicBg) { state.heroCinematicBg = it; state.persistPrefs() } },
            { SwitchRow("Rating on the cards", "IMDb score", state.showHeroRating) { state.showHeroRating = it; state.persistPrefs() } },
            { SwitchRow("Round buttons", "Pill shape for Play and details", state.pillButtons) { state.pillButtons = it; state.persistPrefs() } },
            { SwitchRow("Dots", "Shows which card you are on", state.showDots) { state.showDots = it; state.persistPrefs() } },
            { GlassRow("What the hero shows", heroChoiceNames(state), onClick = { state.settingsSubRoute = "hero" }) },
        )
    }
    item {
        var editing by remember { mutableStateOf(false) }
        GlassGroup({ GlassRow("Edit Home rows", "Show, hide and move rows", onClick = { editing = true }) })
        if (editing) HomeRowsCard(state) { editing = false }
    }
    item { GroupTitle("Continue Watching") }
    item {
        GlassGroup(
            { SwitchRow("Show this row", "Titles you started", state.showCwRow) { state.showCwRow = it; state.persistPrefs() } },
            { SwitchRow("Time left", "For example, 18 min left", state.showCwTime) { state.showCwTime = it; state.persistPrefs() } },
            { SwitchRow("Progress line", "How far you are", state.showCwBar) { state.showCwBar = it; state.persistPrefs() } },
        )
    }
    item { GroupTitle("Film rows") }
    item {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(PovaSpace.snug)) {
            RowStyle.entries.forEach { style ->
                StylePicture(style.label, state.rowStyle == style, Modifier.weight(1f), { state.rowStyle = style; state.persistPrefs() }) {
                    when (style) {
                        RowStyle.MIDDLE -> { SmallScene(R.drawable.sample_film, -51, 0, 42, 62, true); SmallScene(R.drawable.sample_tickets, 51, 0, 42, 62, true); SmallScene(R.drawable.sample_masks, 0, 0, 54, 82) }
                        RowStyle.NAMED -> listOf(R.drawable.sample_masks to -31, R.drawable.sample_film to 31).forEach { (scene, x) -> SmallScene(scene, x, 0, 56, 84) }
                        RowStyle.FRAMED -> listOf(Triple(R.drawable.sample_music, -31, 0xFF6B2440), Triple(R.drawable.sample_film, 31, 0xFF0F5D73)).forEach { (scene, x, colour) ->
                            Box(Modifier.offset(x.dp, 0.dp).requiredSize(56.dp, 84.dp).background(Color(colour), RoundedCornerShape(10.dp)).border(1.dp, cardRim, RoundedCornerShape(10.dp)))
                            SmallScene(scene, x, 0, 48, 76)
                        }
                    }
                }
            }
        }
    }
    item {
        GlassGroup(
            { ChoiceRow("Poster size", PosterSize.entries, state.posterSize, { it.label }) { state.posterSize = it; state.persistPrefs() } },
            { ChoiceRow("Card corners", CardCorners.entries, state.cardCorners, { it.label }) { state.cardCorners = it; state.persistPrefs() } },
            { SwitchRow("Ratings", "On each poster", state.showPosterMeta) { state.showPosterMeta = it; state.persistPrefs() } },
            { SwitchRow("Short row names", "Hides the add-on name", state.cleanRowTitles) { state.cleanRowTitles = it; state.persistPrefs() } },
        )
    }
    item { GroupTitle("Daily Top 10") }
    item {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(PovaSpace.snug)) {
            TopTenLook.entries.forEach { look ->
                StylePicture(look.label, state.topTenLook == look, Modifier.weight(1f), { state.topTenLook = look; state.persistPrefs() }) { TopTenDrawing(look) }
            }
        }
    }
    if (state.catalog.extras.token.isBlank() || !state.tmdbDailyChartEnabled) item { SmallNote("This row comes to Home when it is on in Extras.") }
    item { GroupTitle("Menu") }
    item { GlassGroup({ SwitchRow("Names on the menu", "Home, Search, Library, Settings", state.showNavLabels) { state.showNavLabels = it; state.persistPrefs() } }) }
    item {
        Row(Modifier.fillMaxWidth().padding(top = PovaSpace.small), Arrangement.Center) {
            GlassPill("Reset layout", Icons.Rounded.RestartAlt) { state.resetLayout() }
        }
    }
}

@Composable
internal fun GlassPill(text: String, icon: ImageVector? = null, danger: Boolean = false, onClick: () -> Unit) {
    val ink = if (danger) Color(0xFFFF9C8F) else Color.White
    Row(
        Modifier.pane(CircleShape).clickable(onClick = onClick).padding(horizontal = PovaSpace.roomy, vertical = PovaSpace.snug),
        Arrangement.spacedBy(PovaSpace.small), Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, tint = ink, modifier = Modifier.size(17.dp))
        Text(text, color = ink, fontSize = PovaTextSize.body, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** A style drawn small, so nobody has to know its name. */
@Composable
private fun StylePicture(name: String, chosen: Boolean, modifier: Modifier, onClick: () -> Unit, drawing: @Composable BoxScope.() -> Unit) {
    val c = LocalPovaColors.current
    Column(modifier, Arrangement.spacedBy(PovaSpace.tight), Alignment.CenterHorizontally) {
        Box(
            Modifier.fillMaxWidth().height(112.dp).then(if (chosen) Modifier.border(2.5.dp, c.accent, RoundedCornerShape(22.dp)) else Modifier).padding(if (chosen) 4.dp else 0.dp)
                .pictureCard(RoundedCornerShape(18.dp)).semantics { selected = chosen }.clickable(onClickLabel = name, onClick = onClick),
            Alignment.Center, content = drawing,
        )
        Text(
            name, Modifier.pointerInput(onClick) { detectTapGestures { onClick() } }, // The name chooses as well as the picture.
            color = Color.White.copy(alpha = if (chosen) 1f else 0.72f), fontSize = PovaTextSize.small, fontWeight = FontWeight.SemiBold, maxLines = 2, textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun SmallScene(id: Int, x: Int, y: Int, width: Int, height: Int, dark: Boolean = false) =
    Scene(id, Modifier.offset(x.dp, y.dp).requiredSize(width.dp, height.dp).alpha(if (dark) 0.5f else 1f).clip(RoundedCornerShape(9.dp)).border(1.dp, cardRim, RoundedCornerShape(9.dp)))

@Composable
private fun TopTenDrawing(look: TopTenLook) {
    @Composable
    fun Number(place: Int, x: Int, y: Int, size: Int) = PlaceNumber(place, Modifier.offset(x.dp, y.dp).wrapContentSize(unbounded = true), with(androidx.compose.ui.platform.LocalDensity.current) { size.dp.toSp() })
    when (look) {
        TopTenLook.WIDE -> { SmallScene(R.drawable.sample_camera, 0, 0, 124, 72); Number(1, -44, 14, 44) }
        TopTenLook.NUMBERS -> { Number(1, -56, 14, 72); SmallScene(R.drawable.sample_masks, -25, -4, 48, 72); Number(2, 16, 14, 72); SmallScene(R.drawable.sample_film, 48, -4, 48, 72) }
    }
}

@Composable
private fun HeroDrawing(style: HeroStyle) {
    // The name and the button on the large card.
    @Composable
    fun Lines(x: Int, y: Int) = Column(Modifier.offset(x.dp, y.dp).width(28.dp), Arrangement.spacedBy(3.dp)) {
        Box(Modifier.fillMaxWidth().height(3.dp).background(Color.White, CircleShape))
        Box(Modifier.width(18.dp).height(6.dp).background(LocalPovaColors.current.accent, CircleShape))
    }
    when (style) {
        HeroStyle.FULL -> { SmallScene(R.drawable.sample_camera, 0, 0, 74, 104); Lines(0, 30) }
        HeroStyle.TOP_DECK -> { SmallScene(R.drawable.sample_film, 0, -10, 46, 76); SmallScene(R.drawable.sample_masks, 0, -5, 54, 78); SmallScene(R.drawable.sample_camera, 0, 3, 62, 82) }
    }
}

private fun LazyListScope.playbackPage(state: PovaAppState) {
    item {
        GlassGroup(
            { SwitchRow("Play next episode", "Counts down, then starts it", state.autoPlayNext) { state.autoPlayNext = it; state.persistPrefs() } },
            { SwitchRow("Skip intro button", "Jump past the opening", state.skipIntroEnabled) { state.skipIntroEnabled = it; state.persistPrefs() } },
            if (!state.skipIntroEnabled) null else ({ SwitchRow("Find more intros", "Asks lists that viewers fill in, for series and anime", state.moreIntros) { state.moreIntros = it; state.persistPrefs() } }),
            { SwitchRow("Smart downloads", "Deletes a watched episode and saves the next one over Wi-Fi", state.smartDownloads) { state.smartDownloads = it; state.persistPrefs() } },
            { SwitchRow("Use the graphics chip", "Smoother video on most devices", state.hardwareDecoding) { state.hardwareDecoding = it; state.persistPrefs() } },
        )
    }
    item { GroupTitle("Defaults") }
    item {
        // Each language in its own letters, for whoever is looking for it.
        val languages = listOf("auto" to "Auto", "en" to "\u200BEnglish", "hi" to "हिन्दी", "te" to "తెలుగు", "ta" to "தமிழ்", "es" to "Español", "ja" to "日本語")
        GlassGroup(
            { ChoiceRow("Sound language", languages, languages.firstOrNull { it.first == state.preferredAudioLang }, { it!!.second }) { state.preferredAudioLang = it!!.first; state.persistPrefs() } },
            { ChoiceRow("Picture size", listOf(0, 1, 2), state.defaultResizeMode, { listOf("Fit", "Fill", "Zoom")[it] }) { state.defaultResizeMode = it; state.persistPrefs() } },
            { ChoiceRow("Speed", (0..4).toList(), state.defaultSpeedIdx, { listOf("0.75×", "1×", "1.25×", "1.5×", "2×")[it] }) { state.defaultSpeedIdx = it; state.persistPrefs() } },
        )
    }
    item { GlassGroup({ GlassRow("Subtitles", "Size, background and edge", onClick = { state.settingsSubRoute = "subtitles" }) }) }
}

@Composable
private fun SubtitlePage(state: PovaAppState) = Column(verticalArrangement = Arrangement.spacedBy(PovaSpace.medium)) {
    Box(Modifier.fillMaxWidth().height(208.dp).clip(RoundedCornerShape(26.dp)).border(1.dp, cardRim, RoundedCornerShape(26.dp)), Alignment.BottomCenter) {
        Scene(R.drawable.sample_ferry, Modifier.fillMaxSize())
        val edge = when (state.subtitleEdgeMode) {
            0 -> Shadow(Color.Black, blurRadius = 5f)
            1 -> Shadow(Color.Black.copy(alpha = 0.85f), androidx.compose.ui.geometry.Offset(4f, 4f), 5f)
            else -> Shadow.None
        }
        Text(
            "I told you the ferry was late.",
            Modifier.padding(PovaSpace.roomy).clip(RoundedCornerShape(8.dp))
                .background(Color.Black.copy(alpha = listOf(0f, 0.5f, 1f)[state.subtitleBgMode.coerceIn(0, 2)])).padding(horizontal = 12.dp, vertical = 6.dp),
            color = Color.White, fontSize = listOf(14.sp, 18.sp, 23.sp, 28.sp)[state.subtitleSizeLevel.coerceIn(0, 3)],
            fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, style = TextStyle(shadow = edge),
        )
    }
    GlassGroup(
        { ChoiceRow("Text size", (0..3).toList(), state.subtitleSizeLevel, { listOf("Small", "Normal", "Large", "XL")[it] }) { state.subtitleSizeLevel = it; state.persistPrefs() } },
        { ChoiceRow("Background", (0..2).toList(), state.subtitleBgMode, { listOf("None", "See-through", "Solid")[it] }) { state.subtitleBgMode = it; state.persistPrefs() } },
        { ChoiceRow("Edge", (0..2).toList(), state.subtitleEdgeMode, { listOf("Outline", "Shadow", "None")[it] }) { state.subtitleEdgeMode = it; state.persistPrefs() } },
    )
    SmallNote("The picture above changes as you choose.")
}

/** What this profile collected, and how to change its name and colour. */
@Composable
private fun ProfilePage(state: PovaAppState) = Column(verticalArrangement = Arrangement.spacedBy(PovaSpace.medium)) {
    val profile = state.activeProfile
    val hours = hoursWatched(state)
    var editing by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth().pictureCard(RoundedCornerShape(26.dp))) {
        Column(Modifier.fillMaxWidth().padding(PovaSpace.large), Arrangement.spacedBy(PovaSpace.medium), Alignment.CenterHorizontally) {
            ProfileCircle(profile, 96.dp, Modifier.padding(top = PovaSpace.small))
            SerifName(profile.name, size = 28.sp)
            val numbers = listOf(
                state.savedItems.size to "Saved", state.continueWatching.size to "Watching",
                state.watchedKeys.size to "Watched", state.installedAddons.count { it.enabled } to "Add-ons",
            )
            numbers.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(PovaSpace.medium)) { pair.forEach { (count, name) -> NumberTile(count, name, Modifier.weight(1f)) } }
            }
        }
    }
    GlassGroup(
        { GlassRow("Name and picture", "Change how you look", Icons.Rounded.Edit, { editing = true }) },
        { GlassRow("Your year", if (hours > 0) "$hours hours so far" else "A card to share", Icons.Rounded.Celebration, { state.settingsSubRoute = "year" }) },
    )
    if (state.account.email == null) SmallNote("All of this is kept on this device", Icons.Rounded.Lock)
    if (editing) ProfileEditor(state, profile) { editing = false }
}

@Composable
internal fun NumberTile(count: Int, name: String, modifier: Modifier) = Column(
    modifier.pane(RoundedCornerShape(18.dp)).padding(vertical = PovaSpace.medium), Arrangement.spacedBy(PovaSpace.micro), Alignment.CenterHorizontally,
) {
    SerifName("$count", size = 24.sp)
    Text(name, color = Color.White.copy(alpha = 0.66f), fontSize = PovaTextSize.small, maxLines = 1)
}

@Composable
private fun BackupPage(state: PovaAppState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            runCatching {
                val json = state.storage.exportBackupJson()
                context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) } ?: error("Unable to open file")
            }.onSuccess { state.toastMessage = "Backup saved" }.onFailure { state.toastMessage = "The backup could not be saved" }
        }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            runCatching {
                val raw = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: error("Unable to read file")
                state.storage.importBackupJson(raw).also { check(it >= 0) }
            }.onSuccess { count ->
                state.reloadFromStorage()
                state.toastMessage = "Restored $count setting${if (count == 1) "" else "s"}"
            }.onFailure { state.toastMessage = "This is not a pova backup" }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(PovaSpace.medium)) {
        BackupCard(Icons.Rounded.Backup, "Save a backup", "One file with your settings, add-ons and library") {
            MainButton("Save backup file", Modifier.fillMaxWidth(), icon = null) {
                save.launch("pova-backup-${java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())}.json")
            }
        }
        BackupCard(Icons.Rounded.Restore, "Restore", "Bring everything back from that file") {
            PovaButton("Choose a file", Modifier.fillMaxWidth(), main = false) { restore.launch(arrayOf("application/json", "text/plain")) }
        }
        SmallNote("Handy for a new phone. Keep the file somewhere safe, and don't share it: add-on addresses can be private. Your TMDB key is not in it.", Icons.Rounded.Info)
    }
}

@Composable
private fun BackupCard(icon: ImageVector, title: String, note: String, button: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxWidth().pictureCard(RoundedCornerShape(24.dp)).padding(PovaSpace.large), Arrangement.spacedBy(PovaSpace.roomy),
) {
    Row(horizontalArrangement = Arrangement.spacedBy(PovaSpace.roomy), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(54.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.11f)), Alignment.Center) {
            Icon(icon, null, tint = LocalPovaColors.current.accent, modifier = Modifier.size(24.dp))
        }
        Column(Modifier.weight(1f), Arrangement.spacedBy(PovaSpace.micro)) {
            SerifTitle(title)
            Text(note, color = Color.White.copy(alpha = 0.66f), fontSize = PovaTextSize.small)
        }
    }
    button()
}
