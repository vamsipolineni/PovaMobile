@file:kotlin.OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.pova.ui.screens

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
import com.pova.ui.components.tvPoster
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
import com.pova.ui.components.PovaInfinityLoader
import com.pova.ui.components.PovaSwitch
import com.pova.ui.components.accentFill
import com.pova.ui.components.pane
import com.pova.ui.components.RealPosterImage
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

/** How much of the page the picture takes. A series leaves room for its episodes. */
@Composable
internal fun pageArtHeight(series: Boolean): Dp =
    (if (series) 400.dp else 500.dp).coerceAtMost((LocalConfiguration.current.screenHeightDp * 0.78f).dp.coerceAtLeast(260.dp))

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

@Composable
fun ContentDetailsScreen(baseItem: CatalogItem, state: PovaAppState) {
    val c = LocalPovaColors.current
    val isTv = LocalIsTv.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(baseItem) {
        state.loadDetails(baseItem, context.applicationContext)
    }
    val meta = state.detailsMeta
    val item = meta?.item ?: baseItem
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
    LaunchedEffect(baseItem, country) { if (!state.isKids) state.details.loadExtras(baseItem, country) }
    val extras = state.details.extras
    val related = remember(baseItem) { com.pova.ui.model.Later<List<CatalogItem>>(emptyList()) }
    val relatedItems = related.of(item.title, item.genres, item.description, extras.similar, catalogSnapshot) {
        val all = catalogSnapshot.flatMap { it.items }
        // A title that an add-on has too is opened as the add-on's own.
        if (extras.similar.isEmpty()) relatedTitles(item, baseItem, all)
        else extras.similar.map { other -> all.firstOrNull { with(com.pova.ui.data.TitleMatch) { it same other } } ?: other }.distinctBy { it.type to it.id }
    }
    val art = state.details.art
    // TMDB gets a moment to answer before a logo that is only guessed is tried. The picture does not wait for it.
    var patient by remember(baseItem.id) { mutableStateOf(true) }
    LaunchedEffect(baseItem.id) { delay(ART_PATIENCE_MS); patient = false }
    // Without a connection there is nothing to wait for.
    val waiting = patient && !state.isOffline && art?.logos.isNullOrEmpty() && (state.details.isLookingForArt || state.isLoadingDetails)
    val logos = remember(item, art, waiting) { if (waiting) item.pageLogos(null).filterNot { "images.metahub.space" in it } else item.pageLogos(art) }
    val margin = pageMargin(760.dp)
    var expanded by remember { mutableStateOf(false) }
    val length = lengthLabel(meta?.runtime?.ifBlank { item.runtime } ?: item.runtime)

    // Where this title was left, also when it was opened from a row that does not know.
    val left = state.library.continueWatching.firstOrNull { it.id == item.id && it.type == item.type } ?: item
    // Once each: see eachOnce.
    val episodes = remember(meta) { meta?.episodes.orEmpty().distinctBy(::episodeKey) }
    val seasons = remember(episodes) { episodes.map { it.season }.distinct().sortedBy { if (it == 0) Int.MAX_VALUE else it } }
    val current = episodes.firstOrNull { it.id == left.lastEpisodeId }
    var selectedSeason by remember(seasons) { mutableStateOf(current?.season ?: seasons.firstOrNull() ?: 1) }
    LaunchedEffect(baseItem, episodes, selectedSeason) {
        val here = episodes.filter { it.season == selectedSeason }
        if (here.any { it.thumbnail.isNullOrBlank() || it.overview.isBlank() }) state.details.loadStills(item, selectedSeason)
    }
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

    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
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
                val artHeight = pageArtHeight(baseItem.isSeries)
                Box(Modifier.fillMaxWidth()) {
                    Box(Modifier.fillMaxWidth().height(artHeight).clipToBounds()) {
                        val upright = !isWide
                        val pictures = remember(item, art, upright) { item.pagePictures(art, upright) }
                        var picture by remember(item.id, pictures) { mutableStateOf(GonePictures.next(pictures)) }
                        val wide = pictures.getOrNull(picture)
                        // A poster has the name printed on it. As the first and the last choice it is only colour and light behind the logo.
                        val poster = item.posterUrl?.takeIf { wide == null && it.isNotBlank() }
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
                            standIn = item.posterUrl, clear = if (wide == null) 0.46f..0.76f else 0.34f..0.58f,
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
                            TitleLogo(
                                if (item.hasName || state.isLoadingDetails) item.title else com.pova.ui.data.Lang.t("No name from this add-on"), logos, waiting = waiting, standIn = !patient || state.isOffline, height = 86.dp, width = 0.86f, size = pageNameSize(item.title), lines = 4, centred = true, alignment = Alignment.BottomCenter,
                            )
                        }
                        val mdbImdbId = (item.imdbKey?.takeIf { it.isNotBlank() } ?: item.id).takeIf { it.matches(Regex("tt[0-9]+")) }
                    var mdbRatings by remember(mdbImdbId, state.mdblistApiKey) { mutableStateOf<com.pova.ui.data.MdbListRatings?>(null) }
                    LaunchedEffect(mdbImdbId, state.mdblistApiKey, item.isSeries, state.mdblistMasterEnabled) {
                        if (mdbImdbId != null && state.mdblistMasterEnabled && state.mdblistApiKey.isNotBlank()) {
                            mdbRatings = com.pova.ui.data.MdbList(state.mdblistApiKey).ratings(mdbImdbId, item.isSeries)
                        } else {
                            mdbRatings = null
                        }
                    }
                        val seasonCount = seasons.count { it > 0 }
                        val facts = listOf(
                            if (seasonCount > 1) "$seasonCount seasons" else item.year.take(if (item.isSeries) 9 else 4), item.genres.firstOrNull().orEmpty(),
                            length.takeIf { episodes.isEmpty() }.orEmpty(), item.certification,
                        ).filter { it.isNotBlank() && !it.equals("null", true) && it != "N/A" }.joinToString(" · ")
                        FactLine(
                            facts, item.score().takeIf { mdbRatings?.imdb == null || !state.mdblistImdbEnabled },
                            Modifier.fillMaxWidth(), PovaTextSize.body, centred = true,
                        )
                    val activeMdbBadges = buildList {
                        val r = mdbRatings
                        if (r != null) {
                            if (state.mdblistImdbEnabled && !r.imdb.isNullOrBlank()) add(Triple("IMDb", r.imdb, Color(0xFFF5C518)))
                            if (state.mdblistRtEnabled && !r.tomatoes.isNullOrBlank()) add(Triple("RT", r.tomatoes, Color(0xFFFF6B6B)))
                            if (state.mdblistPopcornEnabled && !r.popcorn.isNullOrBlank()) add(Triple("Popcorn", r.popcorn, Color(0xFFFB923C)))
                            if (state.mdblistMetacriticEnabled && !r.metacritic.isNullOrBlank()) add(Triple("MC", r.metacritic, Color(0xFF4ADE80)))
                            if (state.mdblistLetterboxdEnabled && !r.letterboxd.isNullOrBlank()) add(Triple("LB", r.letterboxd, Color(0xFF38BDF8)))
                            if (state.mdblistTmdbEnabled && !r.tmdb.isNullOrBlank()) add(Triple("TMDb", r.tmdb, Color(0xFF2DD4BF)))
                            if (state.mdblistTraktEnabled && !r.trakt.isNullOrBlank()) add(Triple("Trakt", r.trakt, Color(0xFFF472B6)))
                            if (state.mdblistAvgEnabled && !r.avgScore.isNullOrBlank()) add(Triple("Avg", r.avgScore, c.accent))
                            if (state.mdblistDigitalEnabled && !r.releasedDigital.isNullOrBlank()) add(Triple("Digital", r.releasedDigital, Color(0xFFA78BFA)))
                        }
                    }
                    if (activeMdbBadges.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(PovaSpace.small, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(PovaSpace.tight),
                        ) {
                            activeMdbBadges.forEach { (badge, score, tint) ->
                                Row(
                                    modifier = Modifier
                                        .clip(PovaShape.small)
                                        .background(tint.copy(alpha = 0.14f))
                                        .border(1.dp, tint.copy(alpha = 0.36f), PovaShape.small)
                                        .padding(horizontal = PovaSpace.small, vertical = PovaSpace.hair),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(PovaSpace.hair),
                                ) {
                                    Text(badge, color = tint, fontSize = PovaTextSize.caption, fontWeight = FontWeight.Black)
                                    Text(score, color = Color.White, fontSize = PovaTextSize.label, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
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
                                // Lists, trailers and sharing lead out of pova, or change what grown-ups made.
                                if (!liveTv && !state.isKids) add(
                                    PageAction(Icons.AutoMirrored.Rounded.PlaylistAdd, "Lists", state.library.lists.any { state.library.isIn(it, item) }) { state.shell.listsFor = item },
                                )
                                if (!liveTv) add(PageAction(Icons.Rounded.DoneAll, "Watched", watched) { state.toggleWatched(item) })
                                if (!liveTv && !state.isKids) add(
                                    PageAction(Icons.Rounded.Movie, "Trailer") {
                                        val url = meta?.trailers?.firstOrNull()?.watchUrl
                                            ?: "https://www.youtube.com/results?search_query=${android.net.Uri.encode("${item.title} ${item.year} trailer")}"
                                        runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))) }
                                    },
                                )
                                // The remote cannot reach a button that lies on the picture, so there Download stands here.
                                if (!liveTv && isTv) add(PageAction(Icons.Rounded.Download, "Download") { play() })
                                if (!state.isKids) add(
                                    PageAction(Icons.Rounded.Share, "Share") {
                        val shareText = buildString {
                            append("Check out ${item.title}")
                            if (item.year.isNotBlank()) append(" (${item.year})")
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
                        if (item.description.isNotBlank()) {
                            NameText(
                                item.description, color = Color.White.copy(alpha = 0.80f), fontSize = PovaTextSize.body, lineHeight = 21.sp,
                                maxLines = if (expanded) 16 else 3, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                modifier = Modifier.clickable(onClickLabel = if (expanded) "Less" else "More") { expanded = !expanded },
                            )
                        }
                    }
                }
            }

            // Only while there is nothing to read yet. Smaller facts come in without a sign.
            if (state.isLoadingDetails && episodes.isEmpty() && (item.isShow || item.description.isBlank())) {
                item { Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) { PovaInfinityLoader() } }
            }

            if (episodes.isNotEmpty()) {
                item {
                    LazyRow(
                        Modifier.padding(top = PovaSpace.large, bottom = PovaSpace.medium),
                        contentPadding = PaddingValues(horizontal = margin), horizontalArrangement = Arrangement.spacedBy(PovaSpace.small),
                    ) { items(seasons) { s -> OptPill(seasonName(s), selectedSeason == s) { selectedSeason = s } } }
                }
                val shown = episodes.filter { it.season == selectedSeason }
                val stills = state.details.stills
                itemsIndexed(shown, key = { _, ep -> episodeKey(ep) }) { index, ep ->
                    val still = stills[ep.season to ep.episode]
                    EpisodeRow(
                        if (ep.overview.isBlank() && still != null) ep.copy(overview = still.story) else ep,
                        ep.thumbnail?.ifBlank { null } ?: still?.picture ?: item.backgroundUrl ?: item.posterUrl, left.takeIf { ep.id == current?.id && it.positionMs > 0L },
                        Modifier.padding(horizontal = margin).listSlice(index == 0, index == shown.lastIndex, lit = ep.id == current?.id),
                    ) { scope.launch { state.openStreamPicker(item, ep.id, "S${ep.season} · E${ep.episode} · ${ep.title}") } }
                }
            }

            extras.series?.let { series ->
                item { TitleRow(state, series.name, series.films, margin, here = item.id, years = true) }
            }
            if (extras.offers != null || extras.isNowhere) item { WhereToWatch(extras.offers, country, margin) }

            val castList = meta?.castMembers.orEmpty().ifEmpty { meta?.cast.orEmpty().map { com.pova.ui.data.CastMember(name = it) } }
            if (castList.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(PovaSpace.large))
                    SerifTitle("Cast", Modifier.padding(horizontal = margin))
                    Spacer(Modifier.height(PovaSpace.snug))
                    LazyRow(contentPadding = PaddingValues(horizontal = margin), horizontalArrangement = Arrangement.spacedBy(PovaSpace.medium)) {
                        itemsIndexed(castList.take(16)) { index, member -> CastFace(member, faces[index % faces.size]) { state.openActor(member) } }
                    }
                }
            }

            // Trailers Horizontal Carousel
            val trailers = if (state.isKids) emptyList() else meta?.trailers.orEmpty()
            if (trailers.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(PovaSpace.large))
                    SerifTitle("Trailers", Modifier.padding(horizontal = margin))
                    Spacer(Modifier.height(PovaSpace.snug))
                    LazyRow(contentPadding = PaddingValues(horizontal = margin), horizontalArrangement = Arrangement.spacedBy(PovaSpace.medium)) {
                        items(trailers.take(6), key = { it.ytId }) { tr ->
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
            val detailRows = buildList {
                if (item.status.isNotBlank()) add("Status" to item.status)
                if (item.year.isNotBlank()) add("Release Info" to item.year)
                val rt = length
                if (rt.isNotBlank()) add("Runtime" to rt)
                if (item.genres.size > 1) add("Genres" to item.genres.joinToString(", "))
                if (item.certification.isNotBlank()) add("Certification" to item.certification)
                if (item.country.isNotBlank()) add("Origin Country" to item.country)
                if (item.language.isNotBlank()) add("Original Language" to item.language)
                if (meta != null && meta.director.isNotEmpty()) add("Director" to meta.director.joinToString(", "))
                if (meta != null && meta.writer.isNotEmpty()) add("Writer" to meta.writer.joinToString(", "))
                if (item.awards.isNotBlank()) add("Awards" to item.awards)
            }
            if (detailRows.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(PovaSpace.page))
                    SerifTitle(if (item.isSeries || episodes.isNotEmpty()) "Series details" else "Film details", Modifier.padding(horizontal = margin))
                    Spacer(Modifier.height(PovaSpace.small))
                    Column(
                        modifier = Modifier
                            .padding(horizontal = margin)
                            .fillMaxWidth()
                            .pictureCard(androidx.compose.foundation.shape.RoundedCornerShape(24.dp), fades = true)
                            .padding(horizontal = PovaSpace.roomy, vertical = PovaSpace.hair),
                    ) {
                        detailRows.forEachIndexed { idx, (k, v) ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = PovaSpace.medium),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top,
                            ) {
                                Text(k, color = Color.White.copy(0.55f), fontSize = PovaTextSize.body, modifier = Modifier.padding(end = 16.dp))
                                Text(v, color = Color.White, fontSize = PovaTextSize.body, fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.weight(1f))
                            }
                            if (idx < detailRows.lastIndex) {
                                Box(Modifier.fillMaxWidth().height(0.7.dp).background(Color.White.copy(alpha = 0.09f)))
                            }
                        }
                    }
                }
            }

            // Fallback metadata summary card when addon returns sparse info (no empty black void)
            if (item.description.isBlank() && episodes.isEmpty() && !state.isLoadingDetails) {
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

            if (relatedItems.isNotEmpty()) item { TitleRow(state, com.pova.ui.data.Lang.t("More like this"), relatedItems, margin) }
        }

        val showsName by remember { androidx.compose.runtime.derivedStateOf { headerProgress > 0.08f } }
        // The title follows once the picture has scrolled away. A remote has its own Back key.
        Row(
            Modifier.fillMaxWidth().drawBehind { if (headerProgress > 0f) drawRect(pageNow().first, alpha = headerProgress * 0.94f) }.statusBarsPadding()
                .padding(horizontal = PovaSpace.roomy, vertical = PovaSpace.snug).heightIn(min = 42.dp),
            Arrangement.spacedBy(PovaSpace.medium), Alignment.CenterVertically,
        ) {
            if (!isTv) PictureButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back") { state.selectedDetails = null }
            Box(Modifier.weight(1f).graphicsLayer { alpha = headerProgress }, Alignment.Center) {
                if (showsName) TitleLogo(
                    item.title, logos, height = 34.dp, width = 0.92f, size = if (item.title.length > 22) PovaTextSize.strong else PovaTextSize.heading, lines = 2, centred = true, whiteWhenDark = true,
                )
            }
            if (!isTv && !item.isLive) PictureButton(Icons.Rounded.Download, "Download") { play() }
        }
    }
}

/** Posters below a heading. [here] is the title whose page this is. */
@Composable
private fun TitleRow(state: PovaAppState, name: String, titles: List<CatalogItem>, margin: Dp, here: String? = null, years: Boolean = false) = Column {
    Spacer(Modifier.height(PovaSpace.large))
    SerifName(name, Modifier.padding(horizontal = margin))
    Spacer(Modifier.height(PovaSpace.snug))
    LazyRow(contentPadding = PaddingValues(horizontal = margin), horizontalArrangement = Arrangement.spacedBy(PovaSpace.medium)) {
        items(titles, key = { "rel:${it.type}:${it.id}" }) { other ->
            val current = other.id == here
            val shape = androidx.compose.foundation.shape.RoundedCornerShape(com.pova.ui.theme.CardCorner.poster)
            Column(Modifier.width(118.dp).then(if (current) Modifier else Modifier.posterActions(state, other)), Arrangement.spacedBy(PovaSpace.tight)) {
                RealPosterImage(
                    other.posterUrl ?: other.backgroundUrl, other.title,
                    Modifier.fillMaxWidth().height(172.dp).pictureCard(shape, fades = true).then(if (current) Modifier.border(2.5.dp, LocalPovaColors.current.accent, shape) else Modifier),
                    nameMatters = true,
                )
                if (years) Text(if (current) "You are here" else other.year.ifBlank { "Coming" }, color = Color.White.copy(alpha = 0.62f), fontSize = PovaTextSize.small, maxLines = 1)
            }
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
private fun EpisodeRow(episode: com.pova.ui.data.EpisodeItem, picture: String?, left: CatalogItem?, modifier: Modifier, onOpen: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column(modifier.fillMaxWidth().combinedClickable(onLongClick = { open = !open }, onLongClickLabel = "Story", onClick = onOpen).padding(PovaSpace.medium)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(PovaSpace.medium), Alignment.CenterVertically) {
            Box(Modifier.width(112.dp).height(66.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.06f))) {
                RealPosterImage(picture, "", Modifier.fillMaxSize())
                if (left != null) ProgressLine(left.positionMs.toFloat() / left.durationMs.coerceAtLeast(1L), Modifier.align(Alignment.BottomCenter))
            }
            Column(Modifier.weight(1f), Arrangement.spacedBy(PovaSpace.micro)) {
                NameText(
                    if (episode.title.isBlank()) com.pova.ui.data.Lang.t("Episode ${episode.episode}") else "${episode.episode}. ${episode.title}",
                    color = Color.White, fontSize = PovaTextSize.strong, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                val minutes = left?.let { ((it.durationMs - it.positionMs) / 60_000L).toInt() } ?: 0
                val note = if (minutes > 0) "$minutes min left" else episode.released
                if (note.isNotBlank()) Text(note, color = Color.White.copy(alpha = 0.62f), fontSize = PovaTextSize.small, maxLines = 1)
            }
            Box(Modifier.size(38.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f)).border(1.dp, cardRim, CircleShape), Alignment.Center) {
                Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }
        if (episode.overview.isNotBlank()) NameText(
            episode.overview, Modifier.padding(top = PovaSpace.small), color = Color.White.copy(alpha = 0.62f), fontSize = PovaTextSize.small, lineHeight = 17.sp,
            maxLines = if (open) 20 else 2, overflow = TextOverflow.Ellipsis,
        )
    }
}

private val faces = listOf(0xFFF2994A, 0xFF4A9BF2, 0xFFD66BC4, 0xFF56B98A, 0xFFE0B54A, 0xFF8E7BEF).map { Color(it) }

@Composable
private fun CastFace(member: com.pova.ui.data.CastMember, colour: Color, onClick: () -> Unit) {
    Column(
        Modifier.width(80.dp).clip(PovaShape.control).clickable(onClick = onClick), Arrangement.spacedBy(PovaSpace.tight), Alignment.CenterHorizontally,
    ) {
        if (member.photoUrl.isNullOrBlank()) {
            ProfileCircle(member.name.trim().take(1).uppercase().ifBlank { "?" }, colour, 68.dp)
        } else {
            coil3.compose.AsyncImage(
                model = member.photoUrl, contentDescription = member.name, contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.size(68.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f)).border(1.dp, cardRim, CircleShape),
            )
        }
        NameText(member.name, color = Color.White, fontSize = PovaTextSize.label, lineHeight = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        if (member.role.isNotBlank()) NameText(member.role, color = Color.White.copy(alpha = 0.55f), fontSize = PovaTextSize.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private fun episodeKey(episode: com.pova.ui.data.EpisodeItem) = "${episode.season}:${episode.episode}:${episode.id}"
