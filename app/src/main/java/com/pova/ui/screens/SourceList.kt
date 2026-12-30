package com.pova.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.sp
import com.pova.ui.components.MainButton
import com.pova.ui.components.OptPill
import com.pova.ui.components.RealPosterImage
import com.pova.ui.components.SerifName
import com.pova.ui.components.cardRim
import com.pova.ui.components.listSlice
import com.pova.ui.components.meltDown
import com.pova.ui.components.pictureCard
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import com.pova.ui.components.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import com.pova.ui.components.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pova.ui.components.SegmentTrack
import com.pova.ui.data.FactKind
import com.pova.ui.data.SourceFacts
import com.pova.ui.data.SourceQuality
import com.pova.ui.data.StreamSource
import com.pova.ui.data.sourceFacts
import com.pova.ui.data.rank
import com.pova.ui.model.PovaAppState
import com.pova.ui.theme.LocalPovaColors
import com.pova.ui.theme.PovaShape
import com.pova.ui.theme.PovaSpace
import com.pova.ui.components.GlassMenu
import com.pova.ui.components.accentFill
import com.pova.ui.components.pane
import com.pova.ui.theme.PovaTextSize
import kotlinx.coroutines.delay

private enum class SourceOrder(val label: String) { QUALITY("Best first"), LARGEST("Largest first"), SEEDS("Most shared") }

private class Listed(val source: StreamSource, val facts: SourceFacts, val key: String)

/**
 * The add-ons put their best answer first, so that one lies on top with the picture; the rest follow in one glass list.
 * In the player it is one compact list. Holding a row shows the name of its file.
 */
@Composable
internal fun SourceList(
    state: PovaAppState,
    accent: Color,
    inPlayer: Boolean,
    modifier: Modifier,
    onQueued: (() -> Unit)? = null,
    searching: Boolean = false,
    choose: (StreamSource) -> Unit,
) {
    val video = state.streamTargetVideoId
    var query by remember(video, searching) { mutableStateOf("") }
    var quality by remember(video) { mutableStateOf<SourceQuality?>(null) }
    var addon by remember(video) { mutableStateOf<String?>(null) }
    var order by remember { mutableStateOf(SourceOrder.QUALITY) }

    val results = state.streamResults.toList()
    // Better sources can arrive while somebody scrolls. By their keys the rows on screen stay where they are.
    val rules = state.settings.streamRules
    val context = LocalContext.current
    val display = androidx.compose.ui.platform.LocalView.current.display
    val manager = remember(context) { context.getSystemService(ConnectivityManager::class.java) }
    var device by remember(video, display, manager) {
        mutableStateOf(com.pova.ui.data.StreamDevice.from(manager, display))
    }
    DisposableEffect(video, display, manager, rules.enabled) {
        val callback = SourceNetworkCallback { mobile -> device = device.copy(mobile = mobile) }
        val registered = rules.enabled && manager != null && runCatching {
            manager.registerDefaultNetworkCallback(callback)
        }.isSuccess
        onDispose {
            if (registered) runCatching { manager?.unregisterNetworkCallback(callback) }
        }
    }
    var reveal by remember(video) { mutableStateOf(false) }
    val listed = remember(results) {
        val met = mutableMapOf<String, Int>()
        results.map { source ->
            val name = "${source.addonName}|${source.url}"
            Listed(source, sourceFacts(source), name + "|" + met.merge(name, 1, Int::plus))
        }
    }
    val filtered = remember(listed, rules) {
        if (!rules.enabled || !rules.hideCam) listed else listed.filterNot {
            com.pova.ui.data.cameraCopy(it.source.name, it.source.title)
        }
    }
    val all = remember(filtered, listed, reveal, order, rules, device) {
        val rows = if (reveal) listed else filtered
        if (order != SourceOrder.QUALITY || !rules.enabled) rows
        else rows.map { it to rules.rank(it.facts, device) }.sortedBy { it.second }.map { it.first }
    }
    val qualities = remember(all) { SourceQuality.entries.filter { q -> all.any { it.facts.quality == q } } }
    val addons = remember(all) { all.map { it.source.addonName }.distinct() }
    val shown = all.filter { row ->
        val s = row.source
        (quality == null || row.facts.quality == quality) && (addon == null || s.addonName == addon) &&
            "${s.name} ${s.title} ${s.addonName}".contains(query.trim(), ignoreCase = true)
    }
    val failures = state.playback.failedSources
    val best = shown.firstOrNull { failures[it.source.url] == null }.takeIf { !inPlayer && (!rules.enabled || order == SourceOrder.QUALITY) }
    val rest = shown.filterNot { it === best }.let { rows ->
        when (order) {
            SourceOrder.QUALITY -> if (inPlayer || rules.enabled) rows else rows.sortedBy { it.facts.quality }
            SourceOrder.LARGEST -> rows.sortedByDescending { it.facts.sizeMb }
            SourceOrder.SEEDS -> rows.sortedByDescending { it.facts.seeds }
        }
    }.sortedBy { failures[it.source.url] != null }
    val playing = if (inPlayer) state.activePlayer?.stream?.url else null

    LazyColumn(modifier, contentPadding = PaddingValues(top = PovaSpace.medium, bottom = PovaSpace.page)) {
        if (searching || inPlayer && all.size > 8) item("search") {
            Box(Modifier.padding(bottom = PovaSpace.medium)) { SearchField(query, accent) { query = it } }
        }
        if (state.isLoadingStreams) item("loading") {
            LinearProgressIndicator(Modifier.padding(bottom = PovaSpace.medium).fillMaxWidth().height(2.dp).clip(CircleShape), color = accent, trackColor = Color.White.copy(alpha = 0.12f))
        }
        if (filtered.size < listed.size) item("hidden") {
        TextButton(onClick = {
            reveal = !reveal
            quality = null
            addon = null
            query = ""
        }) { Text(if (reveal) "Hide CAM / TS" else "Show all sources · ${listed.size - filtered.size} hidden", color = accent) }
    }
    if (best != null) item("best") { TopPick(best, state, onQueued, choose) }
        if (all.size > 1) item("choices") {
            Row(
                Modifier.fillMaxWidth().padding(vertical = PovaSpace.medium).horizontalScroll(rememberScrollState()),
                Arrangement.spacedBy(PovaSpace.small), Alignment.CenterVertically,
            ) {
                if (qualities.size > 1) (listOf(null) + qualities).forEach { q -> OptPill(q?.label ?: "All", quality == q) { quality = q } }
                if (addons.size > 1) Choice(listOf(null) + addons, addon, { it ?: "All add-ons" }) { addon = it }
                if (!inPlayer) Choice(SourceOrder.entries, order, { it.label }) { order = it }
            }
        }
        itemsIndexed(rest, key = { _, row -> row.key }) { index, row ->
            SourceRow(row, inPlayer, playing != null && row.source.url == playing, state, Modifier.listSlice(index == 0, index == rest.lastIndex), onQueued, choose)
        }
        if (rest.isNotEmpty() && !inPlayer) item {
            Text(
                "Hold a source to see the name of its file.", Modifier.fillMaxWidth().padding(top = PovaSpace.medium), color = Color.White.copy(alpha = 0.50f),
                fontSize = PovaTextSize.label, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
        if (all.isNotEmpty() && shown.isEmpty()) item {
            Text("Nothing matches. Clear the search or choose All.", color = accent, fontSize = PovaTextSize.body)
        }
        state.streamError?.let { problem ->
            item {
                Column(Modifier.padding(top = PovaSpace.medium), Arrangement.spacedBy(PovaSpace.medium)) {
                    Text(problem, color = Color.LightGray, fontSize = PovaTextSize.body)
                    com.pova.ui.components.PovaButton("Retry", main = false) { state.retrySources(inPlayer) }
                }
            }
        }
    }
}

/** How many answers there are, and what is still on its way. */
internal fun sourceSummary(state: PovaAppState) = buildList {
    val count = state.streamResults.size
    add(if (count == 1) "1 source" else "$count sources")
    if (count > 1 && !state.isLoadingStreams) add("best one first")
    if (state.isLoadingStreams) add("asking ${state.pendingProviders} more")
    if (state.failedProviders > 0) add("${state.failedProviders} didn't answer")
}.joinToString(" · ")

private fun fileName(source: StreamSource) = listOf(source.name, source.title).flatMap { it.lines() }.map { it.trim() }
    .filter { it.isNotBlank() && !it.contains("http", ignoreCase = true) }.distinct().joinToString(" · ")

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TopPick(row: Listed, state: PovaAppState, onQueued: (() -> Unit)?, choose: (StreamSource) -> Unit) {
    val c = LocalPovaColors.current
    val facts = row.facts
    var open by remember(row.source) { mutableStateOf(false) }
    val shape = RoundedCornerShape(24.dp)
    Box(Modifier.fillMaxWidth().pictureCard(shape).combinedClickable(onLongClick = { open = !open }) { choose(row.source) }) {
        val picture = state.streamItem?.let { it.backgroundUrl?.ifBlank { null } ?: it.posterUrl }
        RealPosterImage(picture, "", Modifier.fillMaxWidth().height(150.dp).meltDown(0.30f))
        Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 74.dp, bottom = 18.dp), Arrangement.spacedBy(PovaSpace.hair)) {
            Text("Top pick", color = Color.White, fontSize = PovaTextSize.small, fontWeight = FontWeight.Bold)
            Row(Modifier, Arrangement.spacedBy(PovaSpace.small)) {
                val quality = facts.quality.label.takeIf { facts.quality != SourceQuality.UNKNOWN }
                SerifName(quality ?: facts.size ?: com.pova.ui.data.Lang.t("Direct link"), Modifier.alignByBaseline(), size = 32.sp)
                if (quality != null) facts.size?.let { SerifName(it, Modifier.alignByBaseline(), size = 19.sp) }
            }
            FactText(listOf(row.source.addonName, sharing(facts)).filter { it.isNotBlank() }.joinToString(" · "), 1)
            val failure = state.playback.failedSources[row.source.url]
            failure?.let { FactBadge(it, Color.White.copy(alpha = 0.60f)) }
            FactBadges(facts, Modifier.padding(top = PovaSpace.hair), ready = facts.cached && failure == null)
            if (open) FactText(fileName(row.source), 12)
            Row(Modifier.fillMaxWidth().padding(top = PovaSpace.small), Arrangement.spacedBy(PovaSpace.small), Alignment.CenterVertically) {
                MainButton("Play", Modifier.weight(1f)) { choose(row.source) }
                DownloadButton(row.source, state, 48, onQueued)
            }
        }
    }
}

/** Gold is the picture, blue the sound, purple the language, green what is ready now. A streaming service has a colour of its own. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun FactBadges(facts: SourceFacts, modifier: Modifier, ready: Boolean) {
    if (facts.badges.isEmpty() && !ready) return
    androidx.compose.foundation.layout.FlowRow(
        modifier, horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        val c = LocalPovaColors.current
        if (ready) FactBadge("Ready now", c.accent, filled = true)
        facts.badges.forEach { (kind, name) ->
            FactBadge(
                name,
                when (kind) {
                    FactKind.SERVICE -> serviceColour(name)
                    FactKind.RIP -> Color(0xFFD9DDDA)
                    FactKind.PICTURE -> Color(0xFFFFCE56)
                    FactKind.SOUND -> Color(0xFF4FA8FF)
                    FactKind.LANGUAGE -> Color(0xFFB57BFF)
                },
            )
        }
    }
}

/** One word on a tinted plate. */
@Composable
internal fun FactBadge(name: String, colour: Color, filled: Boolean = false, large: Boolean = false) = Text(
    name,
    Modifier.background(if (filled) colour else colour.copy(alpha = 0.20f), RoundedCornerShape(if (large) 9.dp else 7.dp))
        .padding(horizontal = if (large) 9.dp else 7.dp, vertical = if (large) 5.dp else 3.dp),
    color = if (filled) LocalPovaColors.current.onAccent else lerp(colour, Color.White, 0.45f),
    fontSize = if (large) PovaTextSize.small else 10.5.sp, lineHeight = if (large) 16.sp else 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
)

private fun sharing(facts: SourceFacts) = if (facts.seeds > 0) "${facts.seeds} sharing" else ""

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SourceRow(
    row: Listed, inPlayer: Boolean, current: Boolean, state: PovaAppState, modifier: Modifier, onQueued: (() -> Unit)?, choose: (StreamSource) -> Unit,
) {
    val c = LocalPovaColors.current
    val facts = row.facts
    var open by remember(row.source) { mutableStateOf(false) }
    Row(
        modifier
            .fillMaxWidth()
            .background(if (current) c.accent.copy(alpha = 0.20f) else Color.Transparent)
            .combinedClickable(onClickLabel = "Play", onLongClickLabel = "Show full name", onLongClick = { open = !open }) { choose(row.source) }
            .heightIn(min = 56.dp)
            .padding(horizontal = PovaSpace.medium, vertical = if (inPlayer) PovaSpace.small else PovaSpace.medium),
        Arrangement.spacedBy(PovaSpace.medium), Alignment.CenterVertically,
    ) {
        // Wide enough for "1080p", so the texts beside it stand in one line.
        com.pova.ui.components.SerifName(
            if (facts.quality == SourceQuality.UNKNOWN) com.pova.ui.data.Lang.t("Other") else facts.quality.label,
            Modifier.width(56.dp), size = 18.sp, color = c.accent,
        )
        Column(Modifier.weight(1f), Arrangement.spacedBy(PovaSpace.micro)) {
            Text(
                facts.size ?: "Direct link", color = Color.White, fontSize = PovaTextSize.strong, fontWeight = FontWeight.SemiBold, maxLines = 1,
            )
            FactText(listOf(row.source.addonName, sharing(facts)).filter { it.isNotBlank() }.joinToString(" · "), 1)
            val failure = state.playback.failedSources[row.source.url]
            failure?.let { FactBadge(it, Color.White.copy(alpha = 0.60f)) }
            FactBadges(facts, Modifier.padding(top = PovaSpace.hair), ready = facts.cached && failure == null)
            if (open) FactText(fileName(row.source), 12)
        }
        if (!inPlayer) DownloadButton(row.source, state, 38, onQueued)
        if (!inPlayer || current) Box(
            Modifier.size(38.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.13f)).border(1.dp, cardRim, CircleShape), Alignment.Center,
        ) {
            Icon(
                if (current) Icons.Rounded.Check else Icons.Rounded.PlayArrow, if (current) "Playing" else null,
                tint = Color.White, modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun FactText(text: String, lines: Int) = androidx.compose.material3.Text(
    text, color = Color.White.copy(alpha = 0.70f), fontSize = PovaTextSize.small, maxLines = lines, overflow = TextOverflow.Ellipsis,
)

@Composable
private fun DownloadButton(source: StreamSource, state: PovaAppState, size: Int, onQueued: (() -> Unit)?) {
    // Television has no end, so there is no file to keep.
    if (state.streamItem?.isLive == true) return
    val c = LocalPovaColors.current
    val context = LocalContext.current
    var queued by remember(source) { mutableStateOf(false) }
    LaunchedEffect(queued) {
        if (queued) {
            delay(2_600)
            queued = false
        }
    }
    Box(
        Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(if (queued) c.accent else Color.White.copy(alpha = 0.13f))
            .border(1.dp, cardRim, CircleShape)
            .clickable {
                if (enqueueVideo(context, state, source)) {
                    queued = true
                    onQueued?.invoke()
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (queued) Icons.Rounded.Check else Icons.Rounded.Download, if (queued) "Queued" else "Download",
            tint = if (queued) c.onAccent else Color.White.copy(alpha = 0.88f), modifier = Modifier.size(19.dp),
        )
    }
}

@Composable
private fun SearchField(query: String, accent: Color, onChange: (String) -> Unit) {
    BasicTextField(
        query, onChange, singleLine = true,
        modifier = Modifier.fillMaxWidth().pane(CircleShape)
            .padding(horizontal = PovaSpace.roomy, vertical = PovaSpace.snug),
        textStyle = TextStyle(color = Color.White, fontSize = PovaTextSize.strong),
        cursorBrush = SolidColor(accent),
        decorationBox = { field ->
            if (query.isEmpty()) Text("Search sources", color = Color.LightGray, fontSize = PovaTextSize.strong)
            field()
        },
    )
}

/** A pill that opens a menu: shows the choice, opens the others. */
@Composable
private fun <T> Choice(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.pane(CircleShape).clickable { open = true }.padding(start = PovaSpace.roomy, end = PovaSpace.snug, top = PovaSpace.small, bottom = PovaSpace.small),
            Arrangement.spacedBy(PovaSpace.hair), Alignment.CenterVertically,
        ) {
            Text(label(selected), color = Color.White.copy(alpha = 0.86f), fontSize = PovaTextSize.small, fontWeight = FontWeight.Medium, maxLines = 1)
            Icon(Icons.Rounded.ExpandMore, null, tint = Color.White.copy(alpha = 0.70f), modifier = Modifier.size(16.dp))
        }
        GlassMenu(open, { open = false }, options, selected, label, onSelect)
    }
}

// Default network callbacks are ordered. Ignore a late loss from the previous network.
internal class SourceNetworkCallback(private val changed: (Boolean) -> Unit) : ConnectivityManager.NetworkCallback() {
    private var active: Network? = null
    override fun onAvailable(network: Network) { active = network }
    override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
        if (network == active) changed(capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR))
    }
    override fun onLost(network: Network) {
        if (network == active) {
            active = null
            changed(false)
        }
    }
}
