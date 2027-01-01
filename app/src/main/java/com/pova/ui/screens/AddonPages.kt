@file:kotlin.OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.pova.ui.screens

import com.pova.ui.data.TmdbSelection
import com.pova.ui.components.GlassDialog
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material.icons.rounded.Person
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pova.ui.R
import com.pova.ui.components.GlassQuestion
import com.pova.ui.components.GlassRow
import com.pova.ui.components.Icon
import com.pova.ui.components.MainButton
import com.pova.ui.components.OptPill
import com.pova.ui.components.PovaButton
import com.pova.ui.components.PovaSwitch
import com.pova.ui.components.SerifName
import com.pova.ui.components.SerifTitle
import com.pova.ui.components.Text
import com.pova.ui.components.GlassMenu
import com.pova.ui.components.accentFill
import com.pova.ui.components.cardRim
import com.pova.ui.components.fieldColors
import com.pova.ui.components.listSlice
import com.pova.ui.components.pane
import com.pova.ui.components.pictureCard
import com.pova.ui.components.profileFill
import com.pova.ui.data.InstalledAddon
import com.pova.ui.model.PovaAppState
import com.pova.ui.theme.LocalPovaColors
import com.pova.ui.theme.PovaSpace
import com.pova.ui.theme.PovaTextSize
import com.pova.ui.theme.isWide
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject

private val badgeColours = listOf(0xFF3B82F6, 0xFFF2994A, 0xFF14B8A6, 0xFFD66BC4, 0xFFD9534F).map { Color(it) }

/** The square with a letter that stands for an add-on. */
@Composable
private fun Badge(text: String, colour: Color) = Box(
    Modifier.size(44.dp).clip(RoundedCornerShape(13.dp)).background(colour.profileFill()).border(1.dp, cardRim, RoundedCornerShape(13.dp)), Alignment.Center,
) { SerifName(text, size = if (text.length > 1) 17.sp else 20.sp) }

@Composable
private fun AddonBadge(addon: InstalledAddon) {
    val logo = addon.manifestLogo
    val picture = com.pova.ui.components.rememberPictureTry(logo)
    if (logo.isNullOrBlank() || picture.failed) {
        Badge(addon.name.trim().take(1).uppercase().ifBlank { "?" }, badgeColours[Math.floorMod(addon.id.hashCode(), badgeColours.size)])
    } else androidx.compose.runtime.key(picture.number) {
        coil3.compose.AsyncImage(logo, null, Modifier.size(44.dp).clip(RoundedCornerShape(13.dp)), onError = { picture.onError(it.result.throwable) })
    }
}

@Composable
private fun ServiceIcon(icon: Int) = androidx.compose.foundation.Image(
    androidx.compose.ui.res.painterResource(icon), null,
    Modifier.size(44.dp).clip(RoundedCornerShape(13.dp)).background(Color(0xFF102334)).padding(7.dp),
)

/** What an add-on can do, in words that say what it is for. */
private fun abilityName(resource: String) = when (resource.lowercase()) {
    "catalog" -> "Film rows" to "For Home and Discover"
    "meta" -> "Details" to "Story, cast and pictures"
    "stream" -> "Streams" to "Shows up in the source list"
    "subtitles" -> "Subtitles" to "Offers subtitles in the player"
    else -> resource.replaceFirstChar { it.uppercase() } to "Offered by this add-on"
}

/** A line with a switch of its own that also opens a page. */
@Composable
private fun OpenRow(badge: @Composable () -> Unit, title: String, note: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, onOpen: () -> Unit) = Row(
    modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = PovaSpace.roomy, vertical = PovaSpace.medium),
    Arrangement.spacedBy(PovaSpace.medium), Alignment.CenterVertically,
) {
    badge()
    Column(Modifier.weight(1f), Arrangement.spacedBy(PovaSpace.micro)) {
        androidx.compose.material3.Text(com.pova.ui.data.Lang.t(title), color = Color.White, fontSize = PovaTextSize.strong, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        Text(note, color = Color.White.copy(alpha = 0.66f), fontSize = PovaTextSize.small, maxLines = 1)
    }
    PovaSwitch(checked, onChange)
    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Color.White.copy(alpha = 0.45f), modifier = Modifier.size(20.dp))
}

internal fun LazyListScope.sourcesPage(state: PovaAppState) {
    item {
        Row(horizontalArrangement = Arrangement.spacedBy(PovaSpace.snug)) {
            val on = state.installedAddons.filter { it.enabled }
            NumberTile(on.size, "Add-ons on", Modifier.weight(1f))
            NumberTile(on.filter { it.isResourceEnabled("catalog") }.sumOf { it.enabledCatalogCount }, "Film rows", Modifier.weight(1f))
            NumberTile(on.count { it.supportsResource("stream") }, "Give streams", Modifier.weight(1f))
        }
    }
    item { AddAddon(state) }
    item { GlassGroup({ GlassRow("Add-on health", "Response time and recent failures", onClick = { state.settingsSubRoute = "health" }) }) }
    if (state.installedAddons.isEmpty()) item { SmallNote("No add-ons yet. Films, details and streams all come from them.") }
    else {
        item { GroupTitle("Your add-ons") }
        val last = state.installedAddons.lastIndex
        itemsIndexed(state.installedAddons, key = { _, addon -> addon.manifestUrl }) { index, addon ->
            val scope = rememberCoroutineScope()
            val note = when {
                addon.configurationRequired -> "Needs setting up"
                !addon.enabled -> "Paused"
                else -> addon.resources.filter { addon.isResourceEnabled(it) }.map { abilityName(it).first }.distinct().joinToString(" · ")
            }
            // The rows belong together, so the gap of the page is taken back.
            OpenRow(
                { AddonBadge(addon) }, addon.name, note, addon.enabled, { scope.launch { state.toggleAddonEnabled(addon) } },
                Modifier.closeUp(index > 0).listSlice(index == 0, index == last),
            ) { state.settingsSubRoute = "addon:" + addon.manifestUrl }
        }
    }
    item { GroupTitle("Live TV") }
    item {
        val lists = state.live.playlists
        GlassGroup({
            GlassRow(
                "TV playlists", if (lists.isEmpty()) "Add your own channels with an M3U link" else "${lists.sumOf { it.channels }} channels",
                Icons.Rounded.LiveTv, { state.settingsSubRoute = "live" },
            )
        }, if (lists.isEmpty()) null else ({
            SwitchRow("Show Live TV", if (state.showLiveTv) "The Live button is in the menu" else "Hidden. Your playlists are kept", state.showLiveTv) { state.showLiveTv = it; state.persistPrefs() }
        }))
    }
    item { GroupTitle("Integrations") }
    item {
        val hasTmdb = state.storage.getString("daily_token", "").isNotBlank()
        GlassGroup(
            {
                val open = { state.settingsSubRoute = "tmdb" }
                OpenRow(
                    { ServiceIcon(R.drawable.tmdb_logo) }, "TMDB", "Artwork, details and charts", hasTmdb && state.tmdbMasterEnabled,
                    { if (hasTmdb) setTmdb(state, it) else open() }, onOpen = open,
                )
            },
            {
                val open = { state.settingsSubRoute = "mdblist" }
                val hasKey = state.mdblistApiKey.isNotBlank()
                OpenRow(
                    { ServiceIcon(R.drawable.score_mdblist) }, "MDBList", "Ratings and custom lists", hasKey && state.mdblistMasterEnabled,
                    { if (hasKey) { state.mdblistMasterEnabled = it; state.saveIntegrationPrefs() } else open() }, onOpen = open,
                )
            },
            {
                val open = { state.settingsSubRoute = "opensubtitles" }
                val hasKey = state.subtitles.key.isNotBlank()
                OpenRow(
                    { ServiceIcon(R.drawable.opensubs_logo) }, "OpenSubtitles", "Subtitles in your languages", state.subtitles.isReady,
                    { if (hasKey) state.subtitles.switch(it) else open() }, onOpen = open,
                )
            },
            {
                val settings = state.settings
                val open = { state.settingsSubRoute = "fanart" }
                OpenRow({ ServiceIcon(R.drawable.fanart) }, "Fanart.tv", "Logos and backgrounds",
                    settings.activeFanKey.isNotBlank(), {
                        if (settings.fanKey.isBlank()) open() else {
                            settings.fanOn = it
                            state.saveIntegrationPrefs()
                        }
                    }, onOpen = open)
            },
            {
                val settings = state.settings
                val open = { state.settingsSubRoute = "omdb" }
                OpenRow({ ServiceIcon(R.drawable.omdb_logo) }, "OMDb", "Missing ratings and awards",
                    settings.omdbEnabled && settings.omdbKey.isNotBlank(), {
                        if (settings.omdbKey.isBlank()) open() else {
                            settings.omdbEnabled = it
                            state.saveIntegrationPrefs()
                        }
                    }, onOpen = open)
            },
        )
    }
}

/** Pulls a row up to the one above it. */
private fun Modifier.closeUp(on: Boolean) = if (!on) this else this.layout { measurable, constraints ->
    val gap = PovaSpace.medium.roundToPx()
    val placeable = measurable.measure(constraints)
    layout(placeable.width, placeable.height - gap) { placeable.place(0, -gap) }
}

@Composable
private fun AddAddon(state: PovaAppState) {
    var address by remember { mutableStateOf("") }
    var adding by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxWidth().pictureCard(RoundedCornerShape(24.dp)).padding(PovaSpace.large), Arrangement.spacedBy(PovaSpace.medium)) {
        Column(verticalArrangement = Arrangement.spacedBy(PovaSpace.micro)) {
            SerifTitle("Add an add-on")
            Text("Paste its https:// or stremio:// address", color = Color.White.copy(alpha = 0.66f), fontSize = PovaTextSize.small)
        }
        KeyInput(address, "Address", hidden = false, end = "Paste", onEnd = {
            clipboard.getText()?.text?.trim()?.takeIf { it.isNotBlank() }?.let { address = it; state.addonError = null }
        }) { address = it; state.addonError = null }
        state.addonError?.let { Text(it, color = Color(0xFFFF9C8F), fontSize = PovaTextSize.small) }
        MainButton(if (adding) "Adding…" else "Add", Modifier.fillMaxWidth(), icon = null) {
            if (!adding && address.isNotBlank()) {
                adding = true
                scope.launch {
                    if (state.addAddonByUrl(address)) address = ""
                    adding = false
                }
            }
        }
    }
}

@Composable
internal fun KeyInput(value: String, label: String, hidden: Boolean, end: String?, onEnd: () -> Unit = {}, enabled: Boolean = true, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, trimmed: Boolean = true, onChange: (String) -> Unit) = OutlinedTextField(
    value, { onChange(if (trimmed) it.trim() else it) }, Modifier.fillMaxWidth().clip(CircleShape).background(Color.Black.copy(alpha = 0.22f)).border(1.dp, Color.White.copy(alpha = 0.10f), CircleShape),
    enabled = enabled, singleLine = true, shape = CircleShape, placeholder = { Text(label, color = Color.White.copy(alpha = 0.45f), fontSize = PovaTextSize.strong) },
    visualTransformation = if (hidden) PasswordVisualTransformation() else VisualTransformation.None, colors = fieldColors(),
    leadingIcon = if (icon == null) null else ({ com.pova.ui.components.Icon(icon, null, tint = LocalPovaColors.current.accent) }),
    trailingIcon = if (end == null) null else ({
        Box(Modifier.padding(end = 6.dp).pane(CircleShape).clickable(onClick = onEnd).padding(horizontal = PovaSpace.medium, vertical = PovaSpace.small)) {
            Text(end, color = Color.White, fontSize = PovaTextSize.small, fontWeight = FontWeight.SemiBold)
        }
    }),
)

/** One add-on: whether it is on, what it may do, and which of its rows Home shows. */
internal fun LazyListScope.addonPage(addon: InstalledAddon, state: PovaAppState) {
    item {
        val scope = rememberCoroutineScope()
        val context = LocalContext.current
        var refreshing by remember { mutableStateOf(false) }
        Column(Modifier.fillMaxWidth().pictureCard(RoundedCornerShape(24.dp)).padding(PovaSpace.large), Arrangement.spacedBy(PovaSpace.roomy)) {
            Row(horizontalArrangement = Arrangement.spacedBy(PovaSpace.roomy), verticalAlignment = Alignment.CenterVertically) {
                AddonBadge(addon)
                Column(Modifier.weight(1f), Arrangement.spacedBy(PovaSpace.micro)) {
                    SerifName(addon.name)
                    Text(
                        "Version ${addon.version} · " + when { addon.configurationRequired -> "Needs setting up"; addon.enabled -> "On"; else -> "Paused" },
                        color = Color.White.copy(alpha = 0.66f), fontSize = PovaTextSize.small,
                    )
                }
                PovaSwitch(addon.enabled, { scope.launch { state.toggleAddonEnabled(addon) } })
            }
            if (addon.description.isNotBlank()) androidx.compose.material3.Text(addon.description, color = Color.White.copy(alpha = 0.72f), fontSize = PovaTextSize.small, lineHeight = 17.sp, maxLines = 4)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(PovaSpace.small), verticalArrangement = Arrangement.spacedBy(PovaSpace.small)) {
                GlassPill(if (refreshing) "Refreshing…" else "Refresh", Icons.Rounded.Refresh) {
                    if (!refreshing) {
                        refreshing = true
                        scope.launch { state.refreshAddonManifest(addon); refreshing = false }
                    }
                }
                if (addon.configurable) GlassPill("Configure", Icons.Rounded.Tune) {
                    val page = android.net.Uri.parse(com.pova.ui.data.AddonRepository.endpoint(addon.baseUrl, "configure"))
                    runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, page)) }.onFailure { state.toastMessage = "No browser found" }
                }
            }
        }
    }
    val abilities = addon.resources.distinctBy { it.lowercase() }
    if (abilities.isNotEmpty()) {
        item { GroupTitle("What it may do") }
        item {
            GlassGroup(*abilities.map<String, @Composable () -> Unit> { ability ->
                { abilityName(ability).let { (name, note) -> SwitchRow(name, note, addon.isResourceEnabled(ability)) { state.toggleAddonResource(addon, ability) } } }
            }.toTypedArray())
        }
    }
    val rows = addon.homeCatalogs
    if (rows.isNotEmpty()) {
        item { GroupTitle("Its rows on Home") }
        if (!addon.isResourceEnabled("catalog")) item { SmallNote("Turn on Film rows above to show them.") }
        else {
            val keys = rows.map(addon::catalogKey).toSet()
            val shown = keys - addon.disabledCatalogKeys
            if (rows.size > 6) item {
                Row(horizontalArrangement = Arrangement.spacedBy(PovaSpace.small)) {
                    GlassPill("Show all") { state.applyHomeCatalogs(addon, keys) }
                    GlassPill("Hide all") { state.applyHomeCatalogs(addon, emptySet()) }
                }
            }
            itemsIndexed(rows, key = { index, row -> "$index:" + addon.catalogKey(row) }) { index, row ->
                val key = addon.catalogKey(row)
                val on = key in shown
                Box(Modifier.closeUp(index > 0).listSlice(index == 0, index == rows.lastIndex)) {
                    SwitchRow(row.name.ifBlank { row.id }, when (row.type) { "movie" -> "Film row"; "series" -> "Series row"; else -> row.type.replaceFirstChar { it.uppercase() } }, on) {
                        state.applyHomeCatalogs(addon, if (on) shown - key else shown + key)
                    }
                }
            }
        }
    }
    item {
        val scope = rememberCoroutineScope()
        val index = state.installedAddons.indexOfFirst { it.manifestUrl == addon.manifestUrl }
        var asking by remember { mutableStateOf(false) }
        FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(PovaSpace.small, Alignment.CenterHorizontally), Arrangement.spacedBy(PovaSpace.small)) {
            if (index > 0) GlassPill("Move up", Icons.Rounded.ArrowUpward) { scope.launch { state.moveAddon(index, -1) } }
            if (index in 0 until state.installedAddons.lastIndex) GlassPill("Move down", Icons.Rounded.ArrowDownward) { scope.launch { state.moveAddon(index, 1) } }
            GlassPill("Remove", danger = true) { asking = true }
        }
        if (asking) GlassQuestion("Remove ${addon.name}?", "Its rows and streams disappear. You can add it again with its address.", "Remove", {
            asking = false
            // Removing may take the page away, and with it this scope.
            com.pova.ui.PovaApp.scope.launch(Dispatchers.Main) { state.removeAddon(addon) }
        }, { asking = false })
    }
}

// ---- Extras: keys for TMDB, MDBList and OpenSubtitles

private enum class KeyCheck { GOOD, REFUSED, UNSURE }

private suspend fun checkKey(request: () -> Request, field: String): KeyCheck = withContext(Dispatchers.IO) {
    try {
        chartClient.newCall(request()).execute().use { answer ->
            when {
                answer.code == 401 || answer.code == 403 -> KeyCheck.REFUSED
                answer.isSuccessful -> {
                    val json = JSONObject(answer.body?.string() ?: "{}")
                    when {
                        field != "imdbID" && json.has(field) -> KeyCheck.GOOD
                        field == "imdbID" && json.optBoolean("Response") && json.optString(field) == "tt0133093" -> KeyCheck.GOOD
                        json.optString("Error").contains("invalid api key", true) -> KeyCheck.REFUSED
                        else -> KeyCheck.UNSURE
                    }
                }
                else -> KeyCheck.UNSURE
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: IllegalArgumentException) {
        KeyCheck.REFUSED
    } catch (_: Exception) {
        KeyCheck.UNSURE
    }
}

/** [newKey] when another key was just saved. */
internal fun setTmdb(state: PovaAppState, on: Boolean, newKey: Boolean = false) {
    // Titles that are loaded already, and pages that were open, do not have what TMDB adds. Starting again gets it everywhere at once.
    state.shell.asksRestart = on && (newKey || !state.tmdbMasterEnabled) && state.storage.getString("daily_token", "").isNotBlank()
    state.tmdbMasterEnabled = on
    state.loadedTmdbHeroFilterKey = ""
    if (!on) {
        state.storage.saveString("hero_tmdb_filters", "")
        state.heroTmdbFiltersRaw = ""
        state.rebuildHeroFromCurrentRows()
        state.syncCatalogs()
    }
    state.saveIntegrationPrefs()
}

@Composable
internal fun TopTenPage(state: PovaAppState) = Column(verticalArrangement = Arrangement.spacedBy(PovaSpace.medium)) {
    val settings = state.settings
    val save = { state.saveIntegrationPrefs() }
    val country = com.pova.ui.data.WatchCountry.name(watchCountry(state))
    GlassGroup(
        { ChoiceRow("What it shows", com.pova.ui.data.TopTen.Kind.entries, settings.topTenKind, { it.label }) { settings.topTenKind = it; save() } },
        { ChoiceRow("From", listOf(false, true), settings.topTenHere, { if (it) country else "The whole world" }) { settings.topTenHere = it; save() } },
        if (settings.topTenHere) null else ({ ChoiceRow("Popular", listOf(false, true), settings.topTenWeek, { if (it) "This week" else "Today" }) { settings.topTenWeek = it; save() } }),
    )
    if (settings.topTenHere) SmallNote("Films and series made in $country that are popular now.")
}

@Composable
internal fun ServicesPage(state: PovaAppState) = Column(verticalArrangement = Arrangement.spacedBy(PovaSpace.medium)) {
    val country = watchCountry(state)
    val extras = state.catalog.extras
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(country, state.isOffline) { failed = state.isOffline || !extras.refreshServices(country) }
    val all = extras.services
    if (all == null) {
        if (failed) SmallNote("TMDB did not answer. Check your connection.")
        else Box(Modifier.fillMaxWidth().padding(PovaSpace.large), Alignment.Center) { com.pova.ui.components.PovaInfinityLoader() }
        return@Column
    }
    @Composable
    fun group(services: List<com.pova.ui.data.StreamingService>, note: (com.pova.ui.data.StreamingService) -> String) = GlassGroup(*services.map { service ->
        @Composable { SwitchRow(service.name, note(service), state.settings.shows(service)) { state.settings.pick(service, it) } }
    }.toTypedArray())
    val (here, elsewhere) = all.partition { it.country == country }
    GroupTitle("In ${com.pova.ui.data.WatchCountry.name(country)}")
    group(here) { "Popular there today" }
    if (elsewhere.isNotEmpty()) {
        GroupTitle("From other countries")
        group(elsewhere) { "What is popular in " + com.pova.ui.data.WatchCountry.name(it.country) }
    }
    SmallNote("Streaming information from JustWatch")
}

private class Option(val name: String, val on: Boolean, val set: (Boolean) -> Unit)

@Composable
internal fun Extras(state: PovaAppState, route: String) = Column(verticalArrangement = Arrangement.spacedBy(PovaSpace.medium)) {
    val save = { state.saveIntegrationPrefs() }
    when (route) {
        "tmdb" -> {
            SmallNote("TMDB adds film and series details, artwork and recommendations. Add a TMDB read access token, then choose which features to use.")
            var token by remember { mutableStateOf(state.storage.getString("daily_token", "")) }
            ExtraCard(
                R.drawable.tmdb_logo, "Film facts", "Top 10, similar titles, where to watch", token, "TMDB read access token", state.tmdbMasterEnabled, { setTmdb(state, it) },
                check = { key -> checkKey({ Request.Builder().url("https://api.themoviedb.org/3/trending/movie/day").header("Authorization", "Bearer $key").build() }, "results") },
                onSave = {
                    state.storage.saveString("daily_token", it)
                    token = it
                    setTmdb(state, it.isNotBlank(), newKey = true)
                },
                optionsTitle = "What it adds",
                options = listOf(
                    Option("Daily Top 10", state.tmdbDailyChartEnabled) { state.tmdbDailyChartEnabled = it; save() },
                    Option("Hero choices", state.tmdbHeroFiltersEnabled) {
                        state.tmdbHeroFiltersEnabled = it
                        state.loadedTmdbHeroFilterKey = ""
                        save()
                        if (!it) state.rebuildHeroFromCurrentRows()
                    },
                    Option("Artwork", state.tmdbArtworkEnabled) { state.tmdbArtworkEnabled = it; save() },
                    Option("Similar titles", state.tmdbSimilarEnabled) { state.tmdbSimilarEnabled = it; save() },
                    Option("Collections", state.tmdbCollectionsEnabled) { state.tmdbCollectionsEnabled = it; save() },
                    Option("Where to watch", state.tmdbProvidersEnabled) { state.tmdbProvidersEnabled = it; save() },
                    Option("Episode pictures", state.tmdbEpisodeStillsEnabled) { state.tmdbEpisodeStillsEnabled = it; save() },
                    Option("Rating map", state.tmdbRatingMapEnabled) { state.tmdbRatingMapEnabled = it; save() },
                    Option("Popular on streaming", state.tmdbStreamingEnabled) { state.tmdbStreamingEnabled = it; save() },
                ),
                state,
            )
            if (token.isNotBlank() && state.tmdbMasterEnabled) {
                val country = watchCountry(state)
                var choosing by remember { mutableStateOf(false) }
                GlassGroup({
                    Box {
                        GlassRow("Your country", com.pova.ui.data.WatchCountry.name(country) + " · For streaming services", onClick = { choosing = true })
                        GlassMenu(choosing, { choosing = false }, com.pova.ui.data.WatchCountry.all, country, com.pova.ui.data.WatchCountry::name) { state.watchCountry = it; save() }
                    }
                },
                    if (!state.tmdbDailyChartEnabled) null else ({ GlassRow("Daily Top 10", "What it shows", onClick = { state.settingsSubRoute = "top10" }) }),
                    if (!state.tmdbStreamingEnabled) null else ({ GlassRow("Streaming services", "Choose what Home shows", onClick = { state.settingsSubRoute = "services" }) }),
                )
                GlassGroup({
                    GlassRow("Content filters", "Language, genres, ratings and more", onClick = { state.settingsSubRoute = "tmdbFilters" })
                })
            }
        }
        "mdblist" -> {
            SmallNote("MDBList brings ratings from several sites into title details. Add your API key to choose scores and show custom lists on Home.")
            ExtraCard(
                R.drawable.score_mdblist, "Ratings and lists", "Scores from several websites, lists on Home", state.mdblistApiKey, "MDBList key", state.mdblistMasterEnabled, { state.mdblistMasterEnabled = it; save() },
                check = { key -> checkKey({ Request.Builder().url("https://api.mdblist.com/imdb/movie/tt0133093?apikey=" + android.net.Uri.encode(key)).build() }, "ratings") },
                onSave = {
                    state.mdblistApiKey = it
                    state.mdblistMasterEnabled = it.isNotBlank()
                    save()
                },
                optionsTitle = "What it adds",
                options = listOf(
                    Option("Lists on Home", state.mdblistListsEnabled) { state.mdblistListsEnabled = it; save() },
                    Option("IMDb", state.mdblistImdbEnabled) { state.mdblistImdbEnabled = it; save() },
                    Option("Rotten Tomatoes", state.mdblistRtEnabled) { state.mdblistRtEnabled = it; save() },
                    Option("Popcorn", state.mdblistPopcornEnabled) { state.mdblistPopcornEnabled = it; save() },
                    Option("Metacritic", state.mdblistMetacriticEnabled) { state.mdblistMetacriticEnabled = it; save() },
                    Option("Letterboxd", state.mdblistLetterboxdEnabled) { state.mdblistLetterboxdEnabled = it; save() },
                    Option("TMDb", state.mdblistTmdbEnabled) { state.mdblistTmdbEnabled = it; save() },
                    Option("Trakt", state.mdblistTraktEnabled) { state.mdblistTraktEnabled = it; save() },
                    Option("Average", state.mdblistAvgEnabled) { state.mdblistAvgEnabled = it; save() },
                    Option("Online since", state.mdblistDigitalEnabled) { state.mdblistDigitalEnabled = it; save() },
                ),
                state,
            )
            if (state.mdblistMasterEnabled && state.mdblistListsEnabled && state.mdblistApiKey.isNotBlank()) ListsOnHome(state)
        }
        "fanart" -> {
            val settings = state.settings
            SmallNote("Optional logos and backgrounds for Hero and Details. Use a Fanart.tv project API key.")
            ExtraCard(R.drawable.fanart, "Fanart.tv", "Logos and backgrounds", settings.fanKey,
                "Project API key", settings.fanOn, { settings.fanOn = it; save() },
                check = { key -> checkKey({ com.pova.ui.data.OptionalMedia.request("movies/550", key) }, "tmdb_id") },
                onSave = { settings.fanKey = it; settings.fanOn = it.isNotBlank(); save() },
                optionsTitle = "", options = emptyList(), state = state)
        }
        "omdb" -> {
            val settings = state.settings
            SmallNote("OMDb fills in missing ratings, awards and age ratings when you open a title with an IMDb ID. Answers are kept for seven days.")
            ExtraCard(R.drawable.omdb_logo, "OMDb", "IMDb, Rotten Tomatoes and Metascore",
                settings.omdbKey, "OMDb API key", settings.omdbEnabled,
                { settings.omdbEnabled = it; save() },
                check = { key -> checkKey({ com.pova.ui.data.Omdb.request(key, "tt0133093") }, "imdbID") },
                onSave = { settings.omdbKey = it; settings.omdbEnabled = it.isNotBlank(); save() },
                optionsTitle = "", options = emptyList(), state = state)
            SmallNote("Saving a key checks it with one request.")
        }
        "opensubtitles" -> {
            SmallNote("OpenSubtitles finds subtitles in the player. Add an API key and choose your languages. Signing in is optional and can increase your daily download limit.")
            val subtitles = state.subtitles
            ExtraCard(
                R.drawable.opensubs_logo, "Subtitles", "From OpenSubtitles, in the player", subtitles.key, "OpenSubtitles API key", subtitles.isOn, subtitles::switch,
                check = { key ->
                    checkKey({
                        Request.Builder().url("https://api.opensubtitles.com/api/v1/subtitles?imdb_id=133093&languages=en").header("Api-Key", key)
                            .header("User-Agent", com.pova.ui.data.OpenSubtitles.AGENT).header("Accept", "application/json").build()
                    }, "data")
                },
                onSave = subtitles::saveKey, optionsTitle = "Languages",
                options = com.pova.ui.data.OpenSubtitles.names.map { (code, name) -> Option(name, code in subtitles.languages) { subtitles.pick(code, it) } },
                state,
            )
            if (subtitles.isReady) SubtitleAccount(subtitles)
        }
    }
    SmallNote("Your keys stay on this device.", Icons.Rounded.Lock)
}

/** Searching needs only the key. An account gives more subtitles a day. */
@Composable
private fun SubtitleAccount(subtitles: com.pova.ui.data.OpenSubtitles) {
    var asking by remember { mutableStateOf(false) }
    GlassGroup({
        if (subtitles.account.isEmpty()) GlassRow("Your OpenSubtitles account", "Log in for more subtitles a day", onClick = { asking = true })
        else GlassRow("Your OpenSubtitles account", subtitles.account, end = { GlassPill("Log out") { subtitles.logOut() } })
    })
    if (asking) GlassDialog({ asking = false }, "OpenSubtitles account") {
        val scope = rememberCoroutineScope()
        var name by remember { mutableStateOf("") }
        var password by remember { mutableStateOf("") }
        var problem by remember { mutableStateOf<String?>(null) }
        var busy by remember { mutableStateOf(false) }
        val go = {
            if (!busy && name.isNotBlank() && password.isNotEmpty()) {
                busy = true
                problem = null
                scope.launch {
                    try { subtitles.logIn(name, password); asking = false } catch (e: com.pova.ui.data.SubtitleProblem) { problem = e.message }
                    busy = false
                }
            }
        }
        Text("Your user name at OpenSubtitles.com, not your email address.", color = Color.White.copy(alpha = 0.76f), fontSize = PovaTextSize.body)
        EntryField("User name", name, Icons.Rounded.Person, KeyboardType.Text, last = false, {}) { name = it }
        EntryField("Password", password, Icons.Rounded.Lock, KeyboardType.Password, last = true, go) { password = it }
        problem?.let { Text(it, color = Color(0xFFFFB3A8), fontSize = PovaTextSize.body) }
        MainButton(if (busy) "One moment…" else "Log in", Modifier.fillMaxWidth(), icon = null) { go() }
    }
}

/** A key, checked before it is kept, and what it switches on. */
@Composable
private fun ExtraCard(
    icon: Int, title: String, note: String, stored: String, label: String, on: Boolean, onSwitch: (Boolean) -> Unit,
    check: suspend (String) -> KeyCheck, onSave: (String) -> Unit, optionsTitle: String, options: List<Option>, state: PovaAppState,
) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    var key by remember(stored) { mutableStateOf(stored) }
    var visible by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf("") }
    var choosing by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().pictureCard(RoundedCornerShape(24.dp)).padding(PovaSpace.large), Arrangement.spacedBy(PovaSpace.medium)) {
        Row(horizontalArrangement = Arrangement.spacedBy(PovaSpace.medium), verticalAlignment = Alignment.CenterVertically) {
            ServiceIcon(icon)
            Column(Modifier.weight(1f), Arrangement.spacedBy(PovaSpace.micro)) {
                SerifTitle(title)
                Text(note, color = Color.White.copy(alpha = 0.66f), fontSize = PovaTextSize.small)
            }
            PovaSwitch(on && stored.isNotBlank(), { if (stored.isBlank()) state.toastMessage = "Add the key first" else onSwitch(it) })
        }
        KeyInput(key, label, hidden = !visible, end = if (key.isBlank()) "Paste" else if (visible) "Hide" else "Show", onEnd = {
            if (key.isBlank()) clipboard.getText()?.text?.trim()?.takeIf { it.isNotBlank() }?.let { key = it } else visible = !visible
        }, enabled = !checking) { key = it; problem = "" }
        if (key != stored) MainButton(if (checking) "Checking…" else if (key.isBlank()) "Remove key" else "Save key", Modifier.fillMaxWidth(), icon = null) {
            if (key.isBlank()) {
                onSave("")
                state.toastMessage = "Key removed"
            } else if (!checking) {
                checking = true
                scope.launch {
                    when (check(key)) {
                        KeyCheck.GOOD -> { onSave(key); visible = false; state.toastMessage = "Key saved" }
                        KeyCheck.REFUSED -> problem = "This key was refused. Check that you copied all of it."
                        KeyCheck.UNSURE -> problem = "The key could not be checked. Look at your connection and try again."
                    }
                    checking = false
                }
            }
        }
        if (problem.isNotBlank()) Text(problem, color = Color(0xFFFF9C8F), fontSize = PovaTextSize.small)
        if (options.isNotEmpty()) Row(Modifier.fillMaxWidth().clip(CircleShape).clickable { choosing = !choosing }.padding(vertical = PovaSpace.tight), verticalAlignment = Alignment.CenterVertically) {
            Text("$optionsTitle · ${options.count { it.on }} of ${options.size} on", Modifier.weight(1f), color = Color.White, fontSize = PovaTextSize.body, fontWeight = FontWeight.SemiBold)
            Text(if (choosing) "Done" else "Choose", color = LocalPovaColors.current.accent, fontSize = PovaTextSize.body, fontWeight = FontWeight.Bold)
        }
        if (choosing) {
            if (optionsTitle == "Languages") {
                SmallNote("Search for subtitles in the selected languages. Keep at least one language selected.")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(PovaSpace.small), verticalArrangement = Arrangement.spacedBy(PovaSpace.small)) {
                    options.forEach { option -> OptPill(option.name, option.on) { option.set(!option.on) } }
                }
            } else options.forEach { option ->
                SwitchRow(option.name, optionHelp(option.name), option.on, onChange = option.set)
            }
        }
    }
}

private fun optionHelp(name: String) = when (name) {
    "Daily Top 10" -> "Show a ranked row of popular titles on Home."
    "Hero choices" -> "Choose TMDB feeds for the large banner on Home."
    "Artwork" -> "Use TMDB backdrops and title logos."
    "Similar titles" -> "Suggest related films and series on the details page."
    "Collections" -> "Show other films in the same collection."
    "Where to watch" -> "List streaming services available in your country."
    "Episode pictures" -> "Show a still image for each episode when available."
    "Rating map" -> "Compare episode ratings across seasons."
    "Popular on streaming" -> "Show popular titles from your chosen services on Home."
    "Lists on Home" -> "Add MDBList lists as rows on Home."
    "IMDb" -> "Show the IMDb audience rating out of 10."
    "Rotten Tomatoes" -> "Show the percentage of positive critic reviews."
    "Popcorn" -> "Show the Rotten Tomatoes audience score."
    "Metacritic" -> "Show the weighted critic score out of 100."
    "Letterboxd" -> "Show how Letterboxd members rated the film."
    "TMDb" -> "Show the TMDB community rating."
    "Trakt" -> "Show the Trakt community rating."
    "Average" -> "Show the combined rating supplied by MDBList."
    "Online since" -> "Show the digital release date when known."
    else -> "Show this score on title details."
}

// ---- What the hero shows

private class HeroFeed(val key: String, val name: String, val picture: Int)

private val heroFeeds = listOf(
    HeroFeed("popular", "Popular", R.drawable.tile_fire), HeroFeed("top_rated", "Top Rated", R.drawable.tile_star),
    HeroFeed("in_theatres", "In Theatres", R.drawable.tile_ticket), HeroFeed("coming_soon", "Coming Soon", R.drawable.tile_rocket),
    HeroFeed("hidden_gems", "Hidden Gems", R.drawable.tile_gem), HeroFeed("airing_tonight", "Airing Tonight", R.drawable.tile_night),
    HeroFeed("new_series", "New Series", R.drawable.tile_series), HeroFeed("free_to_watch", "Free to Watch", R.drawable.tile_gift),
    HeroFeed("new_streaming", "New on Streaming", R.drawable.tile_streaming), HeroFeed("critically_acclaimed", "Critically Acclaimed", R.drawable.tile_acclaimed),
    HeroFeed("new_netflix", "New on Netflix", R.drawable.tile_popcorn), HeroFeed("new_prime", "New on Prime", R.drawable.tile_parcel),
    HeroFeed("returning_week", "Returning This Week", R.drawable.tile_calendar), HeroFeed("currently_airing", "Currently Airing", R.drawable.tile_satellite),
    HeroFeed("for_rent", "For Rent", R.drawable.tile_cassette),
)

private fun rowName(title: String) = title.substringAfter(" · ").ifBlank { title }

internal fun heroChoiceNames(state: PovaAppState): String {
    val feeds = state.heroTmdbFiltersRaw.split(",").mapNotNull { key -> heroFeeds.firstOrNull { it.key == key }?.name }
    if (feeds.isNotEmpty()) return feeds.joinToString(" · ")
    return state.heroSourceRowKeys.mapNotNull { key ->
        state.catalogRows.firstOrNull { it.key == key }?.let { rowName(it.title) }
    }.joinToString(" · ").ifBlank { "Chosen for you" }
}

@Composable
internal fun HeroChoice(state: PovaAppState) {
    val token = state.storage.getString("daily_token", "")
    val country = watchCountry(state)
    val picks = remember { mutableStateListOf<String>().apply { addAll(state.heroTmdbFiltersRaw.split(",").filter { key -> heroFeeds.any { it.key == key } }) } }
    val rowPicks = remember {
        mutableStateListOf<String>().apply {
            if (picks.isEmpty()) addAll(state.heroSourceRowKeys.distinct().take(2))
        }
    }
    var rows by remember { mutableStateOf(false) }
    fun toggle(selected: MutableList<String>, key: String) {
        if (selected.remove(key)) return
        if (selected.size == 2) selected.removeAt(0)
        selected.add(key)
    }
    val done = {
        rows = false
        state.settingsSubRoute = "layout"
    }
    fun keep(feeds: String) {
        state.storage.saveString("hero_tmdb_filters", feeds)
        state.heroTmdbFiltersRaw = feeds
        state.loadedTmdbHeroFilterKey = ""
    }
    Column(verticalArrangement = Arrangement.spacedBy(PovaSpace.medium)) {
        Text("Pick up to two. They fill the large cards on Home.", color = Color.White.copy(alpha = 0.70f), fontSize = PovaTextSize.body)
        if (token.isBlank()) GlassGroup({ GlassRow("These need a free TMDB key", "Add it in Integrations", Icons.Rounded.Lock, { state.settingsSubRoute = "tmdb" }) })
        heroFeeds.chunked(if (isWide) 4 else 2).forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(PovaSpace.medium)) {
                line.forEach { feed ->
                    FeedTile(feed, feed.key in picks, Modifier.weight(1f)) {
                        rowPicks.clear()
                        toggle(picks, feed.key)
                    }
                }
                if (line.size == 1) Box(Modifier.weight(1f))
            }
        }
        if (state.catalogRows.isNotEmpty()) {
            GlassGroup({ GlassRow("Or use up to two add-on rows", "Two rows alternate titles in the order you pick them", onClick = { rows = !rows }) })
            if (rows) GlassGroup(*state.catalogRows.take(20).map { row ->
                val chosen = row.key in rowPicks
                @Composable {
                    GlassRow(rowName(row.title), onClick = {
                        picks.clear()
                        toggle(rowPicks, row.key)
                    }, end = { if (chosen) Icon(Icons.Rounded.Check, "Chosen", tint = LocalPovaColors.current.accent, modifier = Modifier.size(20.dp)) })
                }
            }.toTypedArray())
        }
        val count = picks.size + rowPicks.size
        MainButton(if (count == 0) "Let pova choose" else "Use these · $count of 2", Modifier.fillMaxWidth(), icon = null, height = 52.dp) {
            if (rowPicks.isNotEmpty()) {
                keep("")
                state.setHeroSources(rowPicks.toList())
                done()
            } else if (picks.isNotEmpty() && token.isBlank()) state.settingsSubRoute = "tmdb" else {
                val wanted = picks.toList()
                keep(wanted.joinToString(","))
                if (wanted.isEmpty()) {
                    state.setHeroSources(emptyList())
                    state.rebuildHeroFromCurrentRows()
                    state.syncCatalogs()
                } else com.pova.ui.PovaApp.scope.launch(Dispatchers.Main) {
                    val filters = state.settings.tmdbFilters
                    val watched = if (filters.hideWatched) state.watchedKeys.toList() else emptyList()
                    val items = fetchTmdbHeroFeed(token, wanted, country, TmdbSelection(filters, watched))
                    // The choice may have changed again while this was loading.
                    if ((items.isNotEmpty() || filters.active) && state.heroTmdbFiltersRaw == wanted.joinToString(",") &&
                        filters == state.settings.tmdbFilters && (!filters.hideWatched || watched == state.watchedKeys.toList())) {
                        state.catalog.heroItems.clear()
                        state.enrichedHeroKeys.clear()
                        state.catalog.heroItems.addAll(items)
                        state.heroIndex = 0
                        state.loadedTmdbHeroFilterKey = "$token|${wanted.joinToString(",")}|${state.tmdbHeroFiltersEnabled}|$country|$filters|${watched.hashCode()}"
                    }
                }
                done()
            }
        }
    }
}

@Composable
private fun FeedTile(feed: HeroFeed, chosen: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = LocalPovaColors.current
    Box(
        modifier.height(108.dp).then(if (chosen) Modifier.border(2.5.dp, c.accent, RoundedCornerShape(24.dp)) else Modifier).padding(if (chosen) 4.dp else 0.dp)
            .pictureCard(RoundedCornerShape(20.dp)).clickable(onClick = onClick),
    ) {
        Scene(feed.picture, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.72f))))
        SerifTitle(feed.name, Modifier.align(Alignment.BottomStart).padding(PovaSpace.medium), size = 16.sp)
        if (chosen) Box(Modifier.align(Alignment.TopEnd).padding(PovaSpace.small).size(26.dp).clip(CircleShape).accentFill(), Alignment.Center) {
            Icon(Icons.Rounded.Check, "Chosen", tint = c.onAccent, modifier = Modifier.size(17.dp))
        }
    }
}

@Composable
internal fun HealthPage(state: PovaAppState) {
    val history = com.pova.ui.data.addonHealth
    val revision by history.updates.collectAsState()
    val scope = rememberCoroutineScope()
    var testing by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(PovaSpace.medium)) {
        SmallNote("Last 10 requests per add-on this session. Time averages successful replies.")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(PovaSpace.medium), verticalArrangement = Arrangement.spacedBy(PovaSpace.small)) {
            healthLegend.forEach { (status, meaning) ->
                Text("● $status · $meaning", color = healthTint(status), fontSize = PovaTextSize.small)
            }
        }
        val enabled = state.installedAddons.filter { it.enabled }
        if (enabled.isNotEmpty()) {
            MainButton(if (testing) "Checking…" else "Test enabled add-ons", Modifier.fillMaxWidth(), icon = null) {
                if (!testing) {
                    testing = true
                    scope.launch {
                        try {
                            for (addon in enabled) {
                                if (state.installedAddons.none { it.enabled && it.manifestUrl == addon.manifestUrl }) continue
                                try {
                                    com.pova.ui.data.AddonRepository.fetchManifest(addon.manifestUrl)
                                } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                                catch (_: Exception) { /* The failed request is already counted. */ }
                            }
                        } finally { testing = false }
                    }
                }
            }
            SmallNote("Checks manifests only. No automatic tests or disabling.")
        } else SmallNote("No enabled add-ons.")
        state.installedAddons.forEach { addon ->
            val recent = remember(revision, addon.baseUrl) { history.recent(addon.baseUrl) }
            GlassGroup({
                val summary = com.pova.ui.data.healthSummary(recent)
                val status = when {
                    !addon.enabled -> "Paused"
                    recent.isEmpty() -> "No data"
                    else -> summary.substringBefore(" · ")
                }
                val good = recent.filter { it.success }
                val latency = if (good.isEmpty()) "—" else "${good.map { it.ms }.average().toLong()} ms"
                val note = if (recent.isEmpty()) "No recent requests" else "$latency avg · ${good.size * 100 / recent.size}% success"
                GlassRow(addon.name, note, end = {
                    val tint = healthTint(status)
                    Text(status, Modifier.clip(CircleShape).background(tint.copy(alpha = 0.16f))
                        .padding(horizontal = 10.dp, vertical = 5.dp), color = tint, fontSize = PovaTextSize.small)
                })
            })
        }
    }
}

internal val healthLegend = listOf("Fast" to "< 1s", "Good" to "1s to < 3s", "Slow" to "3s+",
    "Failing" to "Last request failed", "Paused" to "Disabled", "No data" to "No recent requests")

internal fun healthTint(status: String) = when (status) {
    "Fast" -> Color(0xFF6EE7B7)
    "Good" -> Color(0xFF7DD3FC)
    "Slow" -> Color(0xFFFFCA75)
    "Failing" -> Color(0xFFFF958D)
    "Paused" -> Color.White.copy(alpha = 0.72f)
    else -> Color(0xFFB3BED0)
}
