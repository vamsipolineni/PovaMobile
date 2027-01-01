package com.pova.ui.screens

import androidx.compose.material.icons.rounded.Refresh
import com.pova.ui.data.TmdbSelection
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.foundation.shape.CircleShape
import com.pova.ui.components.untilSeen
import com.pova.ui.components.pane
import com.pova.ui.components.fieldColors
import com.pova.ui.theme.PovaShape
import com.pova.ui.theme.PovaSpace
import com.pova.ui.theme.PovaTextSize
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.pova.ui.components.panel
import com.pova.ui.components.RealPosterImage
import com.pova.ui.components.sparePoster
import com.pova.ui.components.cardRim
import com.pova.ui.components.ratingPill
import com.pova.ui.components.posterSpot
import com.pova.ui.components.facts
import com.pova.ui.components.meltLeft
import com.pova.ui.components.pictureCard
import androidx.compose.foundation.shape.RoundedCornerShape
import com.pova.ui.data.*
import com.pova.ui.model.PovaAppState
import java.time.LocalDate
import kotlinx.coroutines.*
import androidx.compose.ui.graphics.luminance
import okhttp3.*

internal val chartClient by lazy { OkHttpClient.Builder().dns(com.pova.ui.data.TmdbDns.shared).callTimeout(12, java.util.concurrent.TimeUnit.SECONDS).build() }

/** Keeps the rows from TMDB and MDBList fresh while Home is open. */
@Composable
internal fun HomeExtrasLoader(state: PovaAppState) {
    val extras = state.catalog.extras
    val token = extras.token
    val country = watchCountry(state)
    val chart = extras.chart(country)
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(token, state.isOffline, state.tmdbDailyChartEnabled, chart) {
        if (token.isBlank() || state.isOffline || !state.tmdbDailyChartEnabled) return@LaunchedEffect
        var told = false
        var failures = 0
        while (true) {
            val answered = extras.refreshDaily(chart)
            if (!answered && !told && extras.daily.isEmpty()) {
                state.toastMessage = "TMDB refresh failed. Check connection and token."
                told = true
            }
            failures = if (answered) 0 else failures + 1
            // Soon after a stumble, and then less and less often.
            delay(ASK_AGAIN.getOrNull(failures - 1) ?: 900_000L)
            lifecycle.untilSeen()
        }
    }
    val filters = state.settings.tmdbFilters
    val watched = if (filters.hideWatched) state.watchedKeys.toList() else emptyList()
    LaunchedEffect(token, state.isOffline, state.tmdbStreamingEnabled, country, state.settings.pickedServices, filters, watched) {
        extras.clearStaleStreaming(watched)
        // After what is on the screen first.
        delay(1_200)
        if (token.isNotBlank() && !state.isOffline && state.tmdbStreamingEnabled) untilAnswered { extras.refreshStreaming(country, watched) }
    }
    LaunchedEffect(state.mdblistApiKey, state.mdblistMasterEnabled, state.mdblistListsEnabled, state.isOffline) {
        delay(1_500)
        if (!state.isOffline) untilAnswered { extras.refreshLists() }
    }
}

private val ASK_AGAIN = listOf(20_000L, 60_000L, 240_000L)
private suspend fun untilAnswered(ask: suspend () -> Boolean) {
    for (pause in ASK_AGAIN) { if (ask()) return; delay(pause) }
    ask()
}

/** The country whose streaming services count. */
@Composable
internal fun watchCountry(state: PovaAppState): String {
    val context = androidx.compose.ui.platform.LocalContext.current
    val phone = remember { WatchCountry.ofPhone(context) }
    return state.watchCountry.ifBlank { phone }
}

/** One card for each service with its first three titles; the rest opens as a page. */
@Composable
internal fun StreamingRow(state: PovaAppState, charts: List<ServiceChart>, country: String) = Column {
    Column(Modifier.padding(horizontal = PovaSpace.page), Arrangement.spacedBy(PovaSpace.micro)) {
        com.pova.ui.components.SerifTitle("Popular on streaming today")
        com.pova.ui.components.Text("${WatchCountry.name(country)} · changes every day", color = Color.White.copy(alpha = 0.66f), fontSize = PovaTextSize.small)
    }
    val width = (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp * 0.735f).coerceIn(230f, 330f).dp
    LazyRow(
        Modifier.padding(top = PovaSpace.medium, bottom = PovaSpace.snug),
        contentPadding = PaddingValues(horizontal = PovaSpace.page), horizontalArrangement = Arrangement.spacedBy(PovaSpace.medium),
    ) { items(charts, key = { it.id }) { ServiceCard(state, it, country, Modifier.width(width)) } }
    com.pova.ui.components.Text(
        "Streaming information from JustWatch", Modifier.padding(horizontal = PovaSpace.page), color = Color.White.copy(alpha = 0.55f), fontSize = PovaTextSize.caption,
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ServiceCard(state: PovaAppState, chart: ServiceChart, country: String, modifier: Modifier) {
    val shape = RoundedCornerShape(22.dp)
    val base = Color(0xFF0B1911)
    val colour = lerp(serviceColour(chart.name), base, 0.55f)
    Column(
        modifier.clip(shape).background(Brush.linearGradient(0f to colour, 0.75f to base)).border(1.dp, com.pova.ui.components.cardRim, shape).padding(bottom = PovaSpace.small),
    ) {
        Row(
            Modifier.fillMaxWidth().clickable(onClickLabel = "Show all") { state.categoryRow = CatalogRow("streaming:${chart.id}", chart.name, chart.titles) }
                .padding(start = 15.dp, end = 15.dp, top = 14.dp, bottom = 8.dp),
            Arrangement.SpaceBetween, Alignment.CenterVertically,
        ) {
            Row(Modifier.weight(1f), Arrangement.spacedBy(PovaSpace.small), Alignment.CenterVertically) {
                com.pova.ui.components.SerifName(chart.name, Modifier.weight(1f, fill = false), size = 19.sp)
                // Its chart is from somewhere else, because it does not exist here.
                if (chart.country.isNotEmpty() && chart.country != country) com.pova.ui.components.Text(chart.country, color = Color.White.copy(alpha = 0.66f), fontSize = PovaTextSize.label)
            }
            com.pova.ui.components.Text("All ${chart.titles.size}  ›", color = Color.White.copy(alpha = 0.78f), fontSize = PovaTextSize.small)
        }
        chart.titles.take(3).forEachIndexed { place, item ->
            val spot = com.pova.ui.components.rememberPosterSpot()
            Row(
                Modifier.fillMaxWidth().combinedClickable(onLongClick = { state.posterPopupItem = item }) { state.openDetails(item, spot, item.posterUrl) }
                    .padding(horizontal = 15.dp, vertical = 6.dp),
                Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
            ) {
                com.pova.ui.components.SerifName("${place + 1}", Modifier.width(18.dp), size = 25.sp, color = com.pova.ui.theme.LocalPovaColors.current.accent)
                RealPosterImage(item.posterUrl, "", Modifier.size(44.dp, 58.dp).posterSpot(spot).clip(RoundedCornerShape(11.dp)))
                Column(Modifier.weight(1f)) {
                    com.pova.ui.components.SerifName(item.title, size = 15.sp)
                    com.pova.ui.components.Text(
                        listOfNotNull(if (item.isSeries) "Series" else "Movie", item.genres.firstOrNull()).joinToString(" · "),
                        color = Color.White.copy(alpha = 0.74f), fontSize = PovaTextSize.label, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** A colour that fits the service. Their logos belong to them, so only the name is written. */
internal fun serviceColour(name: String) = Color(
    when (name) {
        "Netflix" -> 0xFFE5484D
        "Prime Video" -> 0xFF3FA9F5
        "JioHotstar", "Hotstar", "Disney+", "JioCinema" -> 0xFF5B7CFA
        "Apple TV", "Apple TV+" -> 0xFFB9BEC7
        "HBO Max", "Max" -> 0xFF8C6BFF
        "Hulu" -> 0xFF36D07F
        "Paramount+" -> 0xFF4B8DFF
        "Peacock" -> 0xFFE8C04A
        "ZEE5" -> 0xFFB45CF0
        "SonyLIV" -> 0xFFF2A33A
        "Sun NXT" -> 0xFFF07A3A
        "aha", "Aha" -> 0xFFF56A2C
        "Crunchyroll" -> 0xFFF58A32
        else -> 0xFF4FA08A
    },
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Gilded(state: PovaAppState) {
    val extras = state.catalog.extras
    val scale = chartScale(state.posterSize)
    val films = extras.daily
    val date = extras.dailyDate
    val catalog = state.catalogRows.toList()
    val matches = extras.dailyMatches.of(films, catalog) {
        val all = catalog.flatMap { it.items }
        films.mapNotNull { film -> all.firstOrNull { it.sameTitle(film) }?.let { film.id to it } }.toMap()
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = PovaSpace.page), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        val chart = extras.chart(watchCountry(state))
        com.pova.ui.components.SerifTitle(if (chart.week) "Top 10 this week" else "Daily Top 10", Modifier.weight(1f))
        if (date != LocalDate.now().toString()) Text(date, color = Color.White.copy(alpha = 0.6f), fontSize = PovaTextSize.small)
        else Text(if (chart.country.isEmpty()) "TMDB" else "TMDB · " + WatchCountry.name(chart.country), color = Color.White.copy(alpha = 0.6f), fontSize = PovaTextSize.small)
    }
    LazyRow(
        Modifier.padding(top = PovaSpace.snug, bottom = PovaSpace.large),
        contentPadding = PaddingValues(horizontal = PovaSpace.page), horizontalArrangement = Arrangement.spacedBy(PovaSpace.medium),
    ) {
        if (state.topTenLook == com.pova.ui.model.TopTenLook.NUMBERS) itemsIndexed(films, key = { _, film -> film.type + film.id }) { place, film ->
            NumberCard(state, place + 1, film, matches[film.id] ?: film)
        } else itemsIndexed(films, key = { _, film -> film.type + film.id }) { place, film ->
            val spot = com.pova.ui.components.rememberPosterSpot()
            val picture = film.backgroundUrl ?: film.posterUrl
            val match = matches[film.id] ?: film
            Box(
                Modifier.size(280.dp * scale, 162.dp * scale)
                    .pictureCard(RoundedCornerShape(com.pova.ui.theme.CardCorner.large))
                    .combinedClickable(onLongClick = { state.posterPopupItem = match }) { state.openDetails(match, spot, picture) },
            ) {
                RealPosterImage(picture, film.title, Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(0.74f).posterSpot(spot).meltLeft())
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.55f))))
                PlaceNumber(place + 1, Modifier.padding(start = 14.dp))
                com.pova.ui.components.TitleLogo(
                    film.title, remember(match) { (match.heroArt("logo") + film.heroArt("logo")).distinct() },
                    Modifier.align(Alignment.BottomStart).padding(16.dp, 13.dp), height = 46.dp, width = 0.66f, size = 18.sp, lines = 2,
                )
            }
        }
    }
}

/** A poster with its place behind it, as large as the poster. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NumberCard(state: PovaAppState, place: Int, film: CatalogItem, match: CatalogItem) {
    val spot = com.pova.ui.components.rememberPosterSpot()
    val picture = film.posterUrl ?: film.backgroundUrl
    val scale = chartScale(state.posterSize)
    val size = with(androidx.compose.ui.platform.LocalDensity.current) { (150.dp * scale).toSp() }
    Box(
        Modifier.size((if (place < 10) 156.dp else 214.dp) * scale, 178.dp * scale)
            .combinedClickable(
                interactionSource = null, indication = androidx.compose.foundation.LocalIndication.current,
                onLongClick = { state.posterPopupItem = match }, onClick = { state.openDetails(match, spot, picture) },
            ),
    ) {
        PlaceNumber(place, Modifier.align(Alignment.BottomStart).wrapContentSize(Alignment.BottomStart, unbounded = true).offset(x = (-3).dp, y = 34.dp * scale), size)
        RealPosterImage(
            picture, film.title, Modifier.align(Alignment.TopEnd).size(108.dp * scale, 160.dp * scale).posterSpot(spot).pictureCard(RoundedCornerShape(com.pova.ui.theme.CardCorner.poster)), nameMatters = true,
        )
    }
}

/** The place in the chart: white at the top, then the main colour, and gone where the card begins. */
@Composable
internal fun PlaceNumber(place: Int, modifier: Modifier, size: TextUnit = 84.sp) {
    val accent = com.pova.ui.theme.LocalPovaColors.current.accent
    androidx.compose.material3.Text(
        "$place", modifier,
        style = androidx.compose.ui.text.TextStyle(
            brush = Brush.verticalGradient(0.20f to Color.White, 0.52f to lerp(accent, Color.White, 0.25f), 0.92f to accent.copy(alpha = 0f)),
            fontSize = size, lineHeight = size * 1.095f, letterSpacing = (-3).sp, fontFamily = com.pova.ui.theme.PovaDisplayFont, fontWeight = FontWeight.Bold,
        ),
    )
}

@Composable
internal fun Mosaic(state:PovaAppState, history:List<CatalogItem>) {
    val rows=state.catalogRows.toList()
    val marked=state.watchedKeys.toSet()
    val hidden=state.library.hiddenPicks
    val extras=state.catalog.extras
    val picks=extras.becauseYouWatched.of(rows,history,marked,hidden,extras.pickTurn) {
        com.pova.ui.data.becauseYouWatched(mergeTitles(rows.flatMap { it.items }.filter { it.type in listOf("movie","series") && it.posterUrl!=null }),history,marked,hidden,extras.pickTurn)
    } ?: return
    Row(Modifier.fillMaxWidth().padding(start=PovaSpace.large,end=PovaSpace.medium),Arrangement.spacedBy(PovaSpace.small),Alignment.CenterVertically) {
        Text("Because you watched "+picks.first.title,Modifier.weight(1f),color=Color.White,
            fontSize=18.sp,lineHeight=24.sp,letterSpacing=(-0.25).sp,fontFamily=com.pova.ui.theme.PovaDisplayFont,fontWeight=FontWeight.SemiBold,maxLines=1,overflow=TextOverflow.Ellipsis)
        com.pova.ui.components.RoundButton(androidx.compose.material.icons.Icons.Rounded.Refresh,"Other recommendations",size=34.dp) { state.session.tap(); extras.pickTurn++ }
    }
    val width = if (state.posterSize == com.pova.ui.model.PosterSize.COMPACT)
        (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp - 36.dp - PovaSpace.small * 2) / 3
    else rowPosterSize(state).width
    LazyRow(
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(PovaSpace.small),
    ) {
        items(picks.second, key = { it.type + ":" + it.id }) { item ->
            MosaicTile(item, state, Modifier.width(width).aspectRatio(2f / 3f))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MosaicTile(item: CatalogItem, state: PovaAppState, modifier: Modifier) {
    val spot = com.pova.ui.components.rememberPosterSpot()
    val picture = item.posterUrl ?: item.backgroundUrl
    val shape = RoundedCornerShape(com.pova.ui.theme.CardCorner.poster)
    val card = modifier.posterSpot(spot).clip(shape).border(1.dp, cardRim, shape)
        .combinedClickable(onLongClick = { state.holdPick(item) }) { state.openDetails(item, spot, picture) }
    Box(if (state.showPosterMeta) card.ratingPill(item) else card) {
        RealPosterImage(picture, item.title, Modifier.fillMaxSize(), nameMatters = true, spareUrl = item.sparePoster)
    }
}

internal suspend fun fetchTmdbHeroFeed(
    token: String, filterKeys: List<String>, country: String = "US",
    selection: TmdbSelection = TmdbSelection.all,
    base: String = com.pova.ui.data.CinemetaEnricher.tmdbBase,
): List<CatalogItem> =
    withContext(Dispatchers.IO) {
        if (token.isBlank()) return@withContext emptyList()
        val keys = if (filterKeys.isEmpty()) listOf("popular") else filterKeys.take(2)
        val combined = mutableListOf<CatalogItem>()
        val today = LocalDate.now().toString()
        val nextWeek = LocalDate.now().plusDays(7).toString()
        for (key in keys) {
            val (endpoint, isSeries) = when (key) {
                "popular" -> "movie/popular?page=1" to false
                "in_theatres" -> "movie/now_playing?page=1" to false
                "coming_soon" -> "movie/upcoming?page=1" to false
                "for_rent" -> "discover/movie?with_watch_monetization_types=rent&watch_region=$country&sort_by=popularity.desc" to false
                "new_streaming" -> "discover/movie?with_watch_monetization_types=flatrate&watch_region=$country&sort_by=primary_release_date.desc&vote_count.gte=50" to false
                "new_netflix" -> "discover/movie?with_watch_providers=8&watch_region=$country&sort_by=popularity.desc" to false
                "new_prime" -> "discover/movie?with_watch_providers=9&watch_region=$country&sort_by=popularity.desc" to false
                "free_to_watch" -> "discover/movie?with_watch_monetization_types=free&watch_region=$country&sort_by=popularity.desc" to false
                "top_rated" -> "movie/top_rated?page=1" to false
                "hidden_gems" -> "discover/movie?vote_average.gte=7.6&vote_count.gte=120&vote_count.lte=1200&sort_by=vote_average.desc" to false
                "critically_acclaimed" -> "discover/movie?vote_average.gte=8.0&vote_count.gte=800&sort_by=vote_average.desc" to false
                "airing_tonight" -> "tv/airing_today?page=1" to true
                "new_series" -> "discover/tv?sort_by=first_air_date.desc&vote_count.gte=25" to true
                "returning_week" -> "discover/tv?air_date.gte=$today&air_date.lte=$nextWeek&sort_by=popularity.desc" to true
                "currently_airing" -> "tv/on_the_air?page=1" to true
                else -> "movie/popular?page=1" to false
            }
            val discover = "discover/movie?sort_by=popularity.desc"
            val path = if (key == "popular") {
                selection.filters.query(discover, false).takeUnless { it == discover } ?: endpoint
            } else selection.filters.query(endpoint, isSeries)
            val arr = Online.json("$base/$path", token, 6 * Online.HOUR)?.optJSONArray("results") ?: continue
            val limit = minOf(arr.length(), if (keys.size == 1) 10 else 5)
            val rawObjs = (0 until arr.length()).asSequence().mapNotNull { arr.optJSONObject(it) }
                .filter { selection.filters.matches(it, isSeries) && !selection.hidden(isSeries, it.optInt("id"), null) }
                .take(limit).toList()
            val fetched = kotlinx.coroutines.coroutineScope {
                rawObjs.map { obj ->
                    async {
                        val tmdbId = obj.optInt("id", 0)
                        if (tmdbId == 0) return@async null
                        val title = if (isSeries) obj.optString("name") else obj.optString("title")
                        if (title.isBlank()) return@async null
                        val poster = obj.optString("poster_path").takeIf { it.startsWith("/") }?.let { "https://image.tmdb.org/t/p/w500$it" }
                        val backdrop = obj.optString("backdrop_path").takeIf { it.startsWith("/") }?.let { "https://image.tmdb.org/t/p/w1280$it" }
                        val dateStr = if (isSeries) obj.optString("first_air_date") else obj.optString("release_date")
                        val vote = obj.optDouble("vote_average", 0.0)
                        val imdb = Online.json("$base/${if (isSeries) "tv" else "movie"}/$tmdbId/external_ids", token, 30 * Online.DAY)
                            ?.optString("imdb_id")?.takeIf { it.matches(Regex("tt[0-9]+")) }
                        if (selection.hidden(isSeries, tmdbId, imdb)) return@async null
                        CatalogItem(
                            id = imdb ?: "tmdb:$tmdbId",
                            type = if (isSeries) "series" else "movie",
                            title = title,
                            year = dateStr.take(4),
                            rating = if (vote > 0) String.format(java.util.Locale.US, "%.1f", vote) else "",
                            posterUrl = poster,
                            backgroundUrl = backdrop,
                            description = obj.optString("overview"),
                            imdbKey = imdb,
                            genres = emptyList(),
                            addonName = "TMDB",
                            addonBaseUrl = "https://api.themoviedb.org/3",
                        )
                    }
                }.awaitAll().filterNotNull()
            }
            combined.addAll(fetched)
        }
        combined.distinctBy { it.type to it.id }.take(10)
    }

internal fun premiereTint(color:Color):Color {
    val hsv=FloatArray(3)
    android.graphics.Color.colorToHSV(color.toArgb(),hsv)
    if(hsv[1]<.08f) return Color(0xffd0d2d6)
    hsv[1]=hsv[1].coerceIn(.30f,.84f)
    hsv[2]=(.80f+hsv[2]*.20f).coerceAtMost(1f)
    var result = Color(android.graphics.Color.HSVToColor(hsv))
    while (result.luminance() < .24f) result = androidx.compose.ui.graphics.lerp(result, Color.White, .09f)
    return result
}

internal fun chartScale(size: com.pova.ui.model.PosterSize) = when (size) {
    com.pova.ui.model.PosterSize.COMPACT -> 1f
    else -> size.heightDp * 1.14f / 160f
}
