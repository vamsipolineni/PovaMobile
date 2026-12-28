package com.pova.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text as NameText
import com.pova.ui.components.Text
import com.pova.ui.data.CatalogItem
import com.pova.ui.data.TopTen
import com.pova.ui.data.sameTitle
import com.pova.ui.model.PovaAppState
import java.time.LocalDate

/** "#3 in series today", in the words of the chart that Settings asks for. */
internal fun placeWords(place: Int, chart: TopTen): String = "#$place" + when (chart.kind) {
    TopTen.Kind.MOVIES -> " in movies"
    TopTen.Kind.SERIES -> " in series"
    TopTen.Kind.BOTH -> ""
} + if (chart.week) " this week" else " today"

/** What to say about the place of [item] in the Daily Top 10. Null when it has none, or when the chart is off or of another day. */
@Composable
internal fun topTenPlace(state: PovaAppState, item: CatalogItem): String? {
    if (state.isKids || item.isLive || !state.tmdbMasterEnabled || !state.tmdbDailyChartEnabled) return null
    val extras = state.catalog.extras
    val chart = extras.chart(watchCountry(state))
    val films = extras.daily
    val place = remember(films, item) { films.take(10).indexOfFirst { it.sameTitle(item) } + 1 }
    return if (place == 0 || extras.dailyDate != LocalDate.now().toString()) null else placeWords(place, chart)
}

@Composable
internal fun TopTenPlace(words: String, modifier: Modifier = Modifier) = Row(
    modifier.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(9.dp), Alignment.CenterVertically,
) {
    // The letters are part of the mark: they do not grow with the letters of the phone.
    val scale = LocalDensity.current.fontScale
    Column(Modifier.size(28.dp).clip(RoundedCornerShape(5.dp)).background(Color(0xFFE50914)).clearAndSetSemantics {}, Arrangement.Center, Alignment.CenterHorizontally) {
        NameText("TOP", color = Color.White, fontSize = (7.5f / scale).sp, lineHeight = (8f / scale).sp, fontWeight = FontWeight.Black, letterSpacing = 0.4.sp)
        NameText("10", color = Color.White, fontSize = (13f / scale).sp, lineHeight = (13.5f / scale).sp, fontWeight = FontWeight.Black)
    }
    Text(words, Modifier.weight(1f, fill = false), color = Color.White, fontSize = 14.5.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
}
