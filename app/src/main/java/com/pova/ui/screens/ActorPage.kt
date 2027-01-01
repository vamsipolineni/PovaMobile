package com.pova.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import com.pova.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pova.ui.components.EmptyMessageCard
import com.pova.ui.components.PageTitle
import com.pova.ui.components.PovaInfinityLoader
import com.pova.ui.components.RealPosterImage
import com.pova.ui.data.AddonRepository
import com.pova.ui.data.CastMember
import com.pova.ui.data.People
import com.pova.ui.data.PersonPage
import com.pova.ui.data.mergeTitles
import com.pova.ui.model.PovaAppState
import com.pova.ui.theme.LocalPovaColors
import com.pova.ui.theme.PovaSpace
import com.pova.ui.theme.PovaTextSize
import com.pova.ui.theme.isWide
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

/** Pages already looked up, so going back and forth is instant. */
private val pages = mutableStateMapOf<String, PersonPage>()
/** Somebody did not answer about these, so they are looked up again. */
private val unfinished = mutableStateMapOf<String, Boolean>()

private suspend fun PovaAppState.lookUp(member: CastMember): PersonPage {
    val token = if (tmdbMasterEnabled) storage.getString("daily_token", "") else ""
    var silent = token.isNotBlank()
    val found = if (token.isBlank()) null else try {
        withTimeoutOrNull(30_000L) { People(token).find(member.name).also { silent = false } }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }
    unfinished.remove(member.name)
    if (found != null && found.titles.isNotEmpty()) return found
    // Without TMDB: many add-ons also find titles by the name of an actor.
    val titles = coroutineScope {
        installedAddons.filter { it.canSearchCatalogs }.flatMap { addon -> addon.catalogs.filter { it.supportsSearch }.map { addon to it } }.map { (addon, catalog) ->
            async {
                try {
                    withTimeoutOrNull(9_000L) { AddonRepository.fetchCatalog(addon, catalog, searchQuery = member.name) } ?: emptyList<com.pova.ui.data.CatalogItem>().also { silent = true }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    silent = true
                    emptyList()
                }
            }
        }.awaitAll().flatten()
    }
    if (silent) unfinished[member.name] = true
    return PersonPage(member.name, found?.photoUrl ?: member.photoUrl, found?.about.orEmpty(), mergeTitles(titles).distinctBy { it.type to it.id }.take(40))
}

/** Someone from the cast: who they are and what else to watch them in. */
@Composable
internal fun ActorScreen(state: PovaAppState, member: CastMember) {
    val c = LocalPovaColors.current
    val page = pages[member.name]
    var expanded by remember(member.name) { mutableStateOf(false) }
    LaunchedEffect(member.name, state.isOffline) {
        for (pause in listOf(0L, 4_000L, 20_000L)) {
            if (state.isOffline || member.name in pages && member.name !in unfinished) break
            kotlinx.coroutines.delay(pause)
            val before = pages[member.name]
            val now = state.lookUp(member)
            if (before == null || now.titles.size >= before.titles.size) pages[member.name] = now
        }
    }
    val titles = page?.titles.orEmpty().filter(state::mayWatch)
    LazyVerticalGrid(
        columns = if (isWide) GridCells.Adaptive(138.dp) else GridCells.Fixed(3),
        modifier = Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = PovaSpace.page),
        horizontalArrangement = Arrangement.spacedBy(PovaSpace.snug), verticalArrangement = Arrangement.spacedBy(PovaSpace.roomy),
        contentPadding = PaddingValues(top = PovaSpace.small, bottom = PovaSpace.dock),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(PovaSpace.medium)) {
                PageTitle(member.name, onBack = { state.closeActor() })
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(PovaSpace.roomy), Alignment.CenterVertically) {
                    Box(Modifier.size(92.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f)), Alignment.Center) {
                        val photo = page?.photoUrl ?: member.photoUrl
                        if (!photo.isNullOrBlank()) RealPosterImage(photo, member.name, Modifier.fillMaxSize())
                        else Text(member.name.take(1).uppercase(), color = c.accent, fontSize = PovaTextSize.heading, fontWeight = FontWeight.Bold)
                    }
                    Column(Modifier.weight(1f), Arrangement.spacedBy(PovaSpace.hair)) {
                        if (member.role.isNotBlank()) Text("Here as ${member.role}", color = c.accent, fontSize = PovaTextSize.body, fontWeight = FontWeight.SemiBold)
                        val about = page?.about.orEmpty()
                        if (about.isNotBlank()) Text(
                            about, Modifier.clip(com.pova.ui.theme.PovaShape.small).clickable { expanded = !expanded }, color = Color.White.copy(alpha = 0.78f),
                            fontSize = PovaTextSize.body, lineHeight = PovaTextSize.heading, maxLines = if (expanded) 30 else 4, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (titles.isNotEmpty()) Text("More with ${member.name}", color = Color.White, fontSize = PovaTextSize.large, fontWeight = FontWeight.Bold)
            }
        }
        items(titles, key = { "${it.type}:${it.id}" }) { item ->
            PosterTile(state, item)
        }
        if (titles.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
            Box(Modifier.fillMaxWidth().padding(vertical = PovaSpace.large), Alignment.Center) {
                when {
                    page == null && !state.isOffline -> PovaInfinityLoader()
                    state.isOffline -> EmptyMessageCard("No Internet Connection", "Other titles appear when you are online again.", "!")
                    member.name in unfinished -> EmptyMessageCard("No other titles found", "Your add-ons did not answer. Check your connection.", "!")
                    else -> EmptyMessageCard("No other titles found", "A TMDB token in Settings → Add-ons lets pova look up everything an actor is in.", "")
                }
            }
        }
    }
}
