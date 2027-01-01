package com.pova.ui.screens

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import com.pova.ui.components.PictureTile
import com.pova.ui.components.SerifName
import com.pova.ui.components.cardRim
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.PlayArrow
import com.pova.ui.R
import com.pova.ui.components.Icon
import com.pova.ui.components.Text
import androidx.compose.material3.Text as NameText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pova.ui.components.EmptyMessageCard
import com.pova.ui.components.GlassSheet
import com.pova.ui.components.OptPill
import com.pova.ui.components.PageTitle
import com.pova.ui.components.PovaInfinityLoader
import com.pova.ui.components.RealPosterImage
import com.pova.ui.components.sparePoster
import com.pova.ui.components.accentFill
import com.pova.ui.components.pane
import com.pova.ui.components.posterSpot
import com.pova.ui.components.rememberPosterSpot
import com.pova.ui.data.CatalogItem
import com.pova.ui.data.Mood
import com.pova.ui.data.TimeLeft
import com.pova.ui.model.PovaAppState
import com.pova.ui.components.ratingPill
import com.pova.ui.theme.CardCorner
import com.pova.ui.theme.LocalPovaColors
import com.pova.ui.theme.PovaDisplayFont
import com.pova.ui.theme.PovaShape
import com.pova.ui.theme.PovaSpace
import com.pova.ui.theme.PovaTextSize
import com.pova.ui.theme.isWide

/** Everything on Home that could be watched tonight. */
private fun PovaAppState.candidates(): List<CatalogItem> = catalogRows.flatMap { it.items }

internal fun PovaAppState.pickForMe() {
    discover.pickAgain(candidates(), savedItems, viewingHistory(), watchedKeys.toSet() + library.hiddenPicks)
    if (discover.pick == null) toastMessage = "Nothing to pick from yet. Add a source or save some titles" else discover.showPick = true
}

/** Titles for a mood, out of everything pova has loaded anyway. A mood without titles is not offered. */
@Composable
internal fun MoodRow(state: PovaAppState) {
    val rows = state.catalogRows.toList()
    val saved = state.savedItems.toList()
    val extras = state.catalog.extras
    // What comes from TMDB and MDBList is not sorted for children.
    val more = if (state.isKids) emptyList() else extras.daily + extras.streaming.flatMap { it.titles } + extras.listRows.flatMap { it.items }
    val watched = state.watchedKeys.toSet()
    val hidden = state.library.hiddenPicks
    val moods = state.discover.moods.of(rows, saved, more, watched, hidden) {
        val pool = rows.flatMap { it.items } + saved + more
        Mood.entries.mapNotNull { mood -> com.pova.ui.data.moodTitles(mood, pool, watched, hidden).takeIf { it.size >= 3 }?.let { mood to it } }
    }
    if (moods.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(PovaSpace.small)) {
        Text("What are you in the mood for?", color = Color.White.copy(alpha = 0.72f), fontSize = PovaTextSize.small, fontWeight = FontWeight.SemiBold)
        androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(PovaSpace.small)) {
            items(moods.size, key = { moods[it].first.name }) { n ->
                val (mood, titles) = moods[n]
                OptPill(mood.label, false) { state.categoryRow = com.pova.ui.data.CatalogRow("mood:${mood.name}", com.pova.ui.data.Lang.t(mood.label), titles) }
            }
        }
    }
}

/** The two ways to let pova help choosing. */
@Composable
internal fun HelpMeChoose(state: PovaAppState) {
    val rows = state.catalogRows.toList()
    val saved = state.savedItems.toList()
    val watched = state.watchedKeys.toSet()
    LaunchedEffect(rows, saved, watched) { state.discover.prepareMovieNight(saved + rows.flatMap { it.items }, watched) }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(PovaSpace.medium)) {
        PictureTile(R.drawable.photo_projector, "Pick for me", "One good idea", Icons.Rounded.Casino, Modifier.weight(1f)) { state.pickForMe() }
        PictureTile(R.drawable.photo_cinema, "Movie night", "By mood and time", Icons.Rounded.NightsStay, Modifier.weight(1f)) { state.discover.showMovieNight = true }
    }
}

@Composable
internal fun PickSheet(state: PovaAppState) {
    val pick = state.discover.pick ?: return
    val item = pick.item
    val c = LocalPovaColors.current
    val context = LocalContext.current.applicationContext
    // Many rows give only a name and a poster. What is missing comes while the poster is there already.
    var found by remember { mutableStateOf<Pair<CatalogItem, CatalogItem>?>(null) }
    LaunchedEffect(item) {
        val more = try { state.catalog.about(context, item) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { item }
        found = item to more
    }
    val looking = found?.first != item
    val about = found?.takeIf { it.first == item }?.second ?: item
    val artHeight = (LocalConfiguration.current.screenHeightDp * 0.34f).coerceIn(150f, 300f).dp
    fun open(play: Boolean) {
        state.discover.showPick = false
        state.discover.showMovieNight = false
        state.openDetails(item)
        // A series needs its episodes first, so there the page opens and shows them.
        if (play && !item.isSeries) state.openStreamPicker(item, item.id, item.title)
    }
    GlassSheet({ state.discover.showPick = false }, "Pick for me") {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = PovaSpace.page).padding(bottom = PovaSpace.roomy),
            Arrangement.spacedBy(PovaSpace.medium),
        ) {
            Box(Modifier.fillMaxWidth().height(artHeight).clip(PovaShape.card)) {
                // The poster is on the phone already. The wide picture comes over it.
                RealPosterImage(item.posterUrl ?: item.backgroundUrl, item.title, Modifier.fillMaxSize())
                val wide = about.backgroundUrl?.takeIf { it.isNotBlank() && !item.posterUrl.isNullOrBlank() && it != item.posterUrl }
                if (wide != null) coil3.compose.AsyncImage(wide, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.22f to Color.Transparent, 0.52f to Color.Black.copy(alpha = 0.58f), 1f to Color.Black.copy(alpha = 0.88f))))
                Column(Modifier.align(Alignment.BottomStart).padding(PovaSpace.roomy), Arrangement.spacedBy(PovaSpace.hair)) {
                    Text(pick.reason, color = c.accent, fontSize = PovaTextSize.small, fontWeight = FontWeight.Bold)
                    // The logo of the title, or else its whole name over several lines.
                    com.pova.ui.components.TitleLogo(
                        item.title, state.catalog.logosOf(about), Modifier.padding(vertical = PovaSpace.hair), height = 72.dp, width = 0.80f,
                        size = if (item.title.length > 40) PovaTextSize.title else PovaTextSize.heading, lines = 3, whiteWhenDark = true, waiting = looking,
                    )
                    if (about.metaLine.isNotBlank()) Text(about.metaLine, color = Color.White.copy(alpha = 0.78f), fontSize = PovaTextSize.small, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (about.description.isBlank()) Box(Modifier.fillMaxWidth().height(56.dp), Alignment.CenterStart) {
                if (looking) PovaInfinityLoader()
                else Text("Nobody has a description for this one.", color = Color.White.copy(alpha = 0.56f), fontSize = PovaTextSize.body)
            } else {
                NameText(about.description, color = Color.White.copy(alpha = 0.80f), fontSize = PovaTextSize.body, lineHeight = PovaTextSize.heading, maxLines = 4, overflow = TextOverflow.Ellipsis)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(PovaSpace.small)) {
                SheetButton(Icons.Rounded.PlayArrow, if (item.isSeries) "Episodes" else "Watch this", true) { open(play = true) }
                SheetButton(Icons.Rounded.Casino, "Another one", false) { state.pickForMe() }
            }
            Row(
                Modifier.align(Alignment.CenterHorizontally).clip(CircleShape).clickable { open(play = false) }.padding(horizontal = PovaSpace.medium, vertical = PovaSpace.small),
                Arrangement.spacedBy(PovaSpace.tight), Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Info, null, tint = c.textMuted, modifier = Modifier.size(16.dp))
                Text("More about it", color = Color.White.copy(alpha = 0.82f), fontSize = PovaTextSize.body, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
internal fun RowScope.SheetButton(icon: ImageVector?, label: String, main: Boolean, onClick: () -> Unit) {
    val c = LocalPovaColors.current
    val ink = if (main) c.onAccent else Color.White
    Row(
        Modifier.weight(1f).height(48.dp).then(if (main) Modifier.clip(CircleShape).accentFill() else Modifier.pane(CircleShape)).clickable(onClick = onClick),
        Arrangement.Center, Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, tint = ink, modifier = Modifier.padding(end = PovaSpace.tight).size(20.dp))
        Text(label, color = ink, fontSize = PovaTextSize.strong, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Films for tonight: a mood, the time there is, and what fits both. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MovieNightScreen(state: PovaAppState) {
    val c = LocalPovaColors.current
    val context = LocalContext.current
    val model = state.discover
    val rows = state.catalogRows.toList()
    val saved = state.savedItems.toList()
    val candidates = remember(rows, saved) { saved + rows.flatMap { it.items } }
    val watched = state.watchedKeys.toSet()
    LaunchedEffect(model.mood, model.time, candidates) { model.measure(context, candidates, watched) }
    val fresh = model.fitting(candidates, watched)
    val grid = rememberLazyGridState()
    var shown by remember { mutableStateOf(fresh) }
    // Posters never move under a finger: films that turn up meanwhile come in once the page stands still.
    LaunchedEffect(fresh) { snapshotFlow { grid.isScrollInProgress }.first { !it }; shown = fresh }
    val fits = shown.orEmpty()
    // "0 films" is only true once everything was looked at.
    val looking = shown == null || fits.isEmpty() && (fresh?.isNotEmpty() == true || model.isMeasuring || state.isLoadingHome)
    LazyVerticalGrid(
        columns = if (isWide) GridCells.Adaptive(138.dp) else GridCells.Fixed(3),
        state = grid,
        modifier = Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = PovaSpace.page),
        horizontalArrangement = Arrangement.spacedBy(PovaSpace.snug),
        verticalArrangement = Arrangement.spacedBy(PovaSpace.roomy),
        contentPadding = PaddingValues(top = PovaSpace.small, bottom = PovaSpace.dock),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(PovaSpace.medium)) {
                PageTitle("Movie night", onBack = { model.showMovieNight = false })
                Text("What are you in the mood for?", color = Color.White, fontSize = PovaTextSize.title, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(PovaSpace.small), verticalArrangement = Arrangement.spacedBy(PovaSpace.small)) {
                    Mood.entries.forEach { mood -> OptPill(mood.label, model.mood == mood) { model.mood = if (model.mood == mood) null else mood } }
                }
                Text("How much time do you have?", color = Color.White, fontSize = PovaTextSize.title, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(PovaSpace.small), verticalArrangement = Arrangement.spacedBy(PovaSpace.small)) {
                    TimeLeft.entries.forEach { time -> OptPill(time.label, model.time == time) { model.time = time } }
                }
                // While it looks, the loader stands where the films will be.
                if (looking) Column(
                    Modifier.fillMaxWidth().padding(top = 48.dp), Arrangement.spacedBy(PovaSpace.medium), Alignment.CenterHorizontally,
                ) {
                    PovaInfinityLoader()
                    Text("Finding films…", color = c.textMuted, fontSize = PovaTextSize.body, fontWeight = FontWeight.SemiBold)
                } else Row(Modifier.fillMaxWidth().padding(top = PovaSpace.tight), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (fits.size == 1) "1 film fits" else "${fits.size} films fit",
                        Modifier.weight(1f), color = c.textMuted, fontSize = PovaTextSize.body, fontWeight = FontWeight.SemiBold,
                    )
                    if (model.isMeasuring) PovaInfinityLoader(width = 34.dp, height = 14.dp)
                    else if (fits.size > 1) OptPill("Pick one for me", true) {
                        val found = fits.map { it.item }
                        model.pickAgain(found, saved.filter { s -> found.any { it.id == s.id } }, state.viewingHistory(), watched)
                        if (model.pick != null) model.showPick = true
                    }
                }
            }
        }
        items(fits, key = { "${it.item.type}:${it.item.id}" }) { film ->
            PosterTile(state, film.item, film.minutes?.let(::minutesText).orEmpty())
        }
        if (fits.isEmpty() && !looking) item(span = { GridItemSpan(maxLineSpan) }) {
            EmptyMessageCard("Nothing fits yet", "Try another mood or more time. Films come from the rows on Home and from your saved titles.", "")
        }
    }
}

internal fun minutesText(minutes: Int): String = when {
    minutes < 60 -> "${minutes}m"
    minutes % 60 == 0 -> "${minutes / 60}h"
    else -> "${minutes / 60}h ${minutes % 60}m"
}

/** A poster with its rating, for grids. [note] is a line below it, for a grid one chooses from by something else. */
@Composable
internal fun PosterTile(state: PovaAppState, item: CatalogItem, note: String = "") {
    val corner = CardCorner.poster
    val shape = remember(corner) { RoundedCornerShape(corner) }
    val spot = rememberPosterSpot()
    // One box where one is enough: this is what fills Search, the Library and See all.
    val picture = @Composable { modifier: Modifier ->
        val card = modifier.fillMaxWidth().aspectRatio(.69f).posterSpot(spot).clip(shape).border(1.dp, cardRim, shape)
        RealPosterImage(item.posterUrl ?: item.backgroundUrl, item.title, if (state.showPosterMeta) card.ratingPill(item) else card, nameMatters = true, spareUrl = item.sparePoster)
    }
    if (note.isBlank()) picture(Modifier.posterActions(state, item, spot))
    else Column(Modifier.posterActions(state, item, spot)) {
        picture(Modifier)
        Text(note, Modifier.padding(top = PovaSpace.tight), color = Color.White.copy(alpha = 0.60f), fontSize = PovaTextSize.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
