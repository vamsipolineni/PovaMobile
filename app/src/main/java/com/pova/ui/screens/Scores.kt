package com.pova.ui.screens

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text as NameText
import com.pova.ui.model.PovaAppState
import com.pova.ui.R
import com.pova.ui.data.Lang
import com.pova.ui.data.MdbListRatings
import com.pova.ui.theme.isWide

/** A website with scores. [wide] and [tall] make logos of different shapes look equally big. */
internal enum class ScoreSite(val label: String, @DrawableRes val logo: Int, val wide: Int, val tall: Int, val tint: Color) {
    IMDB("IMDb", R.drawable.score_imdb, 34, 17, Color(0xFFF5C518)),
    TOMATOES("Rotten Tomatoes", R.drawable.score_tomato, 20, 20, Color(0xFFFF5A3C)),
    POPCORN("Popcorn", R.drawable.score_popcorn, 20, 20, Color(0xFFFFC94D)),
    METACRITIC("Metacritic", R.drawable.score_metacritic, 19, 19, Color(0xFFFFCC33)),
    LETTERBOXD("Letterboxd", R.drawable.score_letterboxd, 35, 13, Color(0xFF00E054)),
    TMDB("TMDb", R.drawable.tmdb_logo, 35, 15, Color(0xFF3CBEC9)),
    TRAKT("Trakt", R.drawable.score_trakt, 19, 19, Color(0xFFC77DE8)),
    AVERAGE("Average", R.drawable.score_mdblist, 19, 19, Color(0xFF7DB2EE)),
}

/** The scores that came and that Settings does not hide, in the order of the page. */
internal fun scoresToShow(ratings: MdbListRatings, state: PovaAppState): List<Pair<ScoreSite, String>> = listOf(
    Triple(ScoreSite.IMDB, ratings.imdb, state.mdblistImdbEnabled),
    Triple(ScoreSite.TOMATOES, ratings.tomatoes, state.mdblistRtEnabled),
    Triple(ScoreSite.POPCORN, ratings.popcorn, state.mdblistPopcornEnabled),
    Triple(ScoreSite.METACRITIC, ratings.metacritic, state.mdblistMetacriticEnabled),
    Triple(ScoreSite.LETTERBOXD, ratings.letterboxd, state.mdblistLetterboxdEnabled),
    Triple(ScoreSite.TMDB, ratings.tmdb, state.mdblistTmdbEnabled),
    Triple(ScoreSite.TRAKT, ratings.trakt, state.mdblistTraktEnabled),
    Triple(ScoreSite.AVERAGE, ratings.avgScore, state.mdblistAvgEnabled),
).mapNotNull { (site, score, isOn) -> score?.takeIf { isOn && it.isNotBlank() }?.let { site to it } }

/** The logo of each website with its score beside it. [online] is the month a film came to the shops of the internet, which has no logo and stands in a frame. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ScoreLogos(scores: List<Pair<ScoreSite, String>>, online: String?, modifier: Modifier = Modifier) = FlowRow(
    modifier, Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally), Arrangement.spacedBy(12.dp),
    // Two even lines on a phone, one on a tablet.
    maxItemsInEachRow = if (isWide) Int.MAX_VALUE else 4,
) {
    @Composable fun one(content: @Composable () -> Unit) =
        Row(Modifier.align(Alignment.CenterVertically).heightIn(min = 22.dp).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { content() }
    scores.forEach { (site, score) ->
        one {
            Image(painterResource(site.logo), Lang.t(site.label), Modifier.size(site.wide.dp, site.tall.dp))
            NameText(score, color = site.tint, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
    if (!online.isNullOrBlank()) HighlightFrames(listOf(listOf("Digital", online)), Modifier.align(Alignment.CenterVertically))
}
