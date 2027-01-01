package com.pova.ui.screens

import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarViewDay
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text as NameText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.pova.ui.components.untilSeen
import com.pova.ui.components.DialogButtons
import com.pova.ui.components.EmptyMessageCard
import com.pova.ui.components.GlassDialog
import com.pova.ui.components.GlassMenu
import com.pova.ui.components.Icon
import com.pova.ui.components.OptPill
import com.pova.ui.components.PageTitle
import com.pova.ui.components.PovaInfinityLoader
import com.pova.ui.components.ProgressLine
import com.pova.ui.components.RatingGold
import com.pova.ui.components.RoundButton
import com.pova.ui.components.ScreenTitle
import com.pova.ui.components.SerifName
import com.pova.ui.components.SerifTitle
import com.pova.ui.components.Text
import com.pova.ui.components.cardRim
import com.pova.ui.components.fieldColors
import com.pova.ui.components.listSlice
import com.pova.ui.components.pane
import com.pova.ui.components.pictureCard
import com.pova.ui.components.profileFill
import com.pova.ui.data.LiveChannel
import com.pova.ui.data.Programme
import com.pova.ui.model.LiveViewModel
import com.pova.ui.model.MainTab
import com.pova.ui.model.PovaAppState
import com.pova.ui.theme.CardCorner
import com.pova.ui.theme.LocalPovaColors
import com.pova.ui.theme.PovaMotion
import com.pova.ui.theme.PovaSpace
import com.pova.ui.theme.PovaTextSize
import com.pova.ui.theme.pageMargin
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Date

internal val LiveRed = Color(0xFFE5383B)

@Composable
fun LiveScreen(state: PovaAppState) {
    val live = state.live
    LaunchedEffect(live.playlists.size) { live.open() }
    KeepTime(live)
    // Looked up in the guide on the phone, and again whenever the time moves on.
    LaunchedEffect(live.now, live.guideChange, live.channels) { live.findEvents() }
    BackHandler(state.activePlayer == null && (live.showGuide || live.searching)) {
        if (live.showGuide) live.showGuide = false else { live.searching = false; live.query = "" }
    }
    AnimatedContent(live.showGuide, transitionSpec = { if (targetState) PovaMotion.open() else PovaMotion.close() }, label = "live page") { guide ->
        if (guide) GuidePage(live) else ChannelsPage(state, live)
    }
}

/** Moves "now" on while a page that shows it is open. */
@Composable
internal fun KeepTime(live: LiveViewModel) {
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        while (true) {
            live.now = live.time()
            delay(30_000)
            lifecycle.untilSeen()
        }
    }
}

@Composable
internal fun clock(time: Long): String {
    val context = LocalContext.current
    return remember(time) { DateFormat.getTimeFormat(context).format(Date(time)) }
}

/** What is on a channel, and what follows. Empty when no guide knows. */
@Composable
internal fun programmesNow(live: LiveViewModel, channel: LiveChannel): Pair<Programme?, Programme?> {
    val now = live.now
    var found by remember(channel.key) { mutableStateOf(live.remembered(channel)) }
    LaunchedEffect(channel.key, now, live.guideChange) { found = live.upNext(channel) }
    val on = found.firstOrNull { it.start <= now && it.end > now }
    return on to found.firstOrNull { it.start > now }
}

private val logoColours = listOf(0xFF1F5FA8, 0xFFB0561F, 0xFF9A2233, 0xFF3A7B45, 0xFFA83E78, 0xFFA87B1F, 0xFF5F3EA8, 0xFF25757F).map(::Color)

/** The logo of a channel, or a coloured tile with its name when there is none. */
@Composable
internal fun ChannelLogo(channel: LiveChannel, modifier: Modifier = Modifier, corner: Dp = 8.dp) {
    val logo = com.pova.ui.components.rememberPictureTry(channel.logo)
    val failed = channel.logo == null || logo.failed
    val shape = RoundedCornerShape(corner)
    val colour = logoColours[Math.floorMod(channel.name.hashCode(), logoColours.size)]
    Box(modifier.clip(shape).then(if (failed) Modifier.background(colour.profileFill()) else Modifier.background(Color.White.copy(alpha = 0.12f))).border(1.dp, cardRim, shape), Alignment.Center) {
        if (!failed) androidx.compose.runtime.key(logo.number) { AsyncImage(channel.logo, null, Modifier.fillMaxSize().padding(5.dp), contentScale = ContentScale.Fit, onError = { logo.onError(it.result.throwable) }) }
        else {
            val first = channel.name.split(' ', '-', '_', '|', ':').firstOrNull { it.isNotBlank() }.orEmpty()
            NameText(first.take(5).uppercase(), color = Color.White, fontSize = PovaTextSize.small, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        }
    }
}

@Composable
internal fun LiveBadge() = Box(Modifier.clip(RoundedCornerShape(5.dp)).background(LiveRed).padding(horizontal = 7.dp, vertical = 2.dp)) {
    NameText("LIVE", color = Color.White, fontSize = PovaTextSize.label, lineHeight = 14.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.6.sp)
}

@Composable
internal fun FavouriteStar(live: LiveViewModel, channel: LiveChannel) {
    val on = live.isFavourite(channel)
    Box(Modifier.size(44.dp).clip(CircleShape).clickable { live.toggleFavourite(channel) }, Alignment.Center) {
        Icon(
            if (on) Icons.Rounded.Star else Icons.Rounded.StarBorder, if (on) "Remove from favourites" else "Add to favourites",
            tint = if (on) RatingGold else Color.White.copy(alpha = 0.40f), modifier = Modifier.size(22.dp),
        )
    }
}

// ---- The channels

@Composable
private fun ChannelsPage(state: PovaAppState, live: LiveViewModel) {
    val c = LocalPovaColors.current
    val margin = pageMargin()
    val shown = live.shown
    // With a search or a group the page is about what was asked for, so the list comes first.
    val isPlain = live.group == LiveViewModel.ALL && live.query.isBlank()
    val channels = androidx.compose.foundation.lazy.rememberLazyListState()
    var handled by remember { mutableStateOf(state.liveScrollToTopTick) }
    LaunchedEffect(state.liveScrollToTopTick) {
        if (handled != state.liveScrollToTopTick) {
            handled = state.liveScrollToTopTick
            channels.animateScrollToItem(0)
        }
    }
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(top = PovaSpace.small)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = margin), Arrangement.spacedBy(PovaSpace.small), Alignment.CenterVertically) {
                ScreenTitle("Live TV", Modifier.weight(1f))
                RoundButton(Icons.Rounded.CalendarViewDay, "TV guide", tint = c.accent) { live.showGuide = true }
                RoundButton(if (live.searching) Icons.Rounded.Close else Icons.Rounded.Search, if (live.searching) "Close" else "Search", tint = c.accent) {
                    live.searching = !live.searching
                    live.query = ""
                }
                RoundButton(Icons.Rounded.PlaylistPlay, "Playlists", tint = c.accent) { state.currentTab = MainTab.SETTINGS; state.settingsSubRoute = "live" }
            }
        if (live.searching) {
            OutlinedTextField(
                live.query, { live.query = it }, Modifier.fillMaxWidth().padding(horizontal = margin).padding(top = PovaSpace.medium).pane(CircleShape),
                placeholder = { Text("Search channels", color = Color.White.copy(alpha = 0.45f), fontSize = PovaTextSize.strong) },
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = c.accent, modifier = Modifier.size(20.dp)) },
                singleLine = true, shape = CircleShape, colors = fieldColors(),
            )
        }
        if (live.groups.isNotEmpty()) {
            LazyRow(Modifier.padding(top = PovaSpace.roomy), horizontalArrangement = Arrangement.spacedBy(PovaSpace.small), contentPadding = PaddingValues(horizontal = margin)) {
                items(listOf(LiveViewModel.ALL) + live.groups) { group -> OptPill(group, live.group == group) { live.group = group } }
            }
            Spacer(Modifier.height(12.dp))
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = channels, contentPadding = PaddingValues(bottom = PovaSpace.dock)) {
            val last = live.last
            if (isPlain && last != null) item(key = "last") { LastWatched(live, last, Modifier.padding(horizontal = margin).padding(top = PovaSpace.roomy)) }
            if (isPlain && live.events.isNotEmpty()) item(key = "events") {
                Column(Modifier.padding(top = PovaSpace.large), Arrangement.spacedBy(PovaSpace.medium)) {
                    SerifTitle("Events now", Modifier.padding(horizontal = margin))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(PovaSpace.medium), contentPadding = PaddingValues(horizontal = margin)) {
                        items(live.events, key = { it.channel.key }) { event -> EventCard(live, event) { live.play(event.channel, live.events.map { it.channel }) } }
                    }
                }
            }
            if (isPlain && live.favourites.isNotEmpty()) item(key = "favourites") { ChannelTiles(live, "Favourites", live.favourites, margin) }
            if (isPlain && live.recent.isNotEmpty()) item(key = "recent") { ChannelTiles(live, "Recently watched", live.recent, margin) }
            item(key = "heading") {
                Box(Modifier.padding(horizontal = margin).padding(top = PovaSpace.large, bottom = PovaSpace.medium)) {
                    if (live.group == LiveViewModel.ALL) SerifTitle("All channels") else SerifName(live.group)
                }
            }
            if (shown.isEmpty()) item(key = "empty") {
                Box(Modifier.fillMaxWidth().padding(horizontal = margin).padding(top = PovaSpace.medium), Alignment.Center) {
                    when {
                        live.isLoading || live.busy != null -> PovaInfinityLoader()
                        live.query.isNotBlank() -> EmptyMessageCard("No channel found", "Try another name.", "")
                        else -> EmptyMessageCard("No channels", "The playlist could not be loaded. Check it in Settings.", "!", "Playlists") {
                            state.currentTab = MainTab.SETTINGS
                            state.settingsSubRoute = "live"
                        }
                    }
                }
            }
            itemsIndexed(shown, key = { _, channel -> channel.key }, contentType = { _, _ -> "channel" }) { index, channel ->
                Box(Modifier.padding(horizontal = margin).listSlice(index == 0, index == shown.lastIndex)) {
                    ChannelRow(live, channel) { live.play(channel, shown) }
                }
            }
        }
    }
}

@Composable
internal fun ChannelRow(live: LiveViewModel, channel: LiveChannel, small: Boolean = false, note: String? = null, onClick: () -> Unit) {
    val (on, next) = programmesNow(live, channel)
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 14.dp, end = 6.dp, top = 11.dp, bottom = 11.dp),
        Arrangement.spacedBy(PovaSpace.medium), Alignment.CenterVertically,
    ) {
        ChannelLogo(channel, Modifier.size(58.dp, 44.dp))
        Column(Modifier.weight(1f), Arrangement.spacedBy(PovaSpace.micro)) {
            NameText(channel.name, color = Color.White, fontSize = PovaTextSize.strong, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (note != null) Text(note, color = LocalPovaColors.current.accent, fontSize = PovaTextSize.small, maxLines = 1)
            else if (on != null) NameText(on.title, color = Color.White.copy(alpha = 0.76f), fontSize = PovaTextSize.small, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!small && next != null) NameText(
                clock(next.start) + " · " + next.title, color = Color.White.copy(alpha = 0.50f), fontSize = PovaTextSize.small, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (on != null) ProgressLine(on.progress(live.now), Modifier.padding(top = 3.dp), height = 3.dp)
        }
        FavouriteStar(live, channel)
    }
}

@Composable
private fun ChannelTiles(live: LiveViewModel, name: String, channels: List<LiveChannel>, margin: Dp) = Column(Modifier.padding(top = PovaSpace.large), Arrangement.spacedBy(PovaSpace.medium)) {
    SerifTitle(name, Modifier.padding(horizontal = margin))
    LazyRow(horizontalArrangement = Arrangement.spacedBy(PovaSpace.medium), contentPadding = PaddingValues(horizontal = margin)) {
        items(channels, key = { it.key }) { channel ->
            Column(
                Modifier.width(80.dp).clip(RoundedCornerShape(10.dp)).clickable { live.play(channel, channels) },
                Arrangement.spacedBy(PovaSpace.tight), Alignment.CenterHorizontally,
            ) {
                ChannelLogo(channel, Modifier.size(80.dp, 58.dp), 10.dp)
                NameText(channel.name, color = Color.White, fontSize = PovaTextSize.label, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            }
        }
    }
}

/** A match, a concert or another event that is on now. */
@Composable
private fun EventCard(live: LiveViewModel, event: com.pova.ui.data.LiveEvent, onClick: () -> Unit) {
    val (channel, show) = event.channel to event.programme
    val colour = logoColours[Math.floorMod(channel.name.hashCode(), logoColours.size)]
    Box(Modifier.size(250.dp, 146.dp).pictureCard(RoundedCornerShape(CardCorner.large)).clickable(onClick = onClick)) {
        Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(lerp(colour, Color.Black, 0.15f), lerp(colour, Color.Black, 0.72f)))))
        if (show.picture != null) AsyncImage(show.picture, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.15f to Color.Black.copy(alpha = 0.10f), 1f to Color.Black.copy(alpha = 0.82f))))
        ChannelLogo(channel, Modifier.align(Alignment.TopEnd).padding(12.dp).size(52.dp, 38.dp))
        Row(Modifier.align(Alignment.TopStart).padding(12.dp), Arrangement.spacedBy(PovaSpace.tight), Alignment.CenterVertically) {
            LiveBadge()
            Text(event.kind.label, color = Color.White, fontSize = PovaTextSize.label, fontWeight = FontWeight.SemiBold)
        }
        Column(Modifier.align(Alignment.BottomStart).padding(12.dp), Arrangement.spacedBy(3.dp)) {
            NameText(show.title, color = Color.White, fontSize = PovaTextSize.strong, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            NameText(channel.name + " · " + clock(show.end), color = Color.White.copy(alpha = 0.76f), fontSize = PovaTextSize.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            ProgressLine(show.progress(live.now), Modifier.padding(top = 3.dp), height = 3.dp)
        }
    }
}

/** Back to the channel that was on last. */
@Composable
private fun LastWatched(live: LiveViewModel, channel: LiveChannel, modifier: Modifier) {
    val (on, _) = programmesNow(live, channel)
    val colour = logoColours[Math.floorMod(channel.name.hashCode(), logoColours.size)]
    val shape = RoundedCornerShape(CardCorner.large)
    val still = com.pova.ui.components.rememberPictureTry(on?.picture)
    Box(modifier.widthIn(max = 620.dp).fillMaxWidth().height(190.dp).pictureCard(shape).clickable { live.play(channel) }) {
        if (on?.picture != null && !still.failed) androidx.compose.runtime.key(still.number) {
            AsyncImage(on.picture, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, onError = { still.onError(it.result.throwable) })
        }
        else {
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(lerp(colour, Color.Black, 0.15f), lerp(colour, Color.Black, 0.72f)))))
            ChannelLogo(channel, Modifier.align(Alignment.TopEnd).padding(18.dp).size(92.dp, 66.dp), 12.dp)
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.25f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.78f))))
        Column(Modifier.align(Alignment.BottomStart).padding(16.dp), Arrangement.spacedBy(PovaSpace.tight)) {
            Row(horizontalArrangement = Arrangement.spacedBy(PovaSpace.small), verticalAlignment = Alignment.CenterVertically) {
                LiveBadge()
                if (on != null) NameText(channel.name + " ·", Modifier.weight(1f, fill = false), color = Color.White.copy(alpha = 0.80f), fontSize = PovaTextSize.small, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Last watched", color = Color.White.copy(alpha = 0.80f), fontSize = PovaTextSize.small, maxLines = 1)
            }
            SerifName(on?.title ?: channel.name, size = 22.sp)
            if (on != null) {
                val left = ((on.end - live.now) / 60_000L).coerceAtLeast(1)
                Text("Ends ${clock(on.end)} · $left min left", color = Color.White.copy(alpha = 0.76f), fontSize = PovaTextSize.small)
                ProgressLine(on.progress(live.now))
            }
        }
    }
}

// ---- The guide

private val GuideLogo = 78.dp
private val GuideRow = 66.dp
/** Half an hour is 100 dp wide. */
private val GuideMinute = 100.dp / 30
private const val MINUTE = 60_000L

@Composable
private fun GuidePage(live: LiveViewModel) {
    val c = LocalPovaColors.current
    val density = LocalDensity.current
    val zone = remember { ZoneId.systemDefault() }
    val today = Instant.ofEpochMilli(live.now).atZone(zone).toLocalDate()
    val day = today.plusDays(live.guideDay.toLong())
    fun startOf(date: LocalDate) = date.atStartOfDay(zone).toInstant().toEpochMilli()
    val halfHour = 30 * MINUTE
    // Today begins with the half hour that is on; what is over is of no use.
    val from = if (live.guideDay == 0) live.now / halfHour * halfHour else startOf(day)
    val to = startOf(day.plusDays(1)).let { if (it - from < 3 * 60 * MINUTE) from + 6 * 60 * MINUTE else it }
    val scroll = androidx.compose.runtime.key(live.guideDay) { rememberScrollState() }
    val width = GuideMinute * ((to - from) / MINUTE).toInt()
    var about by remember { mutableStateOf<Pair<LiveChannel, Programme>?>(null) }
    val channels = live.shown
    // Only what can be seen, and half an hour around it, exists. A whole day of every channel would be thousands of boxes.
    val step = with(density) { (GuideMinute * 30).toPx() }
    val onScreen = (((LocalConfiguration.current.screenWidthDp.dp - GuideLogo) / GuideMinute + 60) * MINUTE).toLong()
    val firstStep = remember(scroll, step) { derivedStateOf { (scroll.value / step).toInt() - 1 } }
    // Asked for within a row, so that moving sideways builds the boxes that come in and not the page.
    val seen = { (from + firstStep.value * halfHour).let { it..it + onScreen + halfHour } }

    Column(Modifier.fillMaxSize().statusBarsPadding().padding(top = PovaSpace.small)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = pageMargin()), Arrangement.spacedBy(PovaSpace.small), Alignment.CenterVertically) {
            PageTitle("TV guide", { live.showGuide = false }, Modifier.weight(1f))
            var choosing by remember { mutableStateOf(false) }
            fun name(offset: Int) = when (offset) { 0 -> "Today"; 1 -> "Tomorrow"; else -> today.plusDays(offset.toLong()).dayOfWeek.getDisplayName(TextStyle.FULL, com.pova.ui.data.Lang.locale) }
            Box {
                Row(
                    Modifier.pane(CircleShape).clickable { choosing = true }.padding(start = 16.dp, end = 10.dp, top = 9.dp, bottom = 9.dp),
                    Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
                ) {
                    Text(name(live.guideDay), color = Color.White, fontSize = PovaTextSize.body, fontWeight = FontWeight.SemiBold)
                    Icon(Icons.Rounded.ExpandMore, null, tint = Color.White, modifier = Modifier.size(18.dp))
                }
                GlassMenu(choosing, { choosing = false }, listOf(0, 1, 2), live.guideDay, ::name) { live.guideDay = it }
            }
        }
        if (live.playlists.none { it.guide.isNotBlank() }) Box(Modifier.padding(horizontal = pageMargin()).padding(top = PovaSpace.large)) {
            EmptyMessageCard("No TV guide", "Your playlist has no TV guide. You can add a guide link when you add the playlist.", "")
        } else Box(Modifier.weight(1f).padding(top = PovaSpace.roomy)) {
            Column {
                Row(Modifier.fillMaxWidth().height(28.dp)) {
                    Spacer(Modifier.width(GuideLogo))
                    Box(Modifier.weight(1f).horizontalScroll(scroll)) {
                        Box(Modifier.width(width).height(28.dp)) {
                            HalfHours(from, to, seen)
                        }
                    }
                }
                LazyColumn(
                    // One place takes the sideways finger for all rows; the hours above know how far it goes.
                    Modifier.fillMaxSize().scrollable(scroll, Orientation.Horizontal, reverseDirection = true),
                    contentPadding = PaddingValues(bottom = PovaSpace.dock),
                ) {
                    items(channels, key = { it.key }, contentType = { "channel" }) { channel ->
                        // Null until the guide answered: "no information" is only true after that.
                        val programmes by produceState<List<Programme>?>(null, channel.key, from, to, live.guideChange) { value = live.between(channel, from, to) }
                        Row(
                            Modifier.fillMaxWidth().height(GuideRow).drawWithContent {
                                drawContent()
                                drawRect(Color.White.copy(alpha = 0.08f), size = androidx.compose.ui.geometry.Size(size.width, 1.dp.toPx()))
                            },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.width(GuideLogo).clickable { live.play(channel, channels) }, Alignment.Center) { ChannelLogo(channel, Modifier.size(54.dp, 44.dp)) }
                            Box(Modifier.weight(1f).clipToBounds()) {
                                Box(Modifier.movedWith(scroll, width).height(GuideRow)) {
                                    if (programmes?.isEmpty() == true) Text(
                                        "No programme information", Modifier.align(Alignment.CenterStart).padding(start = PovaSpace.medium), color = Color.White.copy(alpha = 0.40f), fontSize = PovaTextSize.small,
                                    )
                                    Programmes(live, programmes.orEmpty(), from, to, seen) { programme, isOn -> if (isOn) live.play(channel, channels) else about = channel to programme }
                                }
                            }
                        }
                    }
                }
            }
            if (live.guideDay == 0) Box(
                Modifier.fillMaxSize().drawWithContent {
                    val x = GuideLogo.toPx() + GuideMinute.toPx() * ((live.now - from) / MINUTE.toFloat()) - scroll.value
                    if (x >= GuideLogo.toPx()) {
                        drawCircle(LiveRed, 5.dp.toPx(), Offset(x, 26.dp.toPx()))
                        drawLine(LiveRed, Offset(x, 26.dp.toPx()), Offset(x, 28.dp.toPx() + minOf(size.height, GuideRow.toPx() * channels.size)), 2.dp.toPx())
                    }
                },
            )
            if (channels.isEmpty() && (live.isLoading || live.busy != null)) Box(Modifier.fillMaxSize(), Alignment.Center) { PovaInfinityLoader() }
        }
    }
    about?.let { (channel, programme) ->
        GlassDialog({ about = null }, programme.title) {
            NameText(channel.name + " · " + clock(programme.start) + " – " + clock(programme.end), color = c.accent, fontSize = PovaTextSize.body, fontWeight = FontWeight.SemiBold)
            if (programme.about.isNotBlank()) NameText(programme.about, color = Color.White.copy(alpha = 0.80f), fontSize = PovaTextSize.body, lineHeight = 20.sp)
            DialogButtons("Watch channel", { about = null; live.play(channel, channels) }, { about = null })
        }
    }
}

/** As wide as the whole day, and where the hours above are. Read while placing, so moving measures and builds nothing. */
private fun Modifier.movedWith(scroll: ScrollState, width: Dp) = layout { measurable, limits ->
    val content = measurable.measure(limits.copy(minWidth = width.roundToPx(), maxWidth = width.roundToPx()))
    layout(limits.maxWidth, content.height) { content.place(-scroll.value, 0) }
}

@Composable
private fun HalfHours(from: Long, to: Long, seen: () -> LongRange) {
    val now = seen()
    (from until to step 30 * MINUTE).forEach { time ->
        if (time in now) androidx.compose.runtime.key(time) {
            NameText(clock(time), Modifier.offset(x = GuideMinute * ((time - from) / MINUTE).toInt()), color = Color.White.copy(alpha = 0.62f), fontSize = PovaTextSize.small, maxLines = 1)
        }
    }
}

/** The programmes of one channel that are in sight, or nearly. Those that stay are kept as they are. */
@Composable
private fun Programmes(live: LiveViewModel, all: List<Programme>, from: Long, to: Long, seen: () -> LongRange, onClick: (Programme, Boolean) -> Unit) {
    val now = seen()
    all.forEach { programme ->
        if (programme.end > now.first && programme.start < now.last) androidx.compose.runtime.key(programme.start) {
            val begins = maxOf(programme.start, from)
            val length = GuideMinute * ((minOf(programme.end, to) - begins) / MINUTE.toFloat())
            val isOn = programme.start <= live.now && programme.end > live.now
            GuideBlock(programme, isOn, Modifier.offset(x = GuideMinute * ((begins - from) / MINUTE.toFloat())).width((length - 4.dp).coerceAtLeast(6.dp))) { onClick(programme, isOn) }
        }
    }
}

@Composable
private fun GuideBlock(programme: Programme, isOn: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = LocalPovaColors.current
    val shape = RoundedCornerShape(8.dp)
    Column(
        modifier.padding(vertical = 7.dp).fillMaxSize().clip(shape)
            .background(if (isOn) c.accent.copy(alpha = 0.32f) else Color.White.copy(alpha = 0.08f))
            .border(1.dp, if (isOn) c.accent.copy(alpha = 0.60f) else Color.White.copy(alpha = 0.12f), shape)
            .clickable(onClick = onClick).padding(horizontal = 9.dp, vertical = 7.dp),
        Arrangement.spacedBy(PovaSpace.micro),
    ) {
        NameText(programme.title, color = Color.White, fontSize = PovaTextSize.small, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (isOn) Text("Now", color = Color.White.copy(alpha = 0.66f), fontSize = PovaTextSize.label, maxLines = 1)
        else NameText(clock(programme.start), color = Color.White.copy(alpha = 0.50f), fontSize = PovaTextSize.label, maxLines = 1)
    }
}
