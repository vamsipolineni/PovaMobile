package com.pova.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text as NameText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pova.ui.components.OptPill
import com.pova.ui.components.PovaInfinityLoader
import com.pova.ui.components.ProgressLine
import com.pova.ui.components.RealPosterImage
import com.pova.ui.components.SerifName
import com.pova.ui.components.Text
import com.pova.ui.components.TitleLogo
import com.pova.ui.components.listSlice
import com.pova.ui.data.LiveChannel
import com.pova.ui.model.LiveViewModel
import com.pova.ui.model.PlayerSession
import com.pova.ui.screens.ChannelLogo
import com.pova.ui.screens.ChannelRow
import com.pova.ui.screens.KeepTime
import com.pova.ui.screens.LiveBadge
import com.pova.ui.screens.clock
import com.pova.ui.screens.heroArt
import com.pova.ui.screens.programmesNow
import com.pova.ui.theme.LocalPovaColors
import com.pova.ui.theme.PovaSpace
import com.pova.ui.theme.PovaTextSize

/** Until the first picture of the film: its wide picture, and its logo in the middle. */
@Composable
internal fun StartScreen(session: PlayerSession, channel: LiveChannel?, episode: String?, source: String) {
    val item = session.item
    Box(Modifier.fillMaxSize().background(Color.Black), Alignment.Center) {
        if (channel == null) RealPosterImage(remember(item) { item.backgroundUrl ?: item.heroArt("background").firstOrNull() ?: item.posterUrl }, "", Modifier.fillMaxSize())
        else {
            val accent = LocalPovaColors.current.accent
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(accent.copy(alpha = 0.26f), Color.Transparent))))
        }
        // Darkest behind the logo, and so wide that no edge of it can be seen.
        Box(Modifier.fillMaxSize().drawBehind {
            drawRect(Brush.radialGradient(0f to Color.Black.copy(alpha = 0.62f), 0.55f to Color.Black.copy(alpha = 0.28f), 1f to Color.Black.copy(alpha = 0.42f), radius = size.maxDimension * 0.58f))
        })
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (channel != null) {
                ChannelLogo(channel, Modifier.size(132.dp, 94.dp), 14.dp)
                SerifName(channel.name, size = 26.sp)
            } else TitleLogo(item.title, remember(item) { item.heroArt("logo") }, Modifier.padding(horizontal = 24.dp), height = 104.dp, width = 0.40f, size = 40.sp, lines = 2, centred = true)
            if (episode != null) NameText(episode, color = Color.White.copy(alpha = 0.90f), fontSize = PovaTextSize.strong, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                PovaInfinityLoader(width = 42.dp, height = 20.dp)
                Text(source, color = Color.White.copy(alpha = 0.72f), fontSize = PovaTextSize.small, maxLines = 1)
            }
        }
    }
}

/** While a finger swipes: the channel that comes when it lets go. */
@Composable
internal fun ChannelTurn(channel: LiveChannel, by: Int, modifier: Modifier) = Row(
    modifier.background(Color.Black.copy(alpha = 0.72f), androidx.compose.foundation.shape.RoundedCornerShape(22.dp)).padding(horizontal = 20.dp, vertical = 14.dp),
    Arrangement.spacedBy(PovaSpace.medium), Alignment.CenterVertically,
) {
    ChannelLogo(channel, Modifier.size(72.dp, 52.dp), 10.dp)
    Column {
        Text(if (by > 0) "Next channel" else "Previous channel", color = Color.White.copy(alpha = 0.70f), fontSize = PovaTextSize.small)
        NameText(channel.name, color = Color.White, fontSize = PovaTextSize.strong, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** At the top of the player: which channel this is. */
@Composable
internal fun ChannelHead(live: LiveViewModel, channel: LiveChannel, modifier: Modifier) = Row(modifier, Arrangement.spacedBy(PovaSpace.medium), Alignment.CenterVertically) {
    val (place, all) = live.placeOf(channel)
    ChannelLogo(channel, Modifier.size(54.dp, 40.dp))
    Column {
        NameText(channel.name, color = Color.White, fontSize = PovaTextSize.strong, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (place > 0) Text("Channel $place of $all", color = Color.White.copy(alpha = 0.70f), fontSize = PovaTextSize.small, maxLines = 1)
    }
}

/** What is on, from when until when, and what follows. It stands where a film has its time bar. */
@Composable
internal fun ChannelNow(live: LiveViewModel, channel: LiveChannel, modifier: Modifier = Modifier) {
    KeepTime(live)
    val (on, next) = programmesNow(live, channel)
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(9.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            LiveBadge()
            NameText(on?.title ?: channel.name, Modifier.weight(1f), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (next != null) {
                Text("Next", color = Color.White.copy(alpha = 0.60f), fontSize = 13.sp, maxLines = 1)
                NameText(next.title, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (on != null) Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            NameText(clock(on.start), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            ProgressLine(on.progress(live.now), Modifier.weight(1f), height = 4.dp)
            NameText(clock(on.end), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

private const val FAVOURITES = "Favourites"

/** The channels, beside the picture that goes on. */
@Composable
internal fun ChannelList(live: LiveViewModel, watching: LiveChannel) {
    var group by remember { mutableStateOf(if (live.isFavourite(watching)) FAVOURITES else LiveViewModel.ALL) }
    val groups = remember(live.groups, live.favourites.isEmpty()) { listOfNotNull(FAVOURITES.takeIf { live.favourites.isNotEmpty() }, LiveViewModel.ALL) + live.groups }
    val channels = remember(group, live.channels, live.favourites) {
        when (group) {
            FAVOURITES -> live.favourites
            LiveViewModel.ALL -> live.channels
            else -> live.channels.filter { it.group == group }
        }
    }
    val scroll = rememberLazyListState()
    LaunchedEffect(group) { scroll.scrollToItem((channels.indexOfFirst { it.key == watching.key } - 1).coerceAtLeast(0)) }
    Column(Modifier.fillMaxSize(), Arrangement.spacedBy(PovaSpace.medium)) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(PovaSpace.tight)) { items(groups) { OptPill(it, it == group) { group = it } } }
        LazyColumn(state = scroll) {
            itemsIndexed(channels, key = { _, channel -> channel.key }) { index, channel ->
                val isOn = channel.key == watching.key
                Box(Modifier.listSlice(index == 0, index == channels.lastIndex, lit = isOn)) {
                    ChannelRow(live, channel, small = true, note = if (isOn) "Watching now" else null) { if (!isOn) live.play(channel, channels) }
                }
            }
        }
    }
}
