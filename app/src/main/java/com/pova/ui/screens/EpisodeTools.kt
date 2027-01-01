package com.pova.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RemoveDone
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pova.ui.components.GlassSheet
import com.pova.ui.components.Icon
import com.pova.ui.components.LongPressPopupContainer
import com.pova.ui.components.MainButton
import com.pova.ui.components.PopupAction
import com.pova.ui.components.RoundButton
import com.pova.ui.components.Text
import com.pova.ui.components.accentFill
import com.pova.ui.data.CatalogItem
import com.pova.ui.data.EpisodeItem
import com.pova.ui.data.FastDownloadStatus
import com.pova.ui.data.Lang
import com.pova.ui.data.PovaDownloader
import com.pova.ui.data.ShowBadge
import com.pova.ui.data.releaseDay
import com.pova.ui.model.PovaAppState
import com.pova.ui.theme.LocalPovaColors
import com.pova.ui.theme.PovaShape
import com.pova.ui.theme.PovaSpace
import com.pova.ui.theme.PovaTextSize
import kotlinx.coroutines.launch
import java.time.LocalDate
import androidx.compose.material3.Text as NameText

/** The words of a badge, in the language of the app. The hour is only there when a broadcast is confirmed. */
internal fun badgeWords(badge: ShowBadge, today: LocalDate, time: (Long) -> String): String = when (badge.kind) {
    ShowBadge.Kind.NEW_EPISODE -> Lang.t("New Episode")
    ShowBadge.Kind.NEW_SEASON -> Lang.t("New Season")
    ShowBadge.Kind.NEXT -> listOfNotNull(
        Lang.t("Next Episode"), Lang.t(dayName(LocalDate.parse(badge.day), today)), badge.at.takeIf { it > 0L }?.let(time),
    ).joinToString(" · ")
}

@Composable
internal fun BadgePill(badge: ShowBadge, modifier: Modifier = Modifier, today: LocalDate = LocalDate.now()) {
    val context = LocalContext.current
    NameText(
        badgeWords(badge, today) { android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(it)) },
        modifier.clip(CircleShape).accentFill().padding(horizontal = 11.dp, vertical = 4.dp),
        color = LocalPovaColors.current.onAccent, fontSize = PovaTextSize.label, lineHeight = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
    )
}

/** Said where a tab has nothing to show. */
@Composable
internal fun TabNote(text: String, margin: Dp) = Text(
    text, Modifier.fillMaxWidth().padding(horizontal = margin, vertical = 40.dp), color = Color.White.copy(alpha = 0.62f), fontSize = PovaTextSize.body, textAlign = TextAlign.Center,
)

private fun isOut(episode: EpisodeItem) = episode.releaseDay.let { it == null || it <= LocalDate.now().toString() }

/** How much of the season was watched, and what can be done with all of it. */
@Composable
internal fun SeasonTools(state: PovaAppState, item: CatalogItem, season: List<EpisodeItem>, all: List<EpisodeItem>, modifier: Modifier, onDownload: () -> Unit) {
    val out = season.filter(::isOut)
    val seen = out.count { state.isEpisodeWatched(item, it) }
    val whole = out.isNotEmpty() && seen == out.size
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(PovaSpace.small), Alignment.CenterVertically) {
        Text(
            (if (season.size == 1) "1 episode" else "${season.size} episodes") + if (seen > 0) " · $seen watched" else "",
            Modifier.weight(1f), color = Color.White.copy(alpha = 0.66f), fontSize = PovaTextSize.small,
        )
        if (out.isEmpty()) return@Row
        RoundButton(if (whole) Icons.Rounded.RemoveDone else Icons.Rounded.DoneAll, if (whole) "Mark season as unwatched" else "Mark season as watched") { state.markEpisodes(item, out, all, !whole) }
        RoundButton(Icons.Rounded.Download, "Download episodes", onClick = onDownload)
    }
}

/** What a long press on an episode offers. */
@Composable
internal fun EpisodeOptions(state: PovaAppState) {
    val popup = state.episodePopup ?: return
    val item = popup.item
    val episode = popup.episode
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val watched = state.isEpisodeWatched(item, episode)
    var shows by remember(popup) { mutableStateOf(false) }
    val hidden = state.isSpoiler(item, episode) && !shows
    val label = "S${episode.season} · E${episode.episode} · ${episode.title}"
    LongPressPopupContainer(
        title = episode.title.ifBlank { Lang.t("Episode ${episode.episode}") },
        line = Lang.t("Season ${episode.season} · Episode ${episode.episode}") + if (episode.runtime.isBlank()) "" else " · ${episode.runtime}",
        imageUrl = popup.picture, soft = hidden,
        onDismiss = { state.episodePopup = null },
        main = "Play" to { scope.launch { state.openStreamPicker(item, episode.id, label) }; Unit },
        actions = listOfNotNull(
            if (!isOut(episode)) null else PopupAction("Download", Icons.Rounded.Download) {
                askForDownloadNotice(context)
                // The card is gone by then, and with it everything that belongs to it.
                state.library.launch { state.downloadEpisodes(context, item, listOf(episode)) }
            },
            PopupAction(if (watched) "Watched" else "Mark watched", Icons.Rounded.CheckCircle, watched) { state.markEpisodes(item, listOf(episode), popup.all, !watched) },
        ),
        more = if (episode.overview.isBlank()) null else ({
            if (hidden) Text(
                "Show the story", Modifier.fillMaxWidth().clip(PovaShape.control).clickable(role = Role.Button) { shows = true }.padding(vertical = 10.dp),
                color = LocalPovaColors.current.accent, fontSize = PovaTextSize.body, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
            ) else NameText(episode.overview, Modifier.padding(horizontal = 4.dp, vertical = 4.dp), color = Color.White.copy(alpha = 0.80f), fontSize = PovaTextSize.body, lineHeight = 20.sp)
        }),
    )
}

/** Choosing episodes of a season to save. All that are out and not there yet are chosen at first. */
@Composable
internal fun SeasonDownloads(state: PovaAppState, item: CatalogItem, season: List<EpisodeItem>, number: Int, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val out = remember(season) { season.filter(::isOut) }
    val there = PovaDownloader.tasks.filter { it.profileId == state.activeProfile.id && it.status != FastDownloadStatus.FAILED }.mapNotNullTo(HashSet()) { it.about?.videoId }
    val open = out.filter { it.id !in there }
    var chosen by remember(season) { mutableStateOf(open.mapTo(HashSet<String>()) { it.id } as Set<String>) }
    val picked = open.filter { it.id in chosen }
    val c = LocalPovaColors.current
    GlassSheet(onDismiss, Lang.t("Download episodes")) {
        Row(Modifier.fillMaxWidth().padding(horizontal = PovaSpace.page).padding(bottom = PovaSpace.small), verticalAlignment = Alignment.CenterVertically) {
            com.pova.ui.components.SerifTitle(seasonName(number), Modifier.weight(1f))
            if (open.isNotEmpty()) Text(
                if (picked.size == open.size) "Select none" else "Select all",
                Modifier.clip(CircleShape).clickable { chosen = if (picked.size == open.size) emptySet() else open.mapTo(HashSet()) { it.id } }.padding(horizontal = PovaSpace.medium, vertical = PovaSpace.small),
                color = c.accent, fontSize = PovaTextSize.body, fontWeight = FontWeight.SemiBold,
            )
        }
        LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = 460.dp)) {
            items(out, key = { "${it.season}:${it.episode}:${it.id}" }) { episode ->
                val saved = episode.id in there
                val on = saved || episode.id in chosen
                Row(
                    Modifier.fillMaxWidth().clickable(enabled = !saved) { chosen = if (episode.id in chosen) chosen - episode.id else chosen + episode.id }
                        .semantics(mergeDescendants = true) { role = Role.Checkbox; toggleableState = if (on) ToggleableState.On else ToggleableState.Off }
                        .padding(horizontal = PovaSpace.page, vertical = PovaSpace.medium),
                    Arrangement.spacedBy(PovaSpace.medium), Alignment.CenterVertically,
                ) {
                    if (saved) Box(Modifier.size(24.dp).background(Color.White.copy(alpha = 0.12f), CircleShape), Alignment.Center) { Icon(Icons.Rounded.Check, null, Modifier.size(16.dp), tint = Color.White) }
                    else Icon(if (on) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null, Modifier.size(24.dp), tint = if (on) c.accent else Color.White.copy(alpha = 0.45f))
                    Column(Modifier.weight(1f)) {
                        NameText("${episode.episode}. " + episode.title.ifBlank { Lang.t("Episode ${episode.episode}") }, color = Color.White.copy(alpha = if (saved) 0.6f else 1f), fontSize = PovaTextSize.strong, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val note = if (saved) "Already in your downloads" else if (state.isEpisodeWatched(item, episode)) "Watched" else ""
                        if (note.isNotEmpty()) Text(note, color = Color.White.copy(alpha = 0.60f), fontSize = PovaTextSize.small)
                    }
                }
            }
        }
        if (open.isEmpty()) Text("Already in your downloads", Modifier.fillMaxWidth().padding(PovaSpace.roomy), color = Color.White.copy(alpha = 0.7f), textAlign = TextAlign.Center)
        else MainButton(
            when (picked.size) { 0 -> "Choose episodes"; 1 -> "Download 1 episode"; else -> "Download ${picked.size} episodes" },
            Modifier.fillMaxWidth().padding(PovaSpace.page), icon = Icons.Rounded.Download,
        ) {
            if (picked.isNotEmpty()) {
                askForDownloadNotice(context)
                state.library.launch { state.downloadEpisodes(context, item, picked) }
                onDismiss()
            }
        }
    }
}
