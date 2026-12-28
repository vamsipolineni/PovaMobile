package com.pova.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text as NameText
import com.pova.ui.data.CatalogItem
import com.pova.ui.data.Lang
import com.pova.ui.data.TitleFacts
import com.pova.ui.theme.PovaSpace
import com.pova.ui.theme.PovaTextSize

/** Wins and nominations out of a line like "Won 2 Oscars. 160 wins & 220 nominations total". Zero when it names none. */
internal fun prizes(awards: String): Pair<Int, Int> {
    fun number(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE).find(awards)?.groupValues?.get(1)?.replace(",", "")?.toIntOrNull()
    // The total counts everything. Without one there is only what the line begins with.
    val wins = number("(\\d[\\d,]*) wins?\\b") ?: number("\\bwon (\\d[\\d,]*)")
    val nominations = number("(\\d[\\d,]*) nominations?\\b") ?: number("\\bnominated for (\\d[\\d,]*)")
    return (wins ?: 0) to (nominations ?: 0)
}

/** Add-ons and TMDB have different words for whether a series goes on. */
internal fun statusWord(status: String) = when (status.trim().lowercase()) {
    "returning series", "continuing", "returning", "ongoing" -> "Ongoing"
    "ended" -> "Ended"
    "canceled", "cancelled" -> "Cancelled"
    "in production" -> "In production"
    else -> status.trim()
}

/** What stands in frames below the name: for whom it is and whether it goes on, then what it won. What is not known is left out. */
internal fun highlights(item: CatalogItem, facts: TitleFacts, isShow: Boolean): List<List<String>> {
    fun said(text: String) = text.trim().takeUnless { it.equals("null", true) || it.equals("N/A", true) }.orEmpty()
    fun count(number: Int, word: String) = if (number == 0) "" else "$number $word" + if (number == 1) "" else "s"
    val (wins, nominations) = prizes(item.awards)
    return listOf(
        listOf(said(item.certification).ifEmpty { facts.age }, if (isShow) statusWord(said(item.status).ifEmpty { facts.status }) else ""),
        listOf(count(wins, "win"), count(nominations, "nomination")),
    ).map { frame -> frame.filter { it.isNotEmpty() } }.filter { it.isNotEmpty() }
}

/** Each group in one thin frame, with a line between its words. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HighlightFrames(frames: List<List<String>>, modifier: Modifier = Modifier) = FlowRow(
    modifier, horizontalArrangement = Arrangement.spacedBy(PovaSpace.small, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(PovaSpace.small),
) {
    frames.forEach { words ->
        Row(
            Modifier.border(1.dp, Color.White.copy(alpha = 0.50f), RoundedCornerShape(7.dp)).semantics(mergeDescendants = true) {}.padding(horizontal = PovaSpace.small, vertical = PovaSpace.hair),
            Arrangement.spacedBy(PovaSpace.small), Alignment.CenterVertically,
        ) {
            words.forEachIndexed { i, word ->
                if (i > 0) Box(Modifier.size(1.dp, 12.dp).background(Color.White.copy(alpha = 0.40f)))
                NameText(Lang.t(word).uppercase(), color = Color.White.copy(alpha = 0.94f), fontSize = PovaTextSize.small, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp, maxLines = 1)
            }
        }
    }
}
