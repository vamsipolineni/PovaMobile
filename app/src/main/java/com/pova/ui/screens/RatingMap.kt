package com.pova.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text as NameText
import com.pova.ui.components.GlassMenu
import com.pova.ui.components.Text
import com.pova.ui.components.pictureCard
import com.pova.ui.data.EpisodeItem
import com.pova.ui.data.EpisodeStill
import com.pova.ui.data.foldedName
import com.pova.ui.data.releaseDay
import com.pova.ui.data.Lang
import com.pova.ui.theme.PovaTextSize
import java.util.Locale

/** The colours of the map, from the best scores to the worst. */
private enum class Shade(val from: Double, val label: String, val fill: Color, val ink: Color) {
    GREAT(9.0, "9+", Color(0xFF1B8A49), Color.White), GOOD(8.0, "8–9", Color(0xFF7CC94F), Color(0xFF14180F)), FINE(7.0, "7–8", Color(0xFFF2CF45), Color(0xFF14180F)),
    WEAK(6.0, "6–7", Color(0xFFF08A3C), Color(0xFF14180F)), BAD(0.0, "Below 6", Color(0xFFCC3B3B), Color.White);
    // As the box writes it: 8.96 reads 9.0, and gets the colour of 9.0.
    companion object { fun of(score: Double) = entries.first { tenth(score).toDouble() >= it.from } }
}

private fun tenth(score: Double) = String.format(Locale.US, "%.1f", score)

/**
 * The score of each episode of one season, by its number. TMDB counts first, then what the add-on says.
 * The number alone proves nothing, because TMDB counts some seasons, mostly of anime, in another way. An episode with the same
 * name or day is the same one. The others follow only when the whole season fits and nothing speaks against them.
 */
internal fun episodeScores(here: List<EpisodeItem>, tmdb: Map<Int, EpisodeStill>?): Map<Int, Double> {
    val own = here.filter { it.score > 0 }.associate { it.episode to it.score }
    if (tmdb.isNullOrEmpty()) return own
    val episodes = here.distinctBy { it.episode }
    val fits = episodes.count { it.episode in tmdb } * 4 >= episodes.size * 3
    val names = tmdb.values.mapNotNull { still -> realName(still.name)?.let { it to still } }.groupBy({ it.first }, { it.second })
    fun match(episode: EpisodeItem): EpisodeStill? {
        val name = realName(episode.title)
        val still = tmdb[episode.episode]
        if (still != null) {
            val days = daysApart(episode.releaseDay, still.day)
            if (days != null && days <= 1 || name != null && name == realName(still.name)) return still
            if (fits && (days == null || days <= 7)) return still
        }
        // Counted in another way: only a name that no other episode has can tell which one it is.
        return name?.let { names[it]?.singleOrNull() }
    }
    return own + episodes.mapNotNull { episode -> match(episode)?.score?.takeIf { it > 0 }?.let { episode.episode to it } }
}

/** Null for "Episode 5" and the like, which every season has. */
private fun realName(title: String): String? = foldedName(title).takeIf { it.isNotEmpty() && !Regex("""(?:(?:episode|ep|e|chapter|part)\s*)?\d*""").matches(it) }

private fun daysApart(one: String?, other: String): Long? = runCatching {
    kotlin.math.abs(java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.parse(one!!), java.time.LocalDate.parse(other)))
}.getOrNull()

/** The map of a series: one season at a time, the same one as in the list of episodes. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RatingMap(seasons: List<Int>, season: Int, episodes: List<EpisodeItem>, scores: Map<Int, Double>, modifier: Modifier = Modifier, onSeason: (Int) -> Unit) {
    var isOpen by rememberSaveable { mutableStateOf(false) }
    var tapped by rememberSaveable(season) { mutableIntStateOf(NONE) }
    var choosing by remember { mutableStateOf(false) }
    val soft = Color.White.copy(alpha = 0.72f)
    val shown = episodes.distinctBy { it.episode }
    Column(modifier.fillMaxWidth().pictureCard(RoundedCornerShape(22.dp), fades = true).animateContentSize()) {
        Row(
            Modifier.fillMaxWidth().clickable { isOpen = !isOpen }.semantics { stateDescription = Lang.t(if (isOpen) "Open" else "Closed") }.padding(horizontal = 16.dp, vertical = 14.dp),
            Arrangement.SpaceBetween, Alignment.CenterVertically,
        ) {
            Text("Rating map", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Icon(if (isOpen) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown, null, tint = soft)
        }
        if (!isOpen) return@Column
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp), Arrangement.spacedBy(14.dp)) {
            // The average goes below when both have no room in one line.
            FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Arrangement.spacedBy(8.dp)) {
                Box(Modifier.align(Alignment.CenterVertically)) {
                    Row(
                        Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.12f)).clickable { choosing = true }.padding(start = 14.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(seasonName(season), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        Icon(Icons.Rounded.KeyboardArrowDown, null, Modifier.size(20.dp), tint = soft)
                    }
                    GlassMenu(choosing, { choosing = false }, seasons, season, ::seasonName, onSeason)
                }
                if (scores.isNotEmpty()) Row(Modifier.align(Alignment.CenterVertically), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Star, null, Modifier.size(16.dp), tint = Color(0xFFF5C518))
                    Text(
                        tenth(scores.values.average()) + " · " + if (scores.size == 1) "1 episode rated" else "${scores.size} episodes rated",
                        color = soft, fontSize = PovaTextSize.small, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (scores.isEmpty()) {
                Text("No scores yet for this season.", color = soft, fontSize = PovaTextSize.small)
                return@Column
            }
            // Bigger letters get bigger boxes, so there are fewer in a line.
            val least = 44.dp * LocalDensity.current.fontScale.coerceIn(1f, 2f)
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val inLine = ((maxWidth + GAP) / (least + GAP)).toInt().coerceAtLeast(1)
                // A season of a hundred episodes scrolls inside the card.
                Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
                    shown.chunked(inLine).forEach { line ->
                        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(GAP)) {
                            line.forEach { one -> ScoreBox(one.episode, scores[one.episode], one.episode == tapped, Modifier.weight(1f)) { tapped = if (tapped == one.episode) NONE else one.episode } }
                            repeat(inLine - line.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Arrangement.spacedBy(6.dp)) {
                Shade.entries.forEach { shade ->
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Dot(shade)
                        Text(shade.label, color = soft, fontSize = 11.sp, maxLines = 1)
                    }
                }
            }
            val chosen = shown.firstOrNull { it.episode == tapped }
            if (chosen == null) Text("Tap an episode to see its name.", color = Color.White.copy(alpha = 0.60f), fontSize = PovaTextSize.small)
            else Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.08f)).padding(horizontal = 12.dp, vertical = 9.dp)) {
                NameText("E${chosen.episode} · ${chosen.title}", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(scores[chosen.episode]?.let { "${tenth(it)} out of 10" } ?: "No score yet", color = soft, fontSize = PovaTextSize.small)
            }
            // One score, or the same for all, has no best.
            val best = scores.maxBy { it.value }
            val lowest = scores.minBy { it.value }
            if (tenth(best.value) != tenth(lowest.value)) FlowRow(horizontalArrangement = Arrangement.spacedBy(GAP), verticalArrangement = Arrangement.spacedBy(GAP)) {
                listOf("Best" to best, "Lowest" to lowest).forEach { (word, one) ->
                    val shade = Shade.of(one.value)
                    Row(
                        Modifier.clip(RoundedCornerShape(9.dp)).background(shade.fill.copy(alpha = 0.24f)).clickable { tapped = one.key }.padding(horizontal = 11.dp, vertical = 7.dp),
                        Arrangement.spacedBy(7.dp), Alignment.CenterVertically,
                    ) {
                        Dot(shade)
                        NameText("${Lang.t(word)} E${one.key} · ${tenth(one.value)}", color = Color.White, fontSize = PovaTextSize.small, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun Dot(shade: Shade) = Box(Modifier.size(11.dp).clip(RoundedCornerShape(3.dp)).background(shade.fill))

/** Grey with a dash while nobody has voted. */
@Composable
private fun ScoreBox(number: Int, score: Double?, isChosen: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shade = score?.let(Shade::of)
    val shape = RoundedCornerShape(8.dp)
    Column(modifier.clip(shape).clickable(onClick = onClick), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
        Box(
            Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(shape).background(shade?.fill ?: Color.White.copy(alpha = 0.12f)).then(if (isChosen) Modifier.border(2.dp, Color.White, shape) else Modifier),
            Alignment.Center,
        ) { NameText(score?.let(::tenth) ?: "—", color = shade?.ink ?: Color.White.copy(alpha = 0.72f), fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
        NameText("E$number", color = Color.White.copy(alpha = if (isChosen) 1f else 0.72f), fontSize = 11.sp, maxLines = 1)
    }
}

private const val NONE = -1
private val GAP = 8.dp
