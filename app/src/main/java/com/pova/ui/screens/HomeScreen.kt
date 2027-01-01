package com.pova.ui.screens

import com.pova.ui.data.CatalogRow
import com.pova.ui.components.untilSeen
import kotlinx.coroutines.delay
import com.pova.ui.data.TmdbSelection
import com.pova.ui.components.christmasSnow
import com.pova.ui.components.christmasLights
import com.pova.ui.components.christmasHat
import com.pova.ui.components.LocalChristmas
import androidx.compose.runtime.mutableFloatStateOf
import kotlinx.coroutines.flow.first
import coil3.request.transformations
import com.pova.ui.theme.PovaSpace
import com.pova.ui.theme.PovaTextSize
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import coil3.imageLoader
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import com.pova.ui.components.Text
import androidx.compose.material3.Text as NameText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.asDrawable
import com.pova.ui.components.HomeSkeleton
import com.pova.ui.components.PreloadArtwork
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.pova.ui.R
import com.pova.ui.components.EmptyMessageCard
import com.pova.ui.components.RealPosterImage
import com.pova.ui.components.pictureCard
import com.pova.ui.components.posterSpot
import com.pova.ui.components.rememberPosterSpot
import com.pova.ui.data.eachOnce
import com.pova.ui.data.CatalogItem
import com.pova.ui.data.PovaStorage
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.foundation.border
import androidx.compose.material3.Icon
import com.pova.ui.model.HeroStyle
import com.pova.ui.model.PovaAppState
import com.pova.ui.theme.LocalPovaColors

internal suspend fun extractHeroAmbientColor(context: android.content.Context, url: String?): Color? {
    if (url.isNullOrBlank()) return null
    return withContext(Dispatchers.IO) {
        try {
            val loader = context.imageLoader
            val req = ImageRequest.Builder(context)
                .data(url)
                .size(64, 64)
                .allowHardware(false)
                .build()
            val result = loader.execute(req)
            val drawable = (result as? SuccessResult)?.image?.asDrawable(context.resources) ?: return@withContext null
            val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bmp)
            drawable.setBounds(0, 0, 64, 64)
            drawable.draw(canvas)

            val hsv = FloatArray(3)
            val bins = 36
            val weights = FloatArray(bins)
            val saturation = FloatArray(bins)
            val light = FloatArray(bins)
            val hueX = FloatArray(bins)
            val hueY = FloatArray(bins)
            var totalSat = 0f
            var totalPx = 0
            var rSum = 0L
            var gSum = 0L
            var bSum = 0L
            var validPx = 0
            for (y in 0 until 64) for (x in 0 until 64) {
                val px = bmp.getPixel(x, y)
                if (AndroidColor.alpha(px) < 180) continue
                rSum += AndroidColor.red(px)
                gSum += AndroidColor.green(px)
                bSum += AndroidColor.blue(px)
                validPx++
                AndroidColor.colorToHSV(px, hsv)
                val sat = hsv[1]
                val value = hsv[2]
                totalSat += sat
                totalPx++
                if (value < 0.08f || sat < 0.12f) continue
                // The colour one remembers of a picture is a strong one, also when a dull one fills more of it.
                // Faces and wood are dull orange and in almost every picture, so they count for less.
                val dull = hsv[0] in 8f..45f && sat < 0.62f
                val weight = sat * sat * (0.25f + value) * (if (dull) 0.45f else 1f)
                val bin = ((hsv[0] + 5f) / 10f).toInt() % bins
                val turn = Math.toRadians(hsv[0].toDouble())
                hueX[bin] += (kotlin.math.cos(turn) * weight).toFloat()
                hueY[bin] += (kotlin.math.sin(turn) * weight).toFloat()
                weights[bin] += weight
                saturation[bin] += sat * weight
                light[bin] += value * weight
            }
            bmp.recycle()
            val meanSat = if (totalPx > 0) totalSat / totalPx else 0f
            val best = weights.indices.maxByOrNull { i ->
                weights[i] + 0.45f * (weights[(i + bins - 1) % bins] + weights[(i + 1) % bins])
            } ?: 0
            when {
                weights[best] > 1f -> Color(
                    AndroidColor.HSVToColor(
                        floatArrayOf(
                            ((Math.toDegrees(kotlin.math.atan2(hueY[best], hueX[best]).toDouble()) + 360.0) % 360.0).toFloat(),
                            (saturation[best] / weights[best]).coerceIn(0.20f, 0.95f),
                            (light[best] / weights[best]).coerceIn(0.35f, 0.95f),
                        ),
                    ),
                )
                meanSat < 0.08f -> Color(0xFFD0D2D6)
                validPx > 0 -> Color(
                    (rSum / validPx).toInt(),
                    (gSum / validPx).toInt(),
                    (bSum / validPx).toInt(),
                )
                else -> null
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }
}

// A poster frequently contains embedded typography. Keep it out of both artwork layers.
internal fun CatalogItem.heroArt(layer: String): List<String> {
    val imdb = sequenceOf(imdbKey,id).firstOrNull { it != null && it.matches(Regex("tt[0-9]+")) }
    val supplied = if (layer == "logo") logoUrl else backgroundUrl
    return listOfNotNull(
        supplied?.takeIf { it.startsWith("http") && it != posterUrl && (layer != "logo" || it != backgroundUrl) },
        imdb?.let { "https://images.metahub.space/$layer/large/$it/img" }
    ).map { if (it.startsWith("https://images.metahub.space/")) it.replace("/medium/", "/large/") else it }.distinct()
}

/** Both surfaces prefer text-free art, then the supplied picture, then Cinemeta. */
internal fun CatalogItem.pagePictures(art: com.pova.ui.data.TitleArt?, upright: Boolean = false): List<String> {
    val clean = if (upright) listOfNotNull(art?.tall, art?.wide) else listOfNotNull(art?.wide, art?.tall)
    val candidates = heroArt("background")
    val (fallback, own) = candidates.partition { "metahub.space/" in it || "cinemeta.strem.io/" in it }
    return (clean + own + fallback).distinct()
}

/** An add-on's picture may have the name printed on it. Those of MetaHub, and those TMDB marks, have none. */
internal fun mayHaveLetters(url: String, art: com.pova.ui.data.TitleArt?) = "images.metahub.space" !in url && art?.isClean(url) != true

/** The logos for the page of a title: the selected providers first, then the add-on and MetaHub. */
internal fun CatalogItem.pageLogos(art: com.pova.ui.data.TitleArt?): List<String> {
    val (guessed, own) = heroArt("logo").partition { "images.metahub.space" in it }
    return (art?.logos.orEmpty() + own + guessed).distinct()
}

/** How long a film stays in the hero, and in how many steps its dot fills. */
private const val HERO_MS = 6_000L
private const val HERO_STEPS = 6

/** Fetches what the large films need. A place of its own, so that an answer changes only the hero. */
@Composable
private fun HeroLoader(state: PovaAppState) {
    val context = LocalContext.current
    val country = watchCountry(state)
    val tmdbToken = remember(state.tmdbMasterEnabled, state.heroTmdbFiltersRaw) {
        state.storage.getString("daily_token", "")
    }
    val heroFiltersRaw = state.heroTmdbFiltersRaw
    val filters = state.settings.tmdbFilters
    val watched = if (filters.hideWatched) state.watchedKeys.toList() else emptyList()
    val desiredTmdbKey = remember(tmdbToken, heroFiltersRaw, state.tmdbMasterEnabled, state.tmdbHeroFiltersEnabled, filters, watched, country) {
        "$tmdbToken|$heroFiltersRaw|${state.tmdbMasterEnabled && state.tmdbHeroFiltersEnabled}|$country|$filters|${watched.hashCode()}"
    }
    LaunchedEffect(desiredTmdbKey, state.isOffline, state.hasEnabledAddons) {
        if (!state.hasEnabledAddons || state.isOffline || !state.tmdbMasterEnabled || !state.tmdbHeroFiltersEnabled || tmdbToken.isBlank() || heroFiltersRaw.isBlank()) return@LaunchedEffect
        if (state.loadedTmdbHeroFilterKey == desiredTmdbKey && state.heroItems.isNotEmpty()) return@LaunchedEffect
        val keys = heroFiltersRaw.split(",").filter { it.isNotBlank() }
        val tmdbItems = fetchTmdbHeroFeed(tmdbToken, keys, country, TmdbSelection(filters, watched))
        if (tmdbItems.isNotEmpty() || filters.active) {
            androidx.compose.runtime.snapshotFlow { state.catalog.heroHeld || state.catalog.homeHidden }.first { !it }
            androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
                state.catalog.heroItems.clear()
                state.enrichedHeroKeys.clear()
                state.catalog.heroItems.addAll(tmdbItems)
                state.heroIndex = 0
                state.loadedTmdbHeroFilterKey = desiredTmdbKey
            }
        }
    }
    LaunchedEffect(state.heroItems.map { Triple(it.addonBaseUrl,it.type,it.id) }, state.isOffline, state.settings.artLanguage, state.settings.activeFanKey, state.tmdbArtworkEnabled) {
        if (state.heroItems.isNotEmpty() && !state.isOffline) {
            state.enrichHeroItems(context)
        }
    }
    // The logos too, or each film would come up without its name.
    // Only the film on the screen, its neighbours and the first posters: whatever else is fetched now makes those wait.
    val upright = androidx.compose.ui.platform.LocalConfiguration.current.run { screenHeightDp > screenWidthDp }
    val n = state.heroItems.size
    val near = if (n == 0) emptyList() else listOf(0, 1, n - 1).map { state.heroItems[(state.heroIndex + it).mod(n)] }.distinct()
    fun best(urls: List<String>) = urls.getOrNull(com.pova.ui.components.GonePictures.next(urls))
    val upcoming = near.flatMap { listOf(best(it.pagePictures(state.catalog.artOf(it), upright)), best(state.catalog.logosOf(it))) } +
        state.catalogRows.take(2).flatMap { row -> row.items.take(4).map { it.posterUrl } }
    PreloadArtwork(upcoming.filterNotNull().filter { it.isNotBlank() }.distinct())
}

/** The film picture, very soft, only behind the top of the page above the hero card. */
@Composable
private fun HeroBackdrop(state: PovaAppState) {
    val context = LocalContext.current
    val item = state.heroItems.getOrNull(state.heroIndex.coerceIn(0, state.heroItems.lastIndex.coerceAtLeast(0))) ?: return
    // The same picture as on the card, so it is fetched once.
    val upright = androidx.compose.ui.platform.LocalConfiguration.current.run { screenHeightDp > screenWidthDp }
    val art = state.catalog.artOf(item)
    val pictures = remember(item, art, upright) { item.pagePictures(art, upright) }
    val url = pictures.getOrNull(com.pova.ui.components.GonePictures.next(pictures)) ?: return
    Crossfade(
        targetState = url,
        // As long as the colours of the theme take.
        animationSpec = tween(durationMillis = com.pova.ui.theme.ARTWORK_FADE_MS),
        label = "home_cinematic_bg",
        modifier = Modifier.fillMaxWidth().height(550.dp),
    ) { bgUrl ->
        AsyncImage(
            model = remember(bgUrl) {
                ImageRequest.Builder(context).data(bgUrl).size(com.pova.ui.components.SoftPicture.SIDE)
                    .allowHardware(false).transformations(com.pova.ui.components.SoftPicture).build()
            },
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            alpha = 0.86f,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/** The dots below the hero, and the timer that turns to the next film. */
@Composable
private fun HeroDots(state: PovaAppState, accent: Color, dragging: Boolean) {
    val heroCount = state.heroItems.size
    val dotProgress = remember { mutableFloatStateOf(0f) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val covered = state.catalog.homeHidden || state.activePlayer != null || state.showStreamPicker || state.showQuickProfile || state.posterPopupItem != null || state.cwPopupItem != null
    // The dot fills in small steps. A smooth fill would keep the whole screen drawing for as long as Home is open.
    LaunchedEffect(state.heroIndex, heroCount, state.showHero, dragging, covered, state.heroStyle) {
        if (dragging || covered) return@LaunchedEffect
        dotProgress.floatValue = 0f
        if (heroCount > 1 && state.showHero) {
            for (step in 1..HERO_STEPS) {
                kotlinx.coroutines.delay(HERO_MS / HERO_STEPS)
                // Waits here while the app is not on the screen.
                lifecycle.currentStateFlow.first { it.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED) }
                dotProgress.floatValue = step / HERO_STEPS.toFloat()
            }
            state.heroIndex = (state.heroIndex + 1) % heroCount
        }
    }

    if (state.showDots) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            state.heroItems.indices.forEach { i ->
                val active = i == state.heroIndex
                val w by animateDpAsState(if (active) 28.dp else 6.dp, label = "dot_w")
                Box(
                    modifier = Modifier
                        .height(6.dp)
                        .width(w)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = if (active) 0.28f else 0.22f))
                        .clickable { state.heroIndex = i },
                ) {
                    if (active) {
                        // Read while drawing: the timer must not recompose the hero 60 times a second.
                        Box(
                            modifier = Modifier.fillMaxSize().drawBehind {
                                drawRoundRect(
                                    accent,
                                    size = size.copy(width = size.width * dotProgress.floatValue),
                                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2f),
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun HomeScreen(state: PovaAppState) {
    val c = LocalPovaColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var dragging by remember { mutableStateOf(false) }
    HomeExtrasLoader(state)
    HeroLoader(state)
    val extras = state.catalog.extras
    val country = watchCountry(state)
    val recorded=state.viewingHistory()
    val history = recorded + state.continueWatching.filter {
        it.positionMs>=30000L && state.isAddonEnabled(it.addonBaseUrl)
    }
    // The large films change often, and what is below them has nothing to do with that.
    val noHero by remember { derivedStateOf { state.heroItems.isEmpty() } }
    val animatedAmbient = c.accent
    val accent=animatedAmbient
    // The other themes light the page themselves.
    val byArtwork = c.look == com.pova.ui.theme.PovaLook.ARTWORK
    val live = com.pova.ui.theme.LocalLiveAccent.current
    val cinematic = state.heroCinematicBg
    fun ambientNow() = live?.value ?: c.accent
    fun baseNow() = androidx.compose.ui.graphics.lerp(com.pova.ui.theme.pageTones(c.look, ambientNow()).second, ambientNow(), if (cinematic) .085f else 0f)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(if (byArtwork) Modifier.drawBehind { drawRect(baseNow()) } else Modifier),
    ) {
        val scroll = state.homeListState
        LaunchedEffect(scroll) {
            try { androidx.compose.runtime.snapshotFlow { scroll.isScrollInProgress }.collect { state.catalog.homeMoving = it } } finally { state.catalog.homeMoving = false }
        }
        LaunchedEffect(state.homeScrollToTopTick) {
            if (state.homeScrollToTopTick > 0) {
                scroll.animateScrollToItem(0)
            }
        }
        // Attach the glow to the hero rather than the viewport.
        if (byArtwork && state.showHero && state.heroCinematicBg) Box(Modifier.fillMaxWidth().graphicsLayer {
            val hero = scroll.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "home-hero" }
            val shift = if (scroll.firstVisibleItemIndex == 0) -scroll.firstVisibleItemScrollOffset.toFloat()
                else hero?.offset?.toFloat() ?: -size.height
            translationY = shift
            alpha = (1f + shift / size.height.coerceAtLeast(1f)).coerceIn(0f,1f)
        }) {
            if (!c.light) HeroBackdrop(state)
            // Ambient hero tint confined to the top band, smoothly fading to the exact theme background
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(550.dp)
                    .drawBehind {
                        val ambient = ambientNow()
                        val base = baseNow()
                        // Dark at the top for the name of the app, clear around the card, and then down into the page.
                        if (!c.light) drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.46f), 0.24f to Color.Black.copy(alpha = 0.18f), 1f to Color.Black.copy(alpha = 0.18f)))
                        drawRect(
                            if (c.light) Brush.verticalGradient(
                                0f to ambient.copy(alpha = 0.23f),
                                0.45f to ambient.copy(alpha = 0.12f),
                                0.78f to base.copy(alpha = 0.95f),
                                1f to base,
                            ) else Brush.verticalGradient(
                                0f to base.copy(alpha = 0.10f),
                                0.42f to base.copy(alpha = 0.16f),
                                0.62f to base.copy(alpha = 0.58f),
                                0.86f to base.copy(alpha = 0.95f),
                                1f to base,
                            ),
                        )
                    },
            )

        }
        val header = @Composable {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().christmasLights().padding(start = 18.dp, end = 18.dp, top = if (LocalChristmas.current.isOn) 22.dp else 10.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(painterResource(R.drawable.pova_logo), null, Modifier.size(28.dp))
                    Text("POVA.", color = Color.White, fontWeight = FontWeight.Black, fontSize = 18.sp, letterSpacing = 3.5.sp, maxLines = 1)
                }
                Box(
                    Modifier.size(42.dp).christmasHat().clip(CircleShape).clickable(onClickLabel = "Profile") { state.showQuickProfile = true },
                    contentAlignment = Alignment.Center,
                ) { com.pova.ui.components.ProfileCircle(state.activeProfile, 40.dp) }
            }
        }
        // The full-screen picture runs on behind the name of the app, which then lies on the picture and moves with it.
        val underHeader = state.heroStyle == HeroStyle.FULL && state.showHero && !noHero && state.hasEnabledAddons && !(state.isOffline && state.catalogRows.isEmpty())
        LazyColumn(
            state = scroll,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 108.dp),
        ) {
        item(key="halo_header") {
            if (!underHeader) header()
        }

        if (state.isOffline && state.catalogRows.isEmpty()) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 48.dp)) {
                    EmptyMessageCard(
                        title = "No Internet Connection",
                        message = "Couldn't load Home content. Check your Wi-Fi or mobile data and try again.",
                        iconText = "⊘",
                        actionLabel = "Retry Connection",
                        onAction = {
                            state.isOffline = !PovaStorage.isNetworkAvailable(context)
                            if (!state.isOffline) {
                                scope.launch { state.refreshHomeCatalogs() }
                            }
                        },
                    )
                }
            }
            return@LazyColumn
        }

        if (!state.hasEnabledAddons) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 48.dp)) {
                    NoSources(state)
                }
            }
            return@LazyColumn
        }

        if (state.isLoadingHome && noHero) {
            item {
                rowPosterSize(state).let { HomeSkeleton(it.width, it.height, state.showHero, full = state.heroStyle == HeroStyle.FULL) }
            }
            return@LazyColumn
        }

        if (!state.isLoadingHome && noHero && state.catalogRows.isEmpty()) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 48.dp)) {
                    EmptyMessageCard(
                        title = if (state.hasSelectedHomeCatalogs) "No Content Returned" else "No Home catalogs selected",
                        message = if (!state.hasSelectedHomeCatalogs) "Enable Catalog and choose rows in Settings → Add-ons."
                                      else state.addonError ?: "Your enabled addons didn't return any movies or shows yet.",
                        iconText = "!",
                        actionLabel = if (state.hasSelectedHomeCatalogs) "Retry Loading" else null,
                        onAction = { scope.launch { state.refreshHomeCatalogs() } },
                    )
                }
            }
            return@LazyColumn
        }

        // Stacked Hero Deck from REAL addon catalog data (NO long-press menu on hero)
        if (state.showHero && !noHero) {
            item(key = "home-hero") {
                if (underHeader) Box {
                    Hero(state, animatedAmbient) { dragging = it }
                    header()
                } else {
                    Spacer(Modifier.height(22.dp))
                    Hero(state, animatedAmbient) { dragging = it }
                }
                Spacer(Modifier.height(12.dp))

                HeroDots(state, accent, dragging)
                Spacer(Modifier.height(18.dp))
            }
        }

        val visibleCw = state.continueWatching.filter { state.isAddonEnabled(it.addonBaseUrl) }.eachOnce()
        val hasMosaic = history.isNotEmpty() || state.watchedKeys.isNotEmpty()
        val hasCw = state.showCwRow && visibleCw.isNotEmpty()
        val hasGilded = !state.isKids && state.tmdbMasterEnabled && state.tmdbDailyChartEnabled && extras.daily.isNotEmpty()
        val hasStreaming = !state.isKids && state.tmdbMasterEnabled && state.tmdbStreamingEnabled && extras.streaming.isNotEmpty()
        val lists = if (state.isKids) emptyList() else extras.listRows
        val recent = state.library.opened.filter { state.mayWatch(it) }
        val rowsByKey = (state.catalogRows + lists).associateBy { it.key }
        val allHomeKeys = buildList {
            if (hasCw) add("cw_row")
            if (hasMosaic) add("premiere_mosaic")
            if (recent.isNotEmpty()) add("recent_row")
            if (hasGilded) add("gilded_chart")
            if (hasStreaming) add("streaming_today")
            lists.forEach { add(it.key) }
            state.catalogRows.forEach { add(it.key) }
        }
        val orderedHomeKeys = state.orderedHomeRowKeys(allHomeKeys)
        orderedHomeKeys.forEach { rowKey ->
            if (!state.isHomeRowVisible(rowKey)) return@forEach
            when (rowKey) {
                "premiere_mosaic" -> item(key = "premiere_mosaic") { Mosaic(state, history) }
                "cw_row" -> item(key = "cw_row") {
                    ContinueWatchingRow(state, visibleCw, accent)
                    Spacer(Modifier.height(18.dp))
                }
                "recent_row" -> item(key = "recent_row") {
                    FilmRow(CatalogRow("recent_row", "Recently viewed", recent), accent, state)
                    Spacer(Modifier.height(18.dp))
                }
                "gilded_chart" -> item(key = "gilded_chart") { Gilded(state) }
                "streaming_today" -> item(key = "streaming_today") {
                    StreamingRow(state, extras.streaming, country)
                    Spacer(Modifier.height(18.dp))
                }
                else -> rowsByKey[rowKey]?.let { row ->
                    item(key = row.key) {
                        FilmRow(row, accent, state)
                        Spacer(Modifier.height(18.dp))
                    }
                }
            }
        }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ContinueWatchingRow(state: PovaAppState, cwItems: List<CatalogItem>, accent:Color) {
    val c = LocalPovaColors.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(PovaSpace.snug)) {
        Text(
            "Continue Watching",
            color = Color.White,
            fontSize = PovaTextSize.heading,
            lineHeight = 25.sp,
            letterSpacing = (-0.3).sp,
            fontFamily = com.pova.ui.theme.PovaDisplayFont,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = PovaSpace.page),
        )
        val cardWidth = (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp * 0.67f).coerceIn(230f, 300f).dp
        LazyRow(
            contentPadding = PaddingValues(horizontal = PovaSpace.page),
            horizontalArrangement = Arrangement.spacedBy(PovaSpace.medium),
        ) {
            items(cwItems, key = { "${it.type}:${it.id}" }) { item -> WatchingCard(state, item, cardWidth) }
        }
    }
}

/** "Season 2 · Episode 4" is long for a small card: "S2 E4" says the same. */
internal fun shortEpisode(label: String) = label.replace(Regex("Season (\\d+) · Episode (\\d+)"), "S$1 E$2")

/** A started title: its name, what is left and the button to go on, all on the picture. Holding it brings the other choices. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WatchingCard(state: PovaAppState, item: CatalogItem, width: androidx.compose.ui.unit.Dp) {
    val spot = rememberPosterSpot()
    val picture = item.backgroundUrl ?: item.posterUrl
    val letters = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceIn(1f, 1.4f)
    val resume = {
        state.openDetails(item, spot, picture)
        state.openStreamPicker(item, item.lastEpisodeId ?: item.id, item.lastEpisodeLabel ?: item.title)
    }
    Box(
        Modifier
            .width(width).height(width * 0.573f * letters)
            .pictureCard(RoundedCornerShape(com.pova.ui.theme.CardCorner.large))
            .christmasSnow(com.pova.ui.theme.CardCorner.large)
            .combinedClickable(
                onClick = { state.openDetails(item, spot, picture) },
                onLongClickLabel = "Options",
                onLongClick = { state.cwPopupItem = item },
            ),
    ) {
        RealPosterImage(picture, item.title, Modifier.fillMaxSize().posterSpot(spot))
        // Dark enough for white letters on a white picture.
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.24f to Color.Transparent, 0.62f to Color.Black.copy(alpha = 0.62f), 1f to Color.Black.copy(alpha = 0.88f))))
        Column(Modifier.align(Alignment.BottomCenter).padding(start = 13.dp, end = 13.dp, bottom = 13.dp), Arrangement.spacedBy(9.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(PovaSpace.small), Alignment.CenterVertically) {
                Column(Modifier.weight(1f), Arrangement.spacedBy(PovaSpace.micro)) {
                    NameText(item.title, color = Color.White, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val left = item.timeLeftLabel.takeIf { state.showCwTime && it.isNotEmpty() }
                    val ends = if (left == null) null else endsAt(state, item)
                    val words = listOfNotNull(watchedPercent(item.positionMs, item.durationMs).takeIf { state.showCwBar }, item.lastEpisodeLabel?.takeIf { it.isNotBlank() && it != item.title }?.let(::shortEpisode)).joinToString(" · ")
                    val time = listOfNotNull(left, ends).joinToString(" · ") { com.pova.ui.data.Lang.t(it) }
                    if (words.isNotEmpty()) NameText(words, color = Color.White.copy(alpha = 0.78f), fontSize = PovaTextSize.small, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (time.isNotEmpty()) NameText(time, color = Color.White.copy(alpha = 0.78f), fontSize = PovaTextSize.small, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(
                    Modifier.size(42.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)).border(1.5.dp, Color.White.copy(alpha = 0.85f), CircleShape).clickable(onClick = resume),
                    Alignment.Center,
                ) { Icon(Icons.Rounded.PlayArrow, "Resume", Modifier.size(24.dp), tint = Color.White) }
            }
            if (state.showCwBar && item.progress > 0f) com.pova.ui.components.ProgressLine(item.progress)
        }
    }
}

/** "Ends 21:45", if it went on now at the speed it is played at. New once a minute while the page is seen. */
@Composable
internal fun endsAt(state: PovaAppState, item: CatalogItem): String? {
    val context = LocalContext.current
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    var now by remember { androidx.compose.runtime.mutableLongStateOf(com.pova.ui.data.Clock.now()) }
    LaunchedEffect(lifecycle) {
        while (true) {
            lifecycle.untilSeen()
            now = com.pova.ui.data.Clock.now()
            delay(60_000L - now % 60_000L)
        }
    }
    // Asked again when the player closes, where the speed can be another one now.
    val speed = remember(item, state.activeProfile.id, state.defaultSpeedIdx, state.activePlayer == null) { state.speedOf(item) }
    val at = com.pova.ui.data.finishesAt(item, speed, now) ?: return null
    return "Ends " + android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(at))
}

internal fun watchedPercent(position: Long, duration: Long): String? =
    if (duration <= 0L) null else "${(position.coerceIn(0, duration).toDouble() * 100 / duration).toInt()}%"
