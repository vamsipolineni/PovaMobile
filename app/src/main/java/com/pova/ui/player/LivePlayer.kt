package com.pova.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Text as NameText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pova.ui.components.Icon
import com.pova.ui.components.OptPill
import com.pova.ui.components.PovaInfinityLoader
import com.pova.ui.components.ProgressLine
import com.pova.ui.components.RatingGold
import com.pova.ui.components.RealPosterImage
import com.pova.ui.components.SerifName
import com.pova.ui.components.Text
import com.pova.ui.components.TitleLogo
import com.pova.ui.components.accentFill
import com.pova.ui.components.overVideo
import com.pova.ui.components.cardRim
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

@Composable
private fun WordButton(icon: ImageVector, text: String, active: Boolean, tint: Color? = null, onClick: () -> Unit) {
    val c = LocalPovaColors.current
    val ink = if (active) c.onAccent else Color.White
    Row(
        Modifier.height(42.dp).clip(CircleShape)
            .then(if (active) Modifier.accentFill() else Modifier.overVideo())
            .clickable(onClick = onClick).padding(horizontal = 14.dp),
        Arrangement.spacedBy(7.dp), Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = tint ?: ink, modifier = Modifier.size(19.dp))
        Text(text, color = ink, fontSize = PovaTextSize.body, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** At the foot of the player: what is on, what follows, and the way to other channels. */
@Composable
internal fun ChannelFoot(live: LiveViewModel, channel: LiveChannel, showTitle: Boolean, modifier: Modifier, buttons: List<PlayerButton>, listOpen: Boolean, onList: () -> Unit) {
    KeepTime(live)
    val (on, next) = programmesNow(live, channel)
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(PovaSpace.medium)) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(PovaSpace.tight)) {
                if (showTitle) {
                    LiveBadge()
                    SerifName(on?.title ?: channel.name, size = 26.sp)
                    if (next != null) Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("Next", color = Color.White.copy(alpha = 0.76f), fontSize = PovaTextSize.small, maxLines = 1)
                        NameText(clock(next.start) + " · " + next.title, color = Color.White.copy(alpha = 0.76f), fontSize = PovaTextSize.small, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            buttons.forEach { PlayerRound(it) }
            val saved = live.isFavourite(channel)
            WordButton(if (saved) Icons.Rounded.Star else Icons.Rounded.StarBorder, "Favourite", false, RatingGold.takeIf { saved }) { live.toggleFavourite(channel) }
            WordButton(Icons.AutoMirrored.Rounded.List, "Channels", listOpen, onClick = onList)
        }
        if (showTitle && on != null) ProgressLine(on.progress(live.now))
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
