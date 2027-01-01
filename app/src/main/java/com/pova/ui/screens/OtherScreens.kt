@file:kotlin.OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.pova.ui.screens

import androidx.compose.foundation.layout.widthIn
import com.pova.ui.components.BigCard
import com.pova.ui.components.MainButton
import com.pova.ui.components.facts
import com.pova.ui.components.score
import com.pova.ui.components.PovaButton
import com.pova.ui.components.fieldColors
import com.pova.ui.theme.PovaMotion
import com.pova.ui.theme.PovaShape
import com.pova.ui.theme.PovaSpace
import com.pova.ui.theme.PovaTextSize
import com.pova.ui.components.ScreenTitle
import com.pova.ui.components.PageTitle
import com.pova.ui.components.RoundButton
import com.pova.ui.components.SegmentTrack
import com.pova.ui.components.panel
import androidx.compose.material3.Button

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.rounded.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.OndemandVideo
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import com.pova.ui.components.Icon
import androidx.compose.material3.OutlinedTextField
import com.pova.ui.components.Text
import androidx.compose.material3.Text as NameText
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import com.pova.ui.theme.pageMargin
import com.pova.ui.theme.isWide
import com.pova.ui.components.rememberPosterSpot
import com.pova.ui.components.posterSpot
import com.pova.ui.components.PosterSpot
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.request.crossfade
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.pova.ui.R
import com.pova.ui.components.EmptyMessageCard
import com.pova.ui.components.GlassMenu
import com.pova.ui.components.OptPill
import com.pova.ui.components.PovaInfinityLoader
import com.pova.ui.components.PovaSwitch
import com.pova.ui.components.accentFill
import com.pova.ui.components.pane
import com.pova.ui.components.RealPosterImage
import com.pova.ui.data.eachOnce
import com.pova.ui.data.AppUpdater
import com.pova.ui.data.CatalogItem
import com.pova.ui.data.CatalogRow
import com.pova.ui.data.PovaStorage
import com.pova.ui.model.MainTab
import com.pova.ui.model.PosterSize
import com.pova.ui.model.PovaAppState
import com.pova.ui.theme.LocalPovaColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
private fun SearchDropdown(label: String, value: String, choices: List<String>, choose: (String) -> Unit) {
    val c = LocalPovaColors.current
    val active = value != choices.firstOrNull()
    var open by remember { mutableStateOf(false) }
    val ink = if (active) c.onAccent else Color.White.copy(alpha = 0.80f)
    Box {
        Row(
            Modifier.then(if (active) Modifier.clip(CircleShape).accentFill() else Modifier.pane(CircleShape)).clickable { open = true }
                .padding(start = PovaSpace.roomy, end = PovaSpace.snug, top = PovaSpace.small, bottom = PovaSpace.small),
            Arrangement.spacedBy(PovaSpace.hair), Alignment.CenterVertically,
        ) {
            Text(if (active) value else label, color = ink, fontSize = PovaTextSize.small, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
            Icon(Icons.Rounded.KeyboardArrowDown, null, Modifier.size(16.dp), tint = ink)
        }
        GlassMenu(open, { open = false }, choices, value, { it }, choose)
    }
}

@Composable
fun SearchScreen(state: PovaAppState) {
    val c = LocalPovaColors.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    if (state.isOffline) {
        Box(Modifier.fillMaxSize().statusBarsPadding().padding(20.dp), contentAlignment = Alignment.Center) {
            EmptyMessageCard(
                title = "Search Unavailable Offline",
                message = "Connect to Wi-Fi or mobile data to search movies and shows.",
                iconText = "!",
                actionLabel = "Retry Connection",
                onAction = { state.isOffline = !PovaStorage.isNetworkAvailable(context) },
            )
        }
        return
    }
    if (!state.hasEnabledAddons) {
        Box(Modifier.fillMaxSize().statusBarsPadding().padding(20.dp), contentAlignment = Alignment.Center) {
            NoSources(state)
        }
        return
    }

    val query = state.searchQuery
    val filter = state.searchFilter
    val selectedGenre = state.searchGenre
    val sortBy = state.searchSort
    val filters = listOf("All", "Movies", "Series", "TV Shows")
    val sortOptions = listOf("Default", "Newest", "Top Rated")
    val recentKey = state.storage.ownKey(PovaStorage.RECENT, state.activeProfile.id)
    val recentSearches = remember(recentKey) {
        val raw = state.storage.getString(recentKey, "")
        val list = mutableListOf<String>()
        if (raw.isNotBlank()) {
            try {
                val arr = org.json.JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i).trim()
                    if (v.isNotBlank() && list.none { it.equals(v, ignoreCase = true) }) list.add(v)
                }
            } catch (_: Exception) { }
        }
        androidx.compose.runtime.mutableStateListOf<String>().apply { addAll(list) }
    }
    fun persistRecent() {
        val arr = org.json.JSONArray()
        recentSearches.forEach { arr.put(it) }
        state.storage.saveString(recentKey, arr.toString())
    }
    fun recordSearch(term: String) {
        val clean = term.trim()
        if (clean.length < 2) return
        recentSearches.removeAll { it.equals(clean, ignoreCase = true) }
        recentSearches.add(0, clean)
        while (recentSearches.size > 10) recentSearches.removeAt(recentSearches.lastIndex)
        persistRecent()
    }

    val q = query.trim()
    var searchAgain by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    LaunchedEffect(q, state.installedAddons.filter { it.canSearchCatalogs }, searchAgain) { state.runSearch(q) }
    LaunchedEffect(q) {
        if (q.length >= 2) {
            delay(1800)
            recordSearch(q)
        }
    }
    val rows = state.catalogRows.toList()
    val remote = state.searchResults.toList()
    // Hundreds of titles are compared and sorted here, so it happens beside the drawing.
    val found = state.search.found.of(q, rows, remote, filter, selectedGenre, sortBy, state.kinds.version) { findTitles(q, rows, remote, filter, selectedGenre, sortBy, state.kinds::isShow) }
    val unsure = found?.unsure.orEmpty()
    // Only while a filter is on, and it stops as soon as the page is left.
    LaunchedEffect(filter, q, rows, remote) {
        if (filter == "All") return@LaunchedEffect
        delay(400)
        androidx.compose.runtime.snapshotFlow { state.search.found.value }.collect { now -> if (now != null) state.discover.sortOut(now.unsure) }
    }
    val filtered = found?.titles.orEmpty()
    val availableGenres = remember(found, selectedGenre) { (listOf("All Genres") + found?.genres.orEmpty() + selectedGenre).distinct() }

    Column(
        modifier = Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = PovaSpace.page),
        verticalArrangement = Arrangement.spacedBy(PovaSpace.snug),
    ) {
        Spacer(Modifier.height(PovaSpace.hair))
        val gridState = state.searchGridState
        val searchKey = "$filter|$selectedGenre|$sortBy|$query"
        LaunchedEffect(searchKey) {
            if (state.lastAppliedSearchKey != searchKey) {
                state.lastAppliedSearchKey = searchKey
                gridState.scrollToItem(0)
            }
        }
        ScreenTitle("Discover")
        OutlinedTextField(
            value = query,
            onValueChange = { state.searchQuery = it },
            placeholder = { Text("Search movies and series...", color = Color.White.copy(0.45f), fontSize = PovaTextSize.strong) },
            leadingIcon = { Icon(Icons.Default.Search, null, tint = c.accent, modifier = Modifier.size(20.dp)) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(c.accent.copy(alpha = 0.20f))
                            .clickable { state.searchQuery = "" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Close, "Clear", tint = c.accent, modifier = Modifier.size(14.dp))
                    }
                } else SpeakButton({ state.toastMessage = "This phone could not listen. Type it instead." }) { words ->
                    state.searchQuery = words
                    recordSearch(words)
                }
            },
            singleLine = true,
            shape = CircleShape,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { recordSearch(query) }),
            colors = fieldColors(),
            modifier = Modifier.fillMaxWidth().height(52.dp).pane(CircleShape),
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(PovaSpace.small), contentPadding = PaddingValues(end = PovaSpace.page)) {
            items(filters) { type -> OptPill(type, filter == type) { state.searchFilter = type } }
            item { SearchDropdown("Genre", selectedGenre, availableGenres) { state.searchGenre = it } }
            item { SearchDropdown("Sort", sortBy, sortOptions) { state.searchSort = it } }
        }
        if (found == null || (state.isSearching || state.discover.isSorting && unsure.isNotEmpty()) && filtered.isEmpty()) {
            Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                PovaInfinityLoader()
            }
        } else if (filtered.isEmpty()) {
            Box(Modifier.fillMaxWidth().padding(vertical = 36.dp), contentAlignment = Alignment.Center) {
                if (state.search.noAnswer) EmptyMessageCard(
                    "Search did not finish", "Your add-ons did not answer. Check your connection.", "!", actionLabel = "Try again", onAction = { searchAgain++ },
                ) else
                EmptyMessageCard(
                    title = "No matching titles",
                    message = if (unsure.isNotEmpty()) "Some titles are only under All, because their add-on does not say if they are films or series." else "Try a different search term or reset your active filters.",
                    iconText = "!",
                    actionLabel = "Clear Filters",
                    onAction = {
                        state.searchQuery = ""
                        state.searchFilter = "All"
                        state.searchGenre = "All Genres"
                        state.searchSort = "Default"
                    },
                )
            }
        } else {
            LazyVerticalGrid(
                state = gridState,
                columns = if (isWide) GridCells.Adaptive(138.dp) else GridCells.Fixed(3),
                horizontalArrangement = Arrangement.spacedBy(PovaSpace.snug),
                verticalArrangement = Arrangement.spacedBy(PovaSpace.roomy),
                contentPadding = PaddingValues(top = 4.dp, bottom = 140.dp),
            ) {
                if (q.isEmpty()) item(key = "help", span = { GridItemSpan(maxLineSpan) }) { HelpMeChoose(state) }
                if (q.isEmpty()) item(key = "moods", span = { GridItemSpan(maxLineSpan) }) { MoodRow(state) }
                if (q.isEmpty() && recentSearches.isNotEmpty()) item(key = "recent", span = { GridItemSpan(maxLineSpan) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(PovaSpace.tight)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = PovaSpace.micro),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                "Recent Searches",
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = PovaTextSize.small,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                "Clear",
                                color = c.accent,
                                fontSize = PovaTextSize.small,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        recentSearches.clear()
                                        persistRecent()
                                    }
                                    .padding(horizontal = PovaSpace.small, vertical = PovaSpace.micro),
                            )
                        }
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(PovaSpace.small),
                            contentPadding = PaddingValues(end = 4.dp),
                        ) {
                            items(recentSearches, key = { it.lowercase() }) { term ->
                                Row(
                                    modifier = Modifier
                                        .pane(CircleShape)
                                        .clickable {
                                            state.searchQuery = term
                                            recordSearch(term)
                                        }
                                        .padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(PovaSpace.tight),
                                ) {
                                    Icon(
                                        Icons.Rounded.History,
                                        contentDescription = null,
                                        tint = c.accent,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        term,
                                        color = Color.White.copy(alpha = 0.92f),
                                        fontSize = PovaTextSize.small,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.08f))
                                            .clickable {
                                                recentSearches.remove(term)
                                                persistRecent()
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = "Remove",
                                            tint = Color.White.copy(alpha = 0.7f),
                                            modifier = Modifier.size(11.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                items(filtered, key = { "${it.type}:${it.id}" }) { item ->
                    PosterTile(state, item)
                }
                if (unsure.isNotEmpty()) item(key = "unsure", span = { GridItemSpan(maxLineSpan) }) {
                    Column(Modifier.fillMaxWidth().padding(vertical = PovaSpace.medium), Arrangement.spacedBy(PovaSpace.small), Alignment.CenterHorizontally) {
                        if (state.discover.isSorting) PovaInfinityLoader()
                        Text(
                            if (state.discover.isSorting) "Sorting more titles…" else "Some titles are only under All, because their add-on does not say if they are films or series.",
                            color = Color.White.copy(alpha = 0.62f), fontSize = PovaTextSize.small, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

/** What Search shows, and the genres one can choose from. */
class FoundTitles(val titles: List<CatalogItem>, val genres: List<String>, /** Neither film nor show for sure, so only under All. */ val unsure: List<CatalogItem> = emptyList())

internal fun findTitles(q: String, rows: List<CatalogRow>, remote: List<CatalogItem>, filter: String, genre: String, sortBy: String, known: (CatalogItem) -> Boolean? = { null }): FoundTitles {
    val local = rows.flatMap { it.items }
    val matches = if (q.isEmpty()) local else {
        val match = com.pova.ui.data.SearchMatch(q)
        // What add-ons found is shown even under another name, such as the original one, but after what fits better.
        (local.filter { match.distance(it.title) < com.pova.ui.data.SearchMatch.NOT_LIKE_IT } + remote)
            .map { Triple(it, match.distance(it.title), match.share(it.title)) }
            .sortedWith(compareBy<Triple<CatalogItem, Int, Float>> { it.second }.thenByDescending { it.third }.thenBy { if (it.second < com.pova.ui.data.SearchMatch.NOT_LIKE_IT) it.first.title.length else 0 })
            .map { it.first }
    }
    val all = com.pova.ui.data.mergeTitles(matches)
    val genres = (local + all).flatMap { it.genres }.map { it.trim() }.filter { it.isNotBlank() }
        .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(12).map { it.key }
    val shelves = com.pova.ui.data.Shelves(local + remote, known)
    val unsure = if (filter == "All") emptyList() else all.filter { shelves.of(it) == com.pova.ui.data.Shelf.UNSURE }
    val wanted = all.filter { item ->
        val typeOk = when (filter) {
            "Movies" -> shelves.of(item) == com.pova.ui.data.Shelf.MOVIE
            "Series" -> shelves.of(item) == com.pova.ui.data.Shelf.SERIES
            "TV Shows" -> shelves.of(item) == com.pova.ui.data.Shelf.TV_SHOW
            else -> true
        }
        typeOk && (genre == "All Genres" || item.genres.any { it.equals(genre, ignoreCase = true) })
    }
    // Whatever the order, what was looked for comes before titles that only an add-on thinks are alike.
    val match = com.pova.ui.data.SearchMatch(q)
    val fits = if (q.isEmpty() || sortBy == "Default") emptySet() else wanted.filterTo(HashSet()) { item -> (listOf(item) + item.alternatives).any { match.distance(it.title) < com.pova.ui.data.SearchMatch.NOT_LIKE_IT } }
    return FoundTitles(
        when (sortBy) {
            "Newest" -> wanted.sortedWith(compareByDescending<CatalogItem> { it in fits }.thenByDescending { it.year.take(4).toIntOrNull() ?: 0 })
            "Top Rated" -> wanted.sortedWith(compareByDescending<CatalogItem> { it in fits }.thenByDescending { it.rating.toFloatOrNull() ?: 0f })
            else -> wanted
        }, genres, unsure,
    )
}

@Composable
fun CategoryGridScreen(row: CatalogRow, state: PovaAppState) {
    val pages = remember(row.key) { state.catalogPages(row) }.collectAsLazyPagingItems()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    Column(
        modifier = Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = PovaSpace.page),
        verticalArrangement = Arrangement.spacedBy(PovaSpace.roomy),
    ) {
        Spacer(Modifier.height(PovaSpace.hair))
        PageTitle(row.shownTitle(state), onBack = { state.categoryRow = null })
        LazyVerticalGrid(
            columns = if (isWide) GridCells.Adaptive(138.dp) else GridCells.Fixed(3),
            horizontalArrangement = Arrangement.spacedBy(PovaSpace.snug),
            verticalArrangement = Arrangement.spacedBy(PovaSpace.roomy),
            contentPadding = PaddingValues(bottom = PovaSpace.dock),
        ) {
            items(pages.itemCount, key = pages.itemKey { "${it.type}:${it.id}" }) { index ->
                val item = pages[index] ?: return@items
                PosterTile(state, item)
            }
            when (pages.loadState.append) {
                is LoadState.Loading -> item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.fillMaxWidth().padding(18.dp), contentAlignment = Alignment.Center) { PovaInfinityLoader() }
                }
                is LoadState.Error -> item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                        OptPill("Couldn't load more. Try again", false) { pages.retry() }
                    }
                }
                else -> Unit
            }
        }
    }
}

@Composable
fun LibraryScreen(state: PovaAppState) {
    val c = LocalPovaColors.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val subTab = state.librarySubTab

    Column(
        modifier = Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = PovaSpace.page),
        verticalArrangement = Arrangement.spacedBy(PovaSpace.roomy),
    ) {
        Spacer(Modifier.height(PovaSpace.hair))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            ScreenTitle("Library", Modifier.weight(1f))
            RoundButton(Icons.Rounded.Search, "Search", tint = c.accent) { state.currentTab = MainTab.SEARCH }
        }

        SegmentTrack(
            listOf("Saved", "Lists", "Upcoming", "Downloads"), subTab, byWords = true, onPass = { state.session.tap() },
            label = { if (it == "Saved" && state.savedItems.isNotEmpty()) "$it · ${state.savedItems.size}" else it },
        ) { state.librarySubTab = it }

        if (subTab == "Saved") {
            if (state.savedItems.isEmpty()) {
                Box(Modifier.fillMaxWidth().padding(top = 24.dp)) {
                    EmptyMessageCard(
                        title = "Your library is empty",
                        message = "Tap My List on any movie or series to save it here for quick access.",
                        iconText = "",
                        actionLabel = "Browse Catalog",
                        onAction = { state.currentTab = MainTab.SEARCH },
                    )
                }
            } else {
                val last = state.savedItems.first()
                val rest = state.savedItems.toList().eachOnce().drop(1)
                LazyVerticalGrid(
                    columns = if (isWide) GridCells.Adaptive(138.dp) else GridCells.Fixed(3),
                    horizontalArrangement = Arrangement.spacedBy(PovaSpace.snug),
                    verticalArrangement = Arrangement.spacedBy(PovaSpace.roomy),
                    contentPadding = PaddingValues(bottom = PovaSpace.dock),
                ) {
                    item(key = "last", span = { GridItemSpan(maxLineSpan) }) {
                        val spot = rememberPosterSpot()
                        val picture = last.backgroundUrl ?: last.posterUrl
                        BigCard(
                            picture, last.title, Modifier.widthIn(max = 620.dp), eyebrow = "Last saved", facts = last.facts(), score = last.score(), spot = spot, logos = remember(last) { last.heroArt("logo") },
                            onClick = { state.openDetails(last, spot, picture) },
                        ) {
                            MainButton(if (last.isSeries) "Episodes" else "Play", Modifier.weight(1f)) {
                                state.openDetails(last, spot, picture)
                                if (!last.isSeries) state.openStreamPicker(last, last.id, last.title)
                            }
                            RoundButton(Icons.Rounded.Info, "Details", size = 48.dp) { state.openDetails(last, spot, picture) }
                            RoundButton(Icons.Rounded.Bookmark, "Remove from Library", tint = c.accent, size = 48.dp) { state.toggleSaved(last) }
                        }
                    }
                    items(rest, key = { "${it.type}:${it.id}" }) { PosterTile(state, it) }
                }
            }
        } else when (subTab) {
            "Lists" -> OwnLists(state)
            "Upcoming" -> ComingSoon(state)
            else -> DownloadShelf(state)
        }
    }
}

private val releaseSuffix = Regex("""(?i)\s*(?:\[[^\]]*]|\((?:19|20)\d{2}\)|[–—-]\s*(?:netflix original|web-dl|full movie)|(?:480|720|1080|2160)p\b).*$""")
internal fun titleKey(title: String) = title.lowercase().replace(releaseSuffix, "").trim()

@kotlin.OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun Modifier.posterActions(state: PovaAppState, item: CatalogItem, spot: PosterSpot? = null, pick: Boolean = false) = combinedClickable(
    interactionSource = null, indication = androidx.compose.foundation.LocalIndication.current,
    onClick = { state.openDetails(item, spot, item.posterUrl ?: item.backgroundUrl) },
    onLongClick = { if (pick) state.holdPick(item) else state.posterPopupItem = item },
)

/** Said when no add-on can give anything: none was added, or all of them are switched off. */
@Composable
internal fun NoSources(state: PovaAppState) {
    if (state.installedAddons.isEmpty()) EmptyMessageCard(
        title = "No add-ons yet",
        message = "Add one in Settings, under Add-ons, to see films and series here.",
        iconText = "!",
    ) else EmptyMessageCard(
        title = "Your add-ons are switched off",
        message = "Switch one on in Settings, under Add-ons, and its films come back.",
        iconText = "!",
    )
}
