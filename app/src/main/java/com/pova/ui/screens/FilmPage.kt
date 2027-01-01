@file:kotlin.OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.pova.ui.screens

import com.pova.ui.components.pictureCard
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.foundation.layout.widthIn
import com.pova.ui.data.isShow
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
import androidx.compose.foundation.lazy.LazyListScope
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import coil3.request.allowHardware
import coil3.request.transformations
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
import com.pova.ui.components.PovaSwitch
import com.pova.ui.components.accentFill
import com.pova.ui.components.pane
import com.pova.ui.components.RealPosterImage
import com.pova.ui.components.sparePoster
import com.pova.ui.data.AppUpdater
import com.pova.ui.data.CatalogItem
import com.pova.ui.data.CatalogRow
import com.pova.ui.data.PovaStorage
import com.pova.ui.data.hasName
import com.pova.ui.model.MainTab
import com.pova.ui.model.PosterSize
import com.pova.ui.model.PovaAppState
import com.pova.ui.theme.LocalPovaColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.pova.ui.components.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.heightIn

/** Movies and series share the same artwork height, capped on short screens. */
@Composable
internal fun pageArtHeight(): Dp =
    500.dp.coerceAtMost((LocalConfiguration.current.screenHeightDp * 0.78f).dp.coerceAtLeast(260.dp))

/** A picture that a better one may follow. The one before stays below until the next has faded in, so the page is never empty. */
@Composable
private fun PagePicture(url: String?, soft: Boolean, name: String, modifier: Modifier, /** Seen softly while the first picture is on its way. */ standIn: String? = null, /** Of a soft one: where the clear part above ends. */ clear: ClosedFloatingPointRange<Float> = 0.46f..0.76f, onFailed: (Throwable) -> Unit) {
    val context = LocalContext.current
    val wanted = url?.let { it to soft }
    var shown by remember(name) { mutableStateOf<Pair<String, Boolean>?>(null) }
    var before by remember(name) { mutableStateOf<Pair<String, Boolean>?>(null) }
    LaunchedEffect(shown) { delay(400); before = null }
    val early = standIn?.takeIf { !soft && it.isNotBlank() && it != url && takesLong(name) }?.let { it to true }
    val below = if (shown != wanted) shown ?: early else before
    Box(modifier) {
        // One place for each picture, so that it stays as it is when it goes from the top to below the next.
        for (picture in listOfNotNull(below, wanted).distinct()) androidx.compose.runtime.key(picture) {
            coil3.compose.AsyncImage(
                model = remember {
                    coil3.request.ImageRequest.Builder(context).data(picture.first).crossfade(320)
                        .apply { if (picture.second) size(SoftPicture.SIDE).allowHardware(false).transformations(SoftPicture) }.build()
                },
                contentDescription = name.takeIf { picture == wanted }, contentScale = androidx.compose.ui.layout.ContentScale.Crop, alignment = Alignment.TopCenter,
                onSuccess = { if (picture == wanted && shown != picture) { before = shown ?: early; shown = picture } },
                onError = { if (picture == wanted) onFailed(it.result.throwable) }, modifier = Modifier.fillMaxSize(),
            )
            // The upper part of a poster is clear. Its printed name is nearly always further down, where only the soft one is left.
            if (picture.second && picture == wanted) coil3.compose.AsyncImage(
                model = remember { coil3.request.ImageRequest.Builder(context).data(picture.first).crossfade(320).build() },
                contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, alignment = Alignment.TopCenter,
                modifier = Modifier.fillMaxSize().meltDown(clear.start, clear.endInclusive),
            )
        }
    }
}

/** The parts of the page below the description. */
internal enum class PageTab(val label: String) { EPISODES("Episodes"), ALIKE("More like this"), DETAILS("Details & cast") }

/** Where the tabs stand in the list: right below the picture and its words. */
private const val TAB_PLACE = 1

/** How long the page waits for a logo before the name stands in for it. */
private const val ART_PATIENCE_MS = 1_500L

/** Smaller letters for long names, so that the whole name can be read. */
internal fun pageNameSize(name: String) = when {
    name.length > 60 -> 20.sp
    name.length > 40 -> 24.sp
    name.length > 22 -> 28.sp
    else -> 34.sp
}

/** At least [least] high. What needs more grows up over the picture, so that nothing below it moves. */
private fun Modifier.growUp(least: Dp) = layout { measurable, limits ->
    val room = least.roundToPx()
    val placeable = measurable.measure(limits.copy(minHeight = room, maxHeight = androidx.compose.ui.unit.Constraints.Infinity))
    layout(placeable.width, room) { placeable.place(0, room - placeable.height) }
}

/** Season 0 holds what belongs to no season. */
internal fun seasonName(season: Int) = if (season == 0) "Specials" else "Season $season"

internal fun relatedTitles(item: CatalogItem, original: CatalogItem, candidates: List<CatalogItem>): List<CatalogItem> {
    val ignored = setOf("the", "and", "with", "from", "that", "this", "movie", "series", "other", "live", "season", "part", "hindi", "telugu", "tamil", "english")
    val separator = Regex("[^\\p{L}\\p{N}]+")
    fun words(text: String) = text.lowercase().split(separator).filter { it.length >= 3 && it !in ignored }.toSet()
    fun genres(t: CatalogItem) = t.genres.map { it.trim().lowercase() }.filter { it.isNotBlank() && it !in ignored }.toSet()
    val names = words(titleKey(item.title)) + words(titleKey(original.title))
    val excluded = setOf(titleKey(item.title), titleKey(original.title))
    val tags = genres(item) + genres(original)
    val topics = words(item.description).filter { it.length >= 6 }.toSet()
    return candidates.mapNotNull { candidate ->
        if (candidate.id == item.id || candidate.id == original.id || candidate.title.equals(item.title, true) ||
            candidate.title.equals(original.title, true) || candidate.type.equals("tv", true)) return@mapNotNull null
        val name = titleKey(candidate.title)
        if (name.isBlank() || name in excluded || candidate.posterUrl.isNullOrBlank()) return@mapNotNull null
        val sharedNames = words(name).intersect(names)
        val sharedGenres = genres(candidate).intersect(tags)
        val sharedTopics = if (topics.isEmpty()) 0 else words(candidate.description).intersect(topics).size
        if (sharedNames.size < 2 && sharedGenres.isEmpty() && sharedTopics < 2) return@mapNotNull null
        val score = sharedNames.size * 6 + sharedGenres.size * 4 + sharedTopics.coerceAtMost(4) +
            (if (candidate.type == original.type) 1 else 0) +
            (if (item.language.isNotBlank() && item.language == candidate.language) 1 else 0)
        candidate to score
    }.sortedByDescending { it.second }.map { it.first }.distinctBy { it.type to it.id }.distinctBy { titleKey(it.title) }.take(12)
}

/** One line of the table with details. A name stays as it is in every language. */
internal class DetailRow(val label: String, val value: String, val isName: Boolean = false)

/** 2026-05-12 as people write it. Anything else stays as it came. */
private fun dayOf(date: String): String = runCatching {
    java.time.LocalDate.parse(date).format(java.time.format.DateTimeFormatter.ofPattern("d MMMM yyyy", com.pova.ui.data.Lang.locale))
}.getOrDefault(date)

/** Everything that is known about a title. The add-on comes first, and TMDB fills what it left out. */
internal fun detailRows(
    item: CatalogItem, meta: com.pova.ui.data.FullMeta?, facts: com.pova.ui.data.TitleFacts, length: String, seasons: Int, episodes: Int,
): List<DetailRow> = buildList {
    fun said(text: String) = text.trim().takeUnless { it.equals("null", true) || it.equals("N/A", true) }.orEmpty()
    fun row(label: String, value: String, isName: Boolean = false) { if (said(value).isNotEmpty()) add(DetailRow(label, said(value), isName)) }
    fun List<String>.line(most: Int = Int.MAX_VALUE) = map(::said).filter { it.isNotEmpty() }.distinct().take(most).joinToString(", ")
    fun money(dollars: Long) = if (dollars > 0L) "$" + String.format(java.util.Locale.US, "%,d", dollars) else ""
    fun count(number: Int) = if (number > 0) "$number" else ""
    if (!facts.originalTitle.equals(item.title, true)) row("Original title", facts.originalTitle, isName = true)
    row("Status", statusWord(said(item.status).ifEmpty { facts.status }))
    if (facts.released.isNotBlank()) row("Release date", dayOf(facts.released)) else row("Release Info", com.pova.ui.components.yearLabel(item.year))
    row("Seasons", count(maxOf(seasons, facts.seasons)))
    row("Episodes", count(maxOf(episodes, facts.episodes)))
    row("Runtime", length)
    row("Genres", item.genres.ifEmpty { facts.genres }.line())
    row("Age rating", said(item.certification).ifEmpty { facts.age })
    row("Advisory", facts.advisories.ifEmpty { item.advisories.ifEmpty { meta?.item?.advisories.orEmpty() } }.line())
    row("Origin Country", said(item.country).ifEmpty { facts.countries.line() })
    row("Original Language", said(item.language).ifEmpty { facts.language })
    row("Created by", facts.creators.line(), isName = true)
    row("Director", meta?.director.orEmpty().line().ifEmpty { facts.directors.line() }, isName = true)
    row("Writer", meta?.writer.orEmpty().line().ifEmpty { facts.writers.line() }, isName = true)
    row("Network", facts.networks.line(3), isName = true)
    row("Studio", facts.studios.line(4), isName = true)
    row("Budget", money(facts.budget))
    row("Box office", money(facts.revenue))
    row("Awards", item.awards)
}

@Composable
fun ContentDetailsScreen(baseItem: CatalogItem, state: PovaAppState) {
    val c = LocalPovaColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // How often a connection came back: what could not be had before is asked for again.
    val round = com.pova.ui.components.Connection.round
    LaunchedEffect(baseItem, round) {
        state.loadDetails(baseItem, context.applicationContext)
    }
    val meta = state.detailsMeta
    val original = meta?.item ?: baseItem
    val omdbId = sequenceOf(original.imdbKey, original.id, baseItem.imdbKey, baseItem.id)
        .filterNotNull().firstOrNull { it.matches(Regex("tt[0-9]+")) }
    val omdbKey = state.settings.omdbKey.takeIf { state.settings.omdbEnabled && !original.isLive }.orEmpty()
    var fallback by remember(baseItem, omdbId, omdbKey) { mutableStateOf<com.pova.ui.data.OmdbFacts?>(null) }
    LaunchedEffect(baseItem, omdbId, omdbKey, round) {
        if (omdbKey.isNotBlank() && omdbId != null && state.selectedDetails == baseItem) {
            fallback = com.pova.ui.data.Omdb.lookup(context.cacheDir, omdbKey, omdbId, !state.isOffline)
        }
    }
    val item = fallback?.fill(original, state.details.extras.facts.age) ?: original
    // Catalogs rarely carry an age rating; the page itself does.
    LaunchedEffect(item.certification, state.isKids) {
        if (state.isKids && com.pova.ui.data.KidsRules.isRatedOlder(item) && !state.mayWatch(item)) {
            state.toastMessage = "This one is not for kids"
            state.showStreamPicker = false
            state.activePlayer = null
            state.selectedDetails = null
        }
    }
    val catalogSnapshot = state.catalogRows.toList()
    val country = watchCountry(state)
    // Cast and facts can arrive after the main metadata, even on a cached page.
    val kids = state.isKids
    var loadingFacts by remember(baseItem, country, kids) {
        mutableStateOf(!kids && !baseItem.isLive && state.details.canLoadFacts)
    }
    val firstRound = remember(baseItem, country, kids) { round }
    LaunchedEffect(baseItem, country, kids, round) {
        if (round != firstRound && state.details.extras.isKnown) return@LaunchedEffect
        if (!kids) try {
            state.details.loadExtras(baseItem, country) { loadingFacts = false }
        } finally {
            loadingFacts = false
        }
    }
    val extras = state.details.extras
    val hero = state.heroItems.firstOrNull {
        it.id == baseItem.id && it.type == baseItem.type && it.addonBaseUrl == baseItem.addonBaseUrl
    }
    val headerGenres = state.catalog.headerGenres(hero, item.genres, baseItem.genres, extras.facts.genres)
    if (hero != null && headerGenres.isNotEmpty()) {
        LaunchedEffect(hero, headerGenres) { state.catalog.rememberHeaderGenres(hero, headerGenres) }
    }
    val related = remember(baseItem) { com.pova.ui.model.Later<List<CatalogItem>>(emptyList()) }
    val sameGenres = state.details.sameGenres
    val relatedItems = related.of(item.title, item.genres, item.description, extras.similar, sameGenres, catalogSnapshot) {
        val all = catalogSnapshot.flatMap { it.items }
        // A title that an add-on has too is opened as the add-on's own.
        val alike = extras.similar.ifEmpty { sameGenres }
        (if (extras.similar.isEmpty()) relatedTitles(item, baseItem, all) else emptyList()) + alike.map { other -> all.firstOrNull { with(com.pova.ui.data.TitleMatch) { it same other } } ?: other }
    }.let { found -> remember(found) { found.distinctBy { it.type to it.id }.distinctBy { if (it.hasName) titleKey(it.title) else it.id }.take(21) } }.filter { "${it.type}:${it.id}" !in state.library.hiddenPicks }
    // When nobody can say what is alike: what stands next to it in its own row.
    val neighbours = remember(baseItem, catalogSnapshot) {
        catalogSnapshot.firstOrNull { row -> row.items.any { it.id == baseItem.id && it.type == baseItem.type && it.addonBaseUrl == baseItem.addonBaseUrl } }
            ?.items.orEmpty().filter { it.id != baseItem.id && !it.isLive && !it.posterUrl.isNullOrBlank() }.take(21)
    }
    val art = state.details.art
    var awaitingPicture by remember(baseItem.id,baseItem.type) { mutableStateOf(true) }
    LaunchedEffect(baseItem.id,baseItem.type) {
        delay(minOf(1_000L, ART_PATIENCE_MS))
        awaitingPicture = false
    }
    val waitForPicture = holdFallback(awaitingPicture, state.details.isLookingForArt && state.details.usesArt, item.isLive, art)
    var patient by remember(baseItem.id) { mutableStateOf(true) }
    LaunchedEffect(baseItem.id) { delay(ART_PATIENCE_MS); patient = false }
    // Without a connection there is nothing to wait for.
    val waiting = patient && !state.isOffline && art?.logos.isNullOrEmpty() && (state.details.isLookingForArt || state.isLoadingDetails)
    val logos = remember(item, art, waiting) { if (waiting) item.pageLogos(null).filterNot { "images.metahub.space" in it } else item.pageLogos(art) }
    val margin = pageMargin(760.dp)
    var expanded by remember { mutableStateOf(false) }
    var isCut by remember { mutableStateOf(false) }
    val length = lengthLabel((meta?.runtime?.ifBlank { item.runtime } ?: item.runtime).ifBlank { extras.facts.runtime })
    val isLoading = state.isLoadingDetails || state.details.isAskingAgain
    val loadingSummary = isLoading || state.details.loadingSummary
    val description = item.description.ifBlank { baseItem.description }

    // Where this title was left, also when it was opened from a row that does not know.
    val left = state.library.continueWatching.firstOrNull { it.id == item.id && it.type == item.type } ?: item
    // Once each: see eachOnce.
    val episodes = remember(meta) { meta?.episodes.orEmpty().distinctBy(::episodeKey) }
    val seasons = remember(episodes) { episodes.map { it.season }.distinct().sortedBy { if (it == 0) Int.MAX_VALUE else it } }
    val current = episodes.firstOrNull { it.id == left.lastEpisodeId }
    var selectedSeason by remember(seasons) { mutableStateOf(current?.season ?: seasons.firstOrNull() ?: 1) }
    LaunchedEffect(baseItem, episodes, selectedSeason, round) {
        val here = episodes.filter { it.season == selectedSeason }
        if (here.any { it.thumbnail.isNullOrBlank() || it.overview.isBlank() }) state.details.loadStills(item, selectedSeason)
    }
    LaunchedEffect(baseItem, episodes, selectedSeason, state.tmdbRatingMapEnabled, round) { if (episodes.isNotEmpty() && !item.isLive) state.details.loadScores(item, selectedSeason) }
    val seasonScores = remember(episodes, selectedSeason, state.details.episodeScores[selectedSeason]) { episodeScores(episodes.filter { it.season == selectedSeason }, state.details.episodeScores[selectedSeason]) }
    // Once there was something to see it stays, also for a season without scores.
    var hasMap by remember(baseItem, state.tmdbRatingMapEnabled) { mutableStateOf(false) }
    if (seasonScores.isNotEmpty() && state.tmdbRatingMapEnabled && !item.isLive) hasMap = true
    fun play() {
        val first = current ?: episodes.minWithOrNull(compareBy({ if (it.season == 0) Int.MAX_VALUE else it.season }, { it.episode }))
        val video = left.lastEpisodeId ?: first?.id ?: item.id
        val label = left.lastEpisodeLabel ?: first?.let { "S${it.season} · E${it.episode}" } ?: item.title
        val title = item.copy(positionMs = left.positionMs, durationMs = left.durationMs, lastEpisodeId = left.lastEpisodeId, lastEpisodeLabel = left.lastEpisodeLabel)
        scope.launch {
            // Pressed before the page knew the number that add-ons ask for.
            val real = state.details.withImdb(title)
            state.openStreamPicker(real, if (video == title.id) real.id else video, label)
        }
    }

    // Asked once for the badge, the countdown and the calendar. Later again when the page learns the number or the genres.
    var broadcast by remember(baseItem.id) { mutableStateOf<com.pova.ui.data.Broadcast?>(null) }
    LaunchedEffect(baseItem.id, item.id, item.imdbKey, com.pova.ui.data.OptionalMedia.canAir(item), state.settings.airing, state.isOffline) {
        broadcast = if (!state.settings.airing || state.isOffline || item.isLive || !com.pova.ui.data.OptionalMedia.canAir(item)) null
        else try { com.pova.ui.data.OptionalMedia.airing(item) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { null }
    }
    val badge = if (!item.isShow || item.isLive) null else {
        val marks = state.library.watchedEpisodes
        val whole = state.isWatched(item)
        remember(episodes, broadcast, extras.facts, item.status, marks, whole) {
            com.pova.ui.data.showBadge(episodes, broadcast, extras.facts.next, item.status.ifBlank { extras.facts.status }, { state.isEpisodeWatched(item, it) })
        }
    }

    // What the page is about comes first; everything else has a tab of its own.
    val tabs = remember(item.isShow || episodes.isNotEmpty(), item.isLive) {
        if (item.isLive) emptyList() else if (item.isShow || episodes.isNotEmpty()) listOf(PageTab.EPISODES, PageTab.ALIKE, PageTab.DETAILS) else listOf(PageTab.DETAILS, PageTab.ALIKE)
    }
    var pickedTab by androidx.compose.runtime.saveable.rememberSaveable(baseItem.type, baseItem.id) { mutableStateOf<PageTab?>(null) }
    val tab = pickedTab?.takeIf { it in tabs } ?: tabs.firstOrNull()
    val places = remember(baseItem.type, baseItem.id) { HashMap<PageTab, Pair<Int, Int>>() }
    // Three on every phone, more where there is more room.
    val perRow = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.let { if (it < 600) 3 else (it / 150).coerceIn(4, 8) }
    var choosesDownloads by remember(baseItem.id) { mutableStateOf(false) }

    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val turn = rememberTabTurn(baseItem.id, tabs.indexOf(tab))
    val seasonTurn = rememberTabTurn(baseItem.id, seasons.indexOf(selectedSeason))
    fun openTab(next: PageTab) {
        // Asked for now: what the button remembers from when it was drawn can be old.
        val open = pickedTab?.takeIf { it in tabs } ?: tabs.firstOrNull()
        if (next == open) return
        val here = listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
        open?.let { places[it] = here }
        // Each one is found again where it was left. A new one begins at its top, unless the picture above is still in sight.
        val there = places[next] ?: if (here.first >= TAB_PLACE) TAB_PLACE to 0 else here
        pickedTab = next
        listState.requestScrollToItem(there.first, there.second)
    }
    val scrollOffsetPx by remember {
        androidx.compose.runtime.derivedStateOf {
            if (listState.firstVisibleItemIndex == 0) listState.firstVisibleItemScrollOffset else 1200
        }
    }
    val headerProgress by remember {
        androidx.compose.runtime.derivedStateOf {
            ((scrollOffsetPx - 260f) / 180f).coerceIn(0f, 1f)
        }
    }

    LaunchedEffect(listState) {
        androidx.compose.runtime.snapshotFlow { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < 60 }
            .collect { state.posterFlight.pageAtTop = it }
    }

    // Read while drawing, so that the whole page fades to the colour of the picture together and nothing is built anew for it.
    val live = com.pova.ui.theme.LocalLiveAccent.current
    fun accentNow() = live?.value ?: c.accent
    fun pageNow() = com.pova.ui.theme.pagePaint(c.look, accentNow())
    Box(
        Modifier.fillMaxSize().drawBehind {
            val (page, card) = pageNow()
            drawRect(page)
            drawRect(Brush.verticalGradient(0f to accentNow().copy(alpha = 0.30f), 0.42f to card.copy(alpha = 0.72f), 0.82f to page, 1f to page))
        },
    ) {
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 48.dp)) {
            item {
                val artHeight = pageArtHeight()
                Box(Modifier.fillMaxWidth()) {
                    Box(Modifier.fillMaxWidth().height(artHeight).clipToBounds()) {
                        val upright = !isWide
                        val pictures = remember(item, art, upright) { item.pagePictures(art, upright) }
                        var picture by remember(item.id, pictures, com.pova.ui.components.Connection.round) { mutableStateOf(GonePictures.next(pictures)) }
                        val wide = pictures.getOrNull(picture).takeUnless { waitForPicture }
                        // A poster has the name printed on it. As the first and the last choice it is only colour and light behind the logo.
                        val poster = (item.posterUrl ?: baseItem.posterUrl ?: item.sparePoster)?.takeIf { !waitForPicture && wide == null && it.isNotBlank() }
                        PagePicture(
                            wide ?: poster,
                            // Once TMDB has had its say: below the clear upper part, a printed name must not show through the real one.
                            soft = !item.isLive && (wide == null || (art != null && mayHaveLetters(wide, art))), item.title,
                            Modifier.fillMaxSize().graphicsLayer {
                                translationY = scrollOffsetPx * 0.42f
                                scaleX = 1.04f
                                scaleY = 1.04f
                            }.meltDown(0.42f, 0.98f),
                            // A wide picture is cut to fit, so its printed name is larger and begins higher up than on a poster.
                            standIn = item.posterUrl?.takeUnless { waitForPicture || art?.wide != null || art?.tall != null }, clear = if (wide == null) 0.46f..0.76f else 0.34f..0.58f,
                        ) { why -> if (wide != null) { GonePictures.note(wide, why); picture = GonePictures.next(pictures, picture + 1) } }
                        Box(
                            Modifier.fillMaxSize().drawBehind {
                                drawRect(
                                    Brush.verticalGradient(
                                        0f to Color.Black.copy(alpha = 0.36f), 0.20f to Color.Transparent, 0.46f to Color.Transparent,
                                        0.74f to pageNow().first.copy(alpha = 0.42f), 1f to Color.Transparent,
                                    ),
                                )
                            },
                        )
                    }
                    Column(
                        Modifier.fillMaxWidth().padding(top = artHeight - 200.dp, start = margin, end = margin),
                        Arrangement.spacedBy(PovaSpace.medium), Alignment.CenterHorizontally,
                    ) {
                        Box(Modifier.fillMaxWidth().growUp(86.dp), Alignment.BottomCenter) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(PovaSpace.small)) {
                            badge?.let { BadgePill(it) }
                            TitleLogo(
                                if (item.hasName) item.title else if (state.isLoadingDetails || state.details.isAskingAgain) "" else com.pova.ui.data.Lang.t("No name from this add-on"), logos, waiting = waiting, standIn = !patient || state.isOffline, height = 86.dp, width = 0.86f, size = pageNameSize(item.title), lines = 4, centred = true, alignment = Alignment.BottomCenter,
                            )
                            }
                        }
                        val mdbImdbId = (item.imdbKey?.takeIf { it.isNotBlank() } ?: item.id).takeIf { it.matches(Regex("tt[0-9]+")) }
                    var primaryRatings by remember(mdbImdbId, state.mdblistApiKey) { mutableStateOf<com.pova.ui.data.MdbListRatings?>(null) }
                    LaunchedEffect(mdbImdbId, state.mdblistApiKey, item.isSeries, state.mdblistMasterEnabled) {
                        if (mdbImdbId != null && state.mdblistMasterEnabled && state.mdblistApiKey.isNotBlank()) {
                            primaryRatings = com.pova.ui.data.MdbList(state.mdblistApiKey).ratings(mdbImdbId, item.isSeries)
                        } else {
                            primaryRatings = null
                        }
                    }
                        val mdbRatings = fallback?.scores(primaryRatings, item.score() != null) ?: primaryRatings
                        topTenPlace(state, item)?.let { TopTenPlace(it) }
                        val seasonCount = seasons.count { it > 0 }
                        fun headerFacts(genres: List<String>) = listOf(
                            if (seasonCount > 1) "$seasonCount seasons" else com.pova.ui.components.yearLabel(item.year.ifBlank { baseItem.year }),
                            genres.joinToString(" · "),
                            length.takeIf { episodes.isEmpty() }.orEmpty(),
                        ).filter { it.isNotBlank() && !it.equals("null", true) && it != "N/A" }.joinToString(" · ")
                        val facts = headerFacts(headerGenres)
                        if (facts.isEmpty() && (loadingSummary || loadingFacts)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FactsSkeleton()
                                if (mdbRatings?.imdb == null || !state.mdblistImdbEnabled) {
                                    item.score()?.let { FactLine("", it, size = PovaTextSize.body) }
                                }
                            }
                        }
                        else FactLine(
                            facts, item.score().takeIf { mdbRatings?.imdb == null || !state.mdblistImdbEnabled },
                            Modifier.fillMaxWidth(), PovaTextSize.body, centred = true,
                            compactFacts = if (headerGenres.size == 2) headerFacts(headerGenres.take(1)) else null,
                        )
                        val frames = if (item.isLive) emptyList() else highlights(item, extras.facts, item.isShow || episodes.isNotEmpty())
                        if (frames.isNotEmpty()) HighlightFrames(frames)
                        mdbRatings?.let { ratings ->
                            val scores = if (fallback != null && (!state.mdblistMasterEnabled || state.mdblistApiKey.isBlank())) {
                                listOfNotNull(
                                    ratings.imdb?.let { ScoreSite.IMDB to it },
                                    ratings.tomatoes?.let { ScoreSite.TOMATOES to it },
                                    ratings.metacritic?.let { ScoreSite.METACRITIC to it },
                                )
                            } else scoresToShow(ratings, state)
                            val online = ratings.releasedDigital.takeIf { state.mdblistDigitalEnabled }
                            if (scores.isNotEmpty() || !online.isNullOrBlank()) ScoreLogos(scores, online)
                        }
                        MainButton(
                            when {
                                left.positionMs <= 0L -> "Play"
                                current != null -> "Resume · Episode ${current.episode}"
                                else -> "Resume"
                            },
                            Modifier.fillMaxWidth(), height = 52.dp,
                        ) { play() }
                        val liveTv = item.isLive
                        val saved = state.isSaved(item)
                        val watched = state.isWatched(item)
                        ActionRow(
                            buildList {
                                add(PageAction(if (saved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder, if (saved) "Saved" else "Save", saved) { state.toggleSaved(item) })
                                // Lists and sharing lead out of pova, or change what grown-ups made.
                                if (!liveTv && !state.isKids) add(
                                    PageAction(Icons.AutoMirrored.Rounded.PlaylistAdd, "Lists", state.library.lists.any { state.library.isIn(it, item) }) { state.shell.listsFor = item },
                                )
                                if (!liveTv) add(PageAction(Icons.Rounded.DoneAll, "Watched", watched) { state.toggleWatched(item) })
                                if (!liveTv) add(PageAction(Icons.Rounded.Download, "Download") { play() })
                                if (!state.isKids) add(
                                    PageAction(Icons.Rounded.Share, "Share") {
                        val shareText = buildString {
                            append("Check out ${item.title}")
                            if (item.year.isNotBlank()) append(" (${com.pova.ui.components.yearLabel(item.year)})")
                            if (item.id.startsWith("tt")) append("\nhttps://www.imdb.com/title/${item.id}/")
                        }
                        runCatching {
                            val sendIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(android.content.Intent.EXTRA_TEXT, shareText)
                            }
                            context.startActivity(android.content.Intent.createChooser(sendIntent, "Share ${item.title}"))
                        }
                                    },
                                )
                            },
                        )
                        if (description.isNotBlank()) {
                            NameText(
                                description, color = Color.White.copy(alpha = 0.80f), fontSize = PovaTextSize.body, lineHeight = 21.sp,
                                maxLines = if (expanded) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                onTextLayout = { if (!expanded) isCut = it.hasVisualOverflow },
                                modifier = Modifier.clickable(enabled = isCut, onClickLabel = if (expanded) "Less" else "More") { expanded = !expanded },
                            )
                            if (isCut) Text(
                                if (expanded) "Less" else "More", color = Color.White, fontSize = PovaTextSize.body, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clip(PovaShape.small).clickable { expanded = !expanded }.padding(horizontal = PovaSpace.medium, vertical = PovaSpace.hair),
                            )
                        } else if (loadingSummary) StorySkeleton()
                    }
                }
            }

            if (tabs.isNotEmpty()) item(key = "tabs") {
                SegmentTrack(tabs, tab, { it?.label.orEmpty() }, Modifier.padding(start = margin, end = margin, top = PovaSpace.large), textSize = PovaTextSize.small, byWords = true) { next -> if (next != null) openTab(next) }
            }

            with(turn.of(this)) {
            if (tab == PageTab.EPISODES) {
                if (isLoading && episodes.isEmpty() && item.isShow && !item.isLive) item { EpisodesSkeleton(margin) }

                broadcast?.let { next ->
                item(key = "broadcast") {
                    Countdown(next, Modifier.padding(start = margin, end = margin, top = PovaSpace.large))
                } }
                if (episodes.isNotEmpty() && hasMap) item(key = "rating map ${baseItem.id}") {
                    RatingMap(seasons, selectedSeason, episodes.filter { it.season == selectedSeason }, seasonScores, Modifier.padding(start = margin, end = margin, top = PovaSpace.large)) { selectedSeason = it }
                }

                if (episodes.isNotEmpty()) {
                    item(key = "seasons") {
                        val row = androidx.compose.foundation.lazy.rememberLazyListState()
                        // Also when it was chosen in the rating map. One before it stays in sight.
                        LaunchedEffect(selectedSeason, seasons) { row.animateScrollToItem((seasons.indexOf(selectedSeason) - 1).coerceAtLeast(0)) }
                        LazyRow(
                            Modifier.padding(top = PovaSpace.large, bottom = PovaSpace.medium), row,
                            contentPadding = PaddingValues(horizontal = margin), horizontalArrangement = Arrangement.spacedBy(PovaSpace.small),
                        ) { items(seasons) { s -> OptPill(seasonName(s), selectedSeason == s) { selectedSeason = s } } }
                    }
                    val shown = episodes.filter { it.season == selectedSeason }
                    val stills = state.details.stills
                    val hasStories = shown.any { it.overview.isNotBlank() || !stills[it.season to it.episode]?.story.isNullOrBlank() }
                    item(key = "season tools") {
                        SeasonTools(state, item, shown, episodes, Modifier.padding(horizontal = margin)) { choosesDownloads = true }
                    }
                    item(key = "stories ${baseItem.id} $selectedSeason") {
                        val row = androidx.compose.foundation.lazy.rememberLazyListState(
                            shown.indexOfFirst { it.id == current?.id }.coerceAtLeast(0)
                        )
                        val width = (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp * .74f).dp.coerceAtMost(360.dp)
                        // Another season comes softly; it is a new row, so it begins at its own place.
                        LazyRow(seasonTurn.moving.padding(top = 12.dp), state = row, contentPadding = PaddingValues(horizontal = margin),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            flingBehavior = androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior(row, androidx.compose.foundation.gestures.snapping.SnapPosition.Start)) {
                            itemsIndexed(shown, key = { _, ep -> episodeKey(ep) }) { _, ep ->
                                val still = stills[ep.season to ep.episode]
                                EpisodeRow(
                                    if (ep.overview.isBlank() && still != null) ep.copy(overview = still.story) else ep,
                                    ep.thumbnail?.ifBlank { null } ?: still?.picture ?: item.backgroundUrl ?: item.posterUrl,
                                    left.takeIf { ep.id == current?.id && it.positionMs > 0L },
                                    state.isEpisodeWatched(item, ep), state.isSpoiler(item, ep), hasStories,
                                    Modifier.width(width).clip(androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
                                        .background(Color.White.copy(alpha = .08f)),
                                    onMore = {
                                        state.episodePopup = com.pova.ui.model.EpisodePopup(item, if (ep.overview.isBlank() && still != null) ep.copy(overview = still.story) else ep, episodes,
                                            ep.thumbnail?.ifBlank { null } ?: still?.picture ?: item.backgroundUrl ?: item.posterUrl)
                                    },
                                ) { scope.launch { state.openStreamPicker(item, ep.id, "S${ep.season} · E${ep.episode} · ${ep.title}") } }
                            }
                        }
                    }
                }

                else if (!isLoading) item(key = "no episodes") { TabNote("No episodes from this source", margin) }

            }
            if (tab == PageTab.ALIKE) {
                extras.series?.let { series -> titleGrid(state, "collection", series.name, series.films, margin, perRow, here = item.id, years = true) }
                if (relatedItems.isNotEmpty()) titleGrid(state, "alike", com.pova.ui.data.Lang.t("More like this"), relatedItems, margin, perRow, picks = true)
                else if (!state.isLoadingDetails && !state.details.isAskingAgain && !baseItem.isLive && neighbours.isNotEmpty()) titleGrid(state, "neighbours", com.pova.ui.data.Lang.t("More from this row"), neighbours, margin, perRow)
                else if (extras.series == null) item(key = "no alike") {
                    if (loadingSummary || loadingFacts) Column(Modifier.padding(top = PovaSpace.large)) { PostersSkeleton(margin, perRow) } else TabNote("Nothing similar found yet", margin)
                }
            }
            if (tab == PageTab.DETAILS || tab == null) {
                val castList = meta?.castMembers.orEmpty().ifEmpty { meta?.cast.orEmpty().map { com.pova.ui.data.CastMember(name = it) } }.ifEmpty { extras.facts.cast }
                if (castList.isNotEmpty()) {
                    item(key = "cast") {
                        Spacer(Modifier.height(PovaSpace.large))
                        SerifTitle("Cast", Modifier.padding(horizontal = margin))
                        Spacer(Modifier.height(PovaSpace.snug))
                        LazyRow(contentPadding = PaddingValues(horizontal = margin), horizontalArrangement = Arrangement.spacedBy(PovaSpace.medium)) {
                            itemsIndexed(castList) { index, member -> CastFace(member, faces[index % faces.size]) { state.openActor(member) } }
                        }
                    }
                }

                else if ((isLoading || loadingFacts) && !item.isLive) item {
                    Spacer(Modifier.height(PovaSpace.large))
                    SerifTitle("Cast", Modifier.padding(horizontal = margin))
                    Spacer(Modifier.height(PovaSpace.snug))
                    CastSkeleton(margin)
                }

                if (extras.offers != null || extras.isNowhere) item(key = "services") { WhereToWatch(extras.offers, country, margin) }

                // Trailers Horizontal Carousel
                val trailers = if (state.isKids) emptyList() else meta?.trailers.orEmpty()
                if (trailers.isNotEmpty()) {
                    item(key = "trailers") {
                        Spacer(Modifier.height(PovaSpace.large))
                        SerifTitle("Trailers", Modifier.padding(horizontal = margin))
                        Spacer(Modifier.height(PovaSpace.snug))
                        LazyRow(contentPadding = PaddingValues(horizontal = margin), horizontalArrangement = Arrangement.spacedBy(PovaSpace.medium)) {
                            items(trailers, key = { it.ytId }) { tr ->
                                Column(
                                    modifier = Modifier
                                        .width(210.dp)
                                        .clickable {
                                            runCatching {
                                                val intent = android.content.Intent(
                                                    android.content.Intent.ACTION_VIEW,
                                                    android.net.Uri.parse(tr.watchUrl),
                                                )
                                                context.startActivity(intent)
                                            }
                                        },
                                    verticalArrangement = Arrangement.spacedBy(PovaSpace.tight),
                                ) {
                                    Box(Modifier.fillMaxWidth().height(118.dp).clip(PovaShape.control).background(Color.White.copy(0.06f))) {
                                        RealPosterImage(tr.thumbnailUrl, tr.title, Modifier.fillMaxSize())
                                        Box(
                                            modifier = Modifier.align(Alignment.Center).size(42.dp).clip(CircleShape).background(Color.Black.copy(0.68f)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Play Trailer", tint = Color.White, modifier = Modifier.size(24.dp))
                                        }
                                    }
                                    NameText(tr.title, color = Color.White.copy(0.88f), fontSize = PovaTextSize.small, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }

                // Movie / Series Details Table with clean hairline dividers
                val detailRows = detailRows(item, meta, extras.facts, length, seasons.count { it > 0 }, episodes.count { it.season > 0 })
                // What is known stands there at once; the rest of the table shows that it is on its way.
                val rowsToCome = if ((loadingSummary || loadingFacts) && !item.isLive) (6 - detailRows.size).coerceAtLeast(0) else 0
                if (detailRows.isNotEmpty() || rowsToCome > 0) {
                    item {
                        Spacer(Modifier.height(PovaSpace.page))
                        SerifTitle(if (item.isShow || episodes.isNotEmpty()) "Series details" else "Film details", Modifier.padding(horizontal = margin))
                        Spacer(Modifier.height(PovaSpace.small))
                        Column(
                            modifier = Modifier
                                .padding(horizontal = margin)
                                .fillMaxWidth()
                                .pictureCard(androidx.compose.foundation.shape.RoundedCornerShape(24.dp), fades = true)
                                .padding(horizontal = PovaSpace.roomy, vertical = PovaSpace.hair),
                        ) {
                            detailRows.forEachIndexed { idx, row ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = PovaSpace.medium),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    Text(row.label, color = Color.White.copy(0.55f), fontSize = PovaTextSize.body, modifier = Modifier.padding(end = 16.dp))
                                    NameText(
                                        if (row.isName) row.value else com.pova.ui.data.Lang.t(row.value), color = Color.White, fontSize = PovaTextSize.body, fontWeight = FontWeight.SemiBold,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.weight(1f),
                                    )
                                }
                                if (idx < detailRows.lastIndex) {
                                    Box(Modifier.fillMaxWidth().height(0.7.dp).background(Color.White.copy(alpha = 0.09f)))
                                }
                            }
                            if (rowsToCome > 0) DetailRowsSkeleton(rowsToCome)
                        }
                    }
                }

                // Fallback metadata summary card when addon returns sparse info (no empty black void)
                if (item.description.isBlank() && episodes.isEmpty() && !state.isLoadingDetails && !state.details.isAskingAgain) {
                    item {
                        Spacer(Modifier.height(PovaSpace.roomy))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = margin)
                                .pictureCard(androidx.compose.foundation.shape.RoundedCornerShape(24.dp), fades = true)
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(PovaSpace.small),
                        ) {
                            Text("Details", color = Color.White, fontSize = PovaTextSize.strong, fontWeight = FontWeight.Bold)
                            Row(horizontalArrangement = Arrangement.spacedBy(PovaSpace.small)) {
                                Text("Type", color = Color.White.copy(0.45f), fontSize = PovaTextSize.small, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(64.dp))
                                Text(if (item.isSeries) "Series" else if (item.isLive) "Live TV" else item.type.replaceFirstChar { it.uppercase() }, color = Color.White.copy(0.88f), fontSize = PovaTextSize.small)
                            }
                            if (item.addonName.isNotBlank()) {
                                Row(horizontalArrangement = Arrangement.spacedBy(PovaSpace.small)) {
                                    Text("Source", color = Color.White.copy(0.45f), fontSize = PovaTextSize.small, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(64.dp))
                                    NameText(item.addonName, color = Color.White.copy(0.88f), fontSize = PovaTextSize.small, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            Text(
                                "Additional synopsis, cast, and ratings were not provided by this source. Tap Play to load available streams.",
                                color = Color.White.copy(0.52f),
                                fontSize = PovaTextSize.small,
                                lineHeight = 16.sp,
                            )
                        }
                    }
                }

            }
            }
        }

        val showsName by remember { androidx.compose.runtime.derivedStateOf { headerProgress > 0.08f } }
        if (choosesDownloads) SeasonDownloads(state, item, episodes.filter { it.season == selectedSeason }, selectedSeason) { choosesDownloads = false }
        // The title follows once the picture has scrolled away.
        Row(
            Modifier.fillMaxWidth().drawBehind { if (headerProgress > 0f) drawRect(pageNow().first, alpha = headerProgress * 0.94f) }.statusBarsPadding()
                .padding(horizontal = PovaSpace.roomy, vertical = PovaSpace.snug).heightIn(min = 42.dp),
            Arrangement.spacedBy(PovaSpace.medium), Alignment.CenterVertically,
        ) {
            PictureButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back") { state.selectedDetails = null }
            Box(Modifier.weight(1f).graphicsLayer { alpha = headerProgress }, Alignment.Center) {
                if (showsName) TitleLogo(
                    item.title, logos, height = 34.dp, width = 0.92f, size = if (item.title.length > 22) PovaTextSize.strong else PovaTextSize.heading, lines = 2, centred = true, whiteWhenDark = true,
                )
            }
            // As wide as the Back button, so the title stays in the middle.
            Spacer(Modifier.width(42.dp))
        }
    }
}

/** Posters below each other, three beside each other on a phone. Each line is an item of the page, so only those in sight are there. */
private fun androidx.compose.foundation.lazy.LazyListScope.titleGrid(
    state: PovaAppState, key: String, name: String, titles: List<CatalogItem>, margin: Dp, perRow: Int, here: String? = null, years: Boolean = false, picks: Boolean = false,
) {
    item(key = key) { SerifName(name, Modifier.padding(start = margin, end = margin, top = PovaSpace.large, bottom = PovaSpace.snug)) }
    val lines = titles.chunked(perRow)
    items(lines.size, key = { "$key:" + lines[it][0].let { first -> first.type + ":" + first.id } }, contentType = { "posters" }) { n ->
        Row(Modifier.fillMaxWidth().padding(start = margin, end = margin, bottom = PovaSpace.medium), Arrangement.spacedBy(PovaSpace.medium)) {
            lines[n].forEach { other ->
                val current = other.id == here
                val shape = androidx.compose.foundation.shape.RoundedCornerShape(com.pova.ui.theme.CardCorner.poster)
                Column(Modifier.weight(1f).then(if (current) Modifier else Modifier.posterActions(state, other, pick = picks)), Arrangement.spacedBy(PovaSpace.tight)) {
                    RealPosterImage(
                        other.posterUrl ?: other.backgroundUrl, other.title, spareUrl = other.sparePoster, modifier =
                        Modifier.fillMaxWidth().aspectRatio(2f / 3f).pictureCard(shape, fades = true).then(if (current) Modifier.border(2.5.dp, LocalPovaColors.current.accent, shape) else Modifier),
                        nameMatters = true,
                    )
                    if (years) Text(if (current) "You are here" else other.year.ifBlank { "Coming" }, color = Color.White.copy(alpha = 0.62f), fontSize = PovaTextSize.small, maxLines = 1)
                }
            }
            repeat(perRow - lines[n].size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** The services of one country, in words. JustWatch asks to be named wherever its information is shown. */
@Composable
private fun WhereToWatch(offers: com.pova.ui.data.WatchOffers?, country: String, margin: Dp) = Column(Modifier.padding(horizontal = margin)) {
    Spacer(Modifier.height(PovaSpace.large))
    SerifTitle("Where to watch")
    Spacer(Modifier.height(PovaSpace.snug))
    Column(
        Modifier.fillMaxWidth().pictureCard(androidx.compose.foundation.shape.RoundedCornerShape(24.dp), fades = true).padding(PovaSpace.roomy), Arrangement.spacedBy(PovaSpace.medium),
    ) {
        if (offers == null) Text("No service has it right now", color = Color.White.copy(alpha = 0.82f), fontSize = PovaTextSize.body)
        else listOf("Streaming" to offers.stream, "Free" to offers.free, "Rent" to offers.rent, "Buy" to offers.buy).filter { it.second.isNotEmpty() }.forEach { (way, names) ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(PovaSpace.medium)) {
                Text(way, Modifier.width(76.dp).padding(top = 3.dp), color = Color.White.copy(alpha = 0.62f), fontSize = PovaTextSize.body)
                FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(PovaSpace.tight), verticalArrangement = Arrangement.spacedBy(PovaSpace.tight)) {
                    names.take(6).forEach { FactBadge(it, serviceColour(it), large = true) }
                }
            }
        }
        Text("In ${com.pova.ui.data.WatchCountry.name(country)} · Information from JustWatch", color = Color.White.copy(alpha = 0.50f), fontSize = PovaTextSize.label)
    }
}

/** One episode of a season. The one you are in the middle of shows how far you are. */
@kotlin.OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun EpisodeRow(episode: com.pova.ui.data.EpisodeItem, picture: String?, left: CatalogItem?, watched: Boolean, hidden: Boolean, hasStories: Boolean, modifier: Modifier, onMore: () -> Unit, onOpen: () -> Unit) {
    Column(modifier.combinedClickable(onLongClick = onMore, onLongClickLabel = com.pova.ui.data.Lang.t("More"), onClick = onOpen)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black.copy(alpha = .25f))) {
            RealPosterImage(picture, "", Modifier.fillMaxSize(), soft = hidden)
            Row(Modifier.padding(10.dp).background(Color.Black.copy(alpha = .75f), CircleShape).padding(horizontal = 9.dp, vertical = 4.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
                Text("E${episode.episode}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = PovaTextSize.small)
                if (watched) Icon(Icons.Rounded.Check, "Watched", Modifier.size(14.dp), tint = LocalPovaColors.current.accent)
            }
            Icon(Icons.Rounded.PlayArrow, null, Modifier.align(Alignment.BottomEnd).padding(10.dp)
                .background(Color.Black.copy(alpha = .65f), CircleShape).padding(7.dp).size(19.dp), tint = Color.White)
            if (left != null && left.durationMs > 0) ProgressLine(left.progress, Modifier.align(Alignment.BottomCenter))
        }
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.Top) {
                NameText(episode.title.ifBlank { "Episode ${episode.episode}" }, Modifier.weight(1f),
                    color = Color.White, fontSize = PovaTextSize.strong, fontWeight = FontWeight.Bold, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val minutes = left?.let { (it.durationMs - it.positionMs + 59999L) / 60000L } ?: 0
                val note = if (minutes > 0) "$minutes min left" else episode.runtime.ifBlank { episode.released }
                if (note.isNotBlank()) Text(note, color = Color.White.copy(alpha = .8f), fontSize = PovaTextSize.small, maxLines = 1)
            }
            // Two lines of room each, also when they are empty, so the cards of a row end together. No room when the whole season has none.
            if (hasStories) NameText(if (hidden && episode.overview.isNotBlank()) com.pova.ui.data.Lang.t("Hidden until you have watched it") else episode.overview, color = Color.White.copy(alpha = .7f),
                fontSize = PovaTextSize.small, lineHeight = 17.sp, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

private val faces = listOf(0xFFF2994A, 0xFF4A9BF2, 0xFFD66BC4, 0xFF56B98A, 0xFFE0B54A, 0xFF8E7BEF).map { Color(it) }

@Composable
private fun CastFace(member: com.pova.ui.data.CastMember, colour: Color, onClick: () -> Unit) {
    Column(
        Modifier.width(80.dp).clip(PovaShape.control).clickable(onClick = onClick), Arrangement.spacedBy(PovaSpace.tight), Alignment.CenterHorizontally,
    ) {
        val photo = com.pova.ui.components.rememberPictureTry(member.photoUrl)
        if (member.photoUrl.isNullOrBlank() || photo.failed) {
            ProfileCircle(member.name.trim().take(1).uppercase().ifBlank { "?" }, colour, 68.dp)
        } else androidx.compose.runtime.key(photo.number) {
            coil3.compose.AsyncImage(
                model = member.photoUrl, contentDescription = member.name, contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                onError = { photo.onError(it.result.throwable) }, modifier = Modifier.size(68.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f)).border(1.dp, cardRim, CircleShape),
            )
        }
        NameText(member.name, color = Color.White, fontSize = PovaTextSize.label, lineHeight = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        if (member.role.isNotBlank()) NameText(member.role, color = Color.White.copy(alpha = 0.55f), fontSize = PovaTextSize.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private fun episodeKey(episode: com.pova.ui.data.EpisodeItem) = "${episode.season}:${episode.episode}:${episode.id}"

internal fun holdFallback(waiting: Boolean, pending: Boolean, live: Boolean, art: com.pova.ui.data.TitleArt?) =
    waiting && pending && !live && art == null

/** The next confirmed broadcast of an anime, counted down. Nothing at all while none is known. */
@Composable
private fun Countdown(episode: com.pova.ui.data.Broadcast, modifier: Modifier) {
    val context = LocalContext.current
    var now by remember(episode) { mutableStateOf(System.currentTimeMillis()) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(episode, lifecycle) {
        // Once a minute, and only while the page is seen.
        lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            while (true) {
                now = System.currentTimeMillis()
                if (now >= episode.at) break
                delay(((episode.at - now) % 60_000L).coerceAtLeast(500L))
            }
        }
    }
    if (now < episode.at) CountdownCard(episode, now, modifier) { android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(it)) }
}

@Composable
internal fun CountdownCard(next: com.pova.ui.data.Broadcast, now: Long, modifier: Modifier = Modifier, zone: java.time.ZoneId = java.time.ZoneId.systemDefault(), time: (Long) -> String) {
    fun day(at: Long) = java.time.Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
    Row(
        modifier.fillMaxWidth().pictureCard(androidx.compose.foundation.shape.RoundedCornerShape(22.dp), fades = true).semantics(mergeDescendants = true) {}.padding(horizontal = 16.dp, vertical = 14.dp),
        Arrangement.spacedBy(PovaSpace.medium), Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(PovaSpace.hair)) {
            Text((next.season?.let { "Season $it · " } ?: "") + "Episode ${next.episode}", color = Color.White, fontSize = PovaTextSize.strong, fontWeight = FontWeight.Bold)
            NameText(
                com.pova.ui.data.Lang.t("Broadcast") + " · " + com.pova.ui.data.Lang.t(dayName(day(next.at), day(now))) + " · " + time(next.at),
                color = Color.White.copy(alpha = 0.72f), fontSize = PovaTextSize.small,
            )
        }
        NameText(timeUntil(next.at - now), color = LocalPovaColors.current.accent, fontSize = PovaTextSize.title, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** "3d 4h", "4h 12m" or "12m". The last minute still counts as one. */
internal fun timeUntil(ms: Long): String {
    val minutes = ((ms + 59_999L) / 60_000L).coerceAtLeast(0L)
    return when {
        minutes >= 1_440L -> "${minutes / 1_440L}d ${minutes % 1_440L / 60L}h"
        minutes >= 60L -> "${minutes / 60L}h ${minutes % 60L}m"
        else -> "${minutes}m"
    }
}

/** What stands below the tabs comes in softly, from the side its tab is on. */
@androidx.compose.runtime.Stable
internal class TabTurn(private val shown: androidx.compose.animation.core.Animatable<Float, androidx.compose.animation.core.AnimationVector1D>, private val side: Int) {
    /** The same list, but every item in it takes part. The steps are read only while drawing. */
    fun of(list: LazyListScope): LazyListScope = object : LazyListScope by list {
        override fun item(key: Any?, contentType: Any?, content: @Composable androidx.compose.foundation.lazy.LazyItemScope.() -> Unit) =
            list.item(key, contentType) { val here = this; Column(moving) { here.content() } }

        override fun items(count: Int, key: ((index: Int) -> Any)?, contentType: (index: Int) -> Any?, itemContent: @Composable androidx.compose.foundation.lazy.LazyItemScope.(index: Int) -> Unit) =
            list.items(count, key, contentType) { index -> val here = this; Column(moving) { here.itemContent(index) } }
    }
    val moving = Modifier.fillMaxWidth().graphicsLayer {
        alpha = shown.value
        translationX = (1f - shown.value) * side * 28.dp.toPx()
    }
}

@Composable
private fun rememberTabTurn(title: String, tab: Int): TabTurn {
    // Not state: it only has to be known when the tab is another one.
    val before = remember(title) { intArrayOf(tab) }
    val turn = remember(title, tab) {
        val side = if (before[0] < 0 || tab < 0) 0 else tab.compareTo(before[0])
        before[0] = tab
        val shown = androidx.compose.animation.core.Animatable(if (side == 0) 1f else 0f)
        shown to TabTurn(shown, side)
    }
    LaunchedEffect(turn) { turn.first.animateTo(1f, androidx.compose.animation.core.tween(260, easing = com.pova.ui.theme.PovaMotion.ease)) }
    return turn.second
}
