@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.pova.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.pova.ui.components.GlassMenu
import com.pova.ui.components.GlassRow
import com.pova.ui.components.MainButton
import com.pova.ui.components.OptPill
import com.pova.ui.components.PovaButton
import com.pova.ui.data.TmdbFilters
import com.pova.ui.model.PovaAppState
import com.pova.ui.theme.PovaSpace
import java.time.LocalDate
import java.util.Locale

private val languages = "en te hi ta ml kn bn mr pa gu ur ja ko zh fr de es it pt ru ar tr th id nl sv da fi no pl fa he vi ms".split(" ")
    .associateWith { Locale.forLanguageTag(it).getDisplayLanguage(Locale.ENGLISH) }
private val genres = linkedMapOf(
    28 to "Action", 12 to "Adventure", 16 to "Animation", 35 to "Comedy", 80 to "Crime",
    99 to "Documentary", 18 to "Drama", 10751 to "Family", 14 to "Fantasy", 36 to "History",
    27 to "Horror", 10762 to "Kids", 10402 to "Music", 9648 to "Mystery", 10763 to "News",
    10764 to "Reality", 10749 to "Romance", 878 to "Sci-Fi", 10766 to "Soap", 10767 to "Talk show",
    53 to "Thriller", 10752 to "War", 37 to "Western",
)

@Composable
private fun <T> MultiFilter(title: String, help: String, choices: Map<T, String>, chosen: Set<T>, change: (Set<T>) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        GlassRow(title, chosen.mapNotNull(choices::get).joinToString().ifBlank { "Any" }.let {
            if (expanded) "Done" else if (chosen.isEmpty()) help else it
        }, onClick = { expanded = !expanded })
        if (expanded) {
            SmallNote(help)
            FlowRow(Modifier.padding(PovaSpace.medium), horizontalArrangement = Arrangement.spacedBy(PovaSpace.small),
                verticalArrangement = Arrangement.spacedBy(PovaSpace.small)) {
                choices.forEach { (id, label) ->
                    OptPill(label, id in chosen) { change(if (id in chosen) chosen - id else chosen + id) }
                }
            }
        }
    }
}

@Composable
private fun <T> FilterValue(title: String, values: List<T>, current: T, label: (T) -> String, change: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        GlassRow(title, label(current), onClick = { open = true })
        GlassMenu(open, { open = false }, values, current, label) { change(it); open = false }
    }
}

@Composable
internal fun TmdbFiltersPage(state: PovaAppState) {
    var draft by remember { mutableStateOf(state.settings.tmdbFilters) }
    val years = remember { listOf(0) + (LocalDate.now().year + 5 downTo 1888) }
    fun year(n: Int) = if (n == 0) "Any year" else n.toString()
    Column(verticalArrangement = Arrangement.spacedBy(PovaSpace.medium)) {
        SmallNote("Only TMDB Hero choices and Popular on streaming use these filters. Daily Top 10 stays unchanged. Fewer titles may appear.")
        GlassGroup(
            { MultiFilter("Original language", "Choose the languages titles were made in.", languages, draft.languages) { draft = draft.copy(languages = it) } },
            { MultiFilter("Include genres", "Match at least one selected genre.", genres, draft.include) { draft = draft.copy(include = it, exclude = draft.exclude - it) } },
            { MultiFilter("Exclude genres", "Hide titles with any selected genre.", genres, draft.exclude) { draft = draft.copy(exclude = it, include = draft.include - it) } },
        )
        SmallNote("TMDB groups action with adventure and sci-fi with fantasy for series. Exclusions take priority.")
        GlassGroup(
            { FilterValue("Release year from", years.filter { draft.until == 0 || it <= draft.until }, draft.from, ::year) { draft = draft.copy(from = it) } },
            { FilterValue("Release year to", years.filter { it == 0 || it >= draft.from }, draft.until, ::year) { draft = draft.copy(until = it) } },
        )
        SmallNote("Use the film’s release year or the year a series first aired.")
        GlassGroup(
            { FilterValue("Minimum rating", (0..20).map { it / 2.0 }, draft.rating, { if (it == 0.0) "Any TMDB score" else "$it out of 10 or higher" }) { draft = draft.copy(rating = it) } },
            { FilterValue("Minimum votes", listOf(0, 10, 50, 100, 250, 500, 1000, 5000, 10000, 50000), draft.votes,
                { if (it == 0) "Any number of ratings" else "Rated by at least $it people" }) { draft = draft.copy(votes = it) } },
        )
        GlassGroup({ SwitchRow("Hide watched titles", "Hide titles Pova can match to this profile’s watch history.", draft.hideWatched) { draft = draft.copy(hideWatched = it) } })
        Row(horizontalArrangement = Arrangement.spacedBy(PovaSpace.medium)) {
            PovaButton("Reset", Modifier.weight(1f), main = false) { draft = TmdbFilters.none }
            MainButton("Apply filters", Modifier.weight(1.6f), icon = null) {
                state.settings.applyTmdbFilters(draft)
                state.settingsSubRoute = "tmdb"
            }
        }
    }
}
