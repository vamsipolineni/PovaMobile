package com.pova.ui.screens

import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import com.pova.ui.components.BigCard
import com.pova.ui.components.RowLine
import com.pova.ui.components.SerifTitle
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import com.pova.ui.components.Text
import androidx.compose.material3.Text as NameText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pova.ui.components.EmptyMessageCard
import com.pova.ui.components.PovaInfinityLoader
import com.pova.ui.components.RealPosterImage
import com.pova.ui.components.RoundButton
import com.pova.ui.components.accentFill
import com.pova.ui.components.pane
import com.pova.ui.data.ComingUp
import com.pova.ui.data.Lang
import com.pova.ui.data.isShow
import com.pova.ui.model.MainTab
import com.pova.ui.model.PovaAppState
import com.pova.ui.theme.LocalPovaColors
import com.pova.ui.theme.PovaShape
import com.pova.ui.theme.PovaSpace
import com.pova.ui.theme.PovaTextSize
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.WeekFields

/** New episodes of saved shows, on a month and as a list below it. */
@Composable
internal fun ComingSoon(state: PovaAppState, today: LocalDate = LocalDate.now()) {
    val context = LocalContext.current
    val model = state.discover
    val shows = state.savedItems.filter { it.isShow }
    val keys = shows.map { "${it.type}:${it.id}" }.toSet()
    // Always for everything saved; a kids profile then sees its own part.
    LaunchedEffect(state.activeProfile.id, state.library.savedItems.size, state.isOffline, state.settings.airing) { model.refreshUpcoming(context, state.library.savedItems) }
    val all = model.upcoming.filter { it.showKey in keys && it.day >= today.toString() }
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    var month by rememberSaveable { mutableStateOf(YearMonth.from(today).toString()) }

    if (shows.isEmpty()) {
        EmptyMessageCard(
            "No shows saved yet", "Save a series and its next episodes appear here on their day.", "",
            actionLabel = "Find a series", onAction = { state.searchFilter = "Series"; state.currentTab = MainTab.SEARCH },
        )
        return
    }
    val days = all.filter { chosen == null || it.day == chosen }.groupBy { it.day }.toSortedMap()
    var showMonth by rememberSaveable { mutableStateOf(false) }
    val counts = all.groupBy { it.day }.mapValues { it.value.size }
    val showOf = { episode: ComingUp -> shows.firstOrNull { "${it.type}:${it.id}" == episode.showKey } }
    val first = days.values.firstOrNull()?.firstOrNull()
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(PovaSpace.medium), contentPadding = PaddingValues(bottom = PovaSpace.dock)) {
        item(key = "days") {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(PovaSpace.small), Alignment.CenterVertically) {
                WeekStrip(today, counts, chosen, Modifier.weight(1f)) { day -> chosen = if (chosen == day) null else day }
                RoundButton(if (showMonth) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.CalendarMonth, if (showMonth) "Hide the month" else "Show the month", size = 46.dp) { showMonth = !showMonth }
            }
        }
        if (showMonth) item(key = "month") {
            MonthGrid(YearMonth.parse(month), today, counts, chosen, onMonth = { month = it.toString() }) { day ->
                chosen = if (chosen == day) null else day
            }
        }
        if (model.isLoadingUpcoming) item(key = "loading") {
            Box(Modifier.fillMaxWidth().padding(PovaSpace.small), Alignment.Center) { PovaInfinityLoader(width = 40.dp, height = 16.dp) }
        }
        if (first != null) item(key = "first") {
            val show = showOf(first)
            BigCard(
                show?.backgroundUrl ?: first.posterUrl, first.show, Modifier.widthIn(max = 620.dp), eyebrow = dayAndTime(first, today, context),
                facts = "Season ${first.season} · Episode ${first.episode}" + if (first.title.isBlank()) "" else " · ${first.title}",
                artHeight = 230.dp, logos = remember(show) { show?.heroArt("logo").orEmpty() }, onClick = { show?.let { state.openDetails(it) } },
            )
        }
        val later = days.values.flatten().drop(1)
        if (later.isNotEmpty()) {
            item(key = "next") { SerifTitle(if (chosen == null) "Next days" else "Also on this day", Modifier.padding(top = PovaSpace.small)) }
            item(key = "list") {
                Column(Modifier.fillMaxWidth().pane(PovaShape.card)) {
                    later.forEachIndexed { index, episode ->
                        if (index > 0) RowLine()
                        EpisodeLine(episode, dayAndTime(episode, today, context)) { showOf(episode)?.let { state.openDetails(it) } }
                    }
                }
            }
        }
        if (days.isEmpty() && !model.isLoadingUpcoming) item(key = "none") {
            if (model.upcomingFailed) EmptyMessageCard("Couldn't load the calendar", "Your add-ons did not answer. Check your connection.", "!", "Try again") {
                model.refreshUpcoming(context, state.library.savedItems, force = true)
            } else EmptyMessageCard("Nothing announced", "None of your saved shows has a date for its next episode right now.", "")
        }
    }
}

/** With the hour where a broadcast is confirmed. Streaming services can be later than that. */
private fun dayAndTime(episode: ComingUp, today: LocalDate, context: android.content.Context): String {
    val day = dayName(LocalDate.parse(episode.day), today)
    return if (episode.at <= 0L) day else Lang.t(day) + " · " + Lang.t("Broadcast") + " " + android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(episode.at))
}

internal fun dayName(day: LocalDate, today: LocalDate): String = when (day) {
    today -> "Today"
    today.plusDays(1) -> "Tomorrow"
    else -> day.format(DateTimeFormatter.ofPattern(if (day.year == today.year) "EEEE d MMMM" else "EEE d MMMM yyyy", Lang.locale))
}

/** Today and the two weeks after it. Days with an episode carry a dot. */
@Composable
private fun WeekStrip(today: LocalDate, counts: Map<String, Int>, chosen: String?, modifier: Modifier, onDay: (String) -> Unit) {
    val c = LocalPovaColors.current
    LazyRow(modifier, horizontalArrangement = Arrangement.spacedBy(PovaSpace.tight)) {
        items(15) { ahead ->
            val day = today.plusDays(ahead.toLong())
            val key = day.toString()
            val count = counts[key] ?: 0
            val on = chosen == key || (chosen == null && ahead == 0)
            Column(
                Modifier.size(48.dp, 68.dp).then(if (on) Modifier.clip(PovaShape.control).accentFill() else Modifier.pane(PovaShape.control))
                    .clickable(enabled = count > 0) { onDay(key) }
                    .semantics { contentDescription = dayName(day, today) + if (count > 0) ", $count" else "" },
                Arrangement.Center, Alignment.CenterHorizontally,
            ) {
                val ink = if (on) c.onAccent else Color.White.copy(alpha = if (count > 0) 1f else 0.55f)
                NameText(day.dayOfWeek.getDisplayName(TextStyle.SHORT, Lang.locale), color = ink, fontSize = PovaTextSize.label, maxLines = 1)
                NameText("${day.dayOfMonth}", color = ink, fontSize = PovaTextSize.title, fontFamily = com.pova.ui.theme.PovaDisplayFont, fontWeight = FontWeight.SemiBold)
                Box(Modifier.padding(top = 3.dp).size(5.dp).clip(CircleShape).background(if (count == 0) Color.Transparent else if (on) c.onAccent else c.accent))
            }
        }
    }
}

@Composable
private fun EpisodeLine(episode: ComingUp, day: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(PovaSpace.medium),
        Arrangement.spacedBy(PovaSpace.medium), Alignment.CenterVertically,
    ) {
        RealPosterImage(episode.posterUrl, episode.show, Modifier.size(72.dp, 48.dp).clip(PovaShape.small))
        Column(Modifier.weight(1f), Arrangement.spacedBy(PovaSpace.micro)) {
            NameText(episode.show, color = Color.White, fontSize = PovaTextSize.strong, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(day, color = LocalPovaColors.current.accent, fontSize = PovaTextSize.small, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Season ${episode.season} · Episode ${episode.episode}", color = Color.White.copy(alpha = 0.70f), fontSize = PovaTextSize.small, maxLines = 1)
        }
    }
}

@Composable
private fun MonthGrid(month: YearMonth, today: LocalDate, counts: Map<String, Int>, chosen: String?, onMonth: (YearMonth) -> Unit, onDay: (String) -> Unit) {
    val c = LocalPovaColors.current
    val firstDay = WeekFields.of(Lang.locale).firstDayOfWeek
    val blanks = (month.atDay(1).dayOfWeek.value - firstDay.value + 7) % 7
    val cells = List(blanks) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
    Column(Modifier.fillMaxWidth().pane(PovaShape.card).padding(PovaSpace.medium), Arrangement.spacedBy(PovaSpace.hair)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                month.format(DateTimeFormatter.ofPattern("LLLL yyyy", Lang.locale)), Modifier.weight(1f).padding(start = PovaSpace.tight),
                color = Color.White, fontSize = PovaTextSize.title, fontWeight = FontWeight.Bold,
            )
            if (month > YearMonth.from(today)) RoundButton(Icons.Rounded.ChevronLeft, "Previous month", size = 34.dp) { onMonth(month.minusMonths(1)) }
            Box(Modifier.size(PovaSpace.small))
            RoundButton(Icons.Rounded.ChevronRight, "Next month", size = 34.dp) { onMonth(month.plusMonths(1)) }
        }
        Row(Modifier.padding(top = PovaSpace.tight)) {
            (0L..6L).forEach {
                Text(
                    firstDay.plus(it).getDisplayName(TextStyle.NARROW, Lang.locale), Modifier.weight(1f),
                    color = c.textMuted, fontSize = PovaTextSize.label, textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold,
                )
            }
        }
        cells.chunked(7).forEach { week ->
            Row {
                repeat(7) { index ->
                    val day = week.getOrNull(index)
                    val count = day?.let { counts[it.toString()] } ?: 0
                    Box(Modifier.weight(1f).height(38.dp), Alignment.Center) {
                        if (day != null) DayCell(day, count, day == today, chosen == day.toString()) { onDay(day.toString()) }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(day: LocalDate, count: Int, isToday: Boolean, isChosen: Boolean, onClick: () -> Unit) {
    val c = LocalPovaColors.current
    Column(
        Modifier.size(36.dp).clip(CircleShape)
            .then(if (isChosen) Modifier.accentFill() else if (count > 0) Modifier.background(c.accent.copy(alpha = 0.20f)) else Modifier)
            .then(if (isToday && !isChosen) Modifier.border(1.5.dp, Color.White.copy(alpha = 0.55f), CircleShape) else Modifier)
            .clickable(enabled = count > 0, onClick = onClick)
            .semantics { if (count > 0) contentDescription = "$day, $count" },
        Arrangement.Center, Alignment.CenterHorizontally,
    ) {
        val ink = if (isChosen) c.onAccent else Color.White.copy(alpha = if (count > 0 || isToday) 1f else 0.50f)
        Text("${day.dayOfMonth}", color = ink, fontSize = PovaTextSize.small, fontWeight = if (count > 0) FontWeight.Bold else FontWeight.Medium)
        if (count > 0) Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            repeat(count.coerceAtMost(3)) { Box(Modifier.size(4.dp).clip(CircleShape).background(if (isChosen) c.onAccent else c.accent)) }
        }
    }
}
