package com.pova.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalFocusManager
import com.pova.ui.components.LocalIsTv
import com.pova.ui.model.PovaAppState
import com.pova.ui.theme.LocalPovaColors
import com.pova.ui.theme.PovaMotion
import kotlinx.coroutines.delay

private const val HOME = "tab:HOME"
private val KEPT = setOf(HOME, "tab:SEARCH", "tab:LIBRARY")

private fun isPage(key: String) = key.startsWith("details:") || key.startsWith("category:") || key.startsWith("actor:") || key == "movienight"

/** The page shown for [screenKey], and the way from one page to the next. */
@Composable
internal fun Stage(state: PovaAppState, screenKey: String, modifier: Modifier = Modifier) {
    val light = LocalPovaColors.current.light
    // Rows are where they were when you come back to a tab.
    val pages = rememberSaveableStateHolder()
    // A television moves its focus from page to page, so there only the page shown may exist.
    val keeps = !LocalIsTv.current
    // The tab under an open page stays. Building Home again on the way back takes longer than a frame, which is seen as a jerk.
    val kept = remember { mutableStateListOf<String>() }
    val mayStay = keeps && !state.showWhoWatching && !state.showAuth
    val now = if (mayStay && screenKey in KEPT) screenKey else null
    if (now != null && now !in kept) kept += now
    if (!mayStay && kept.isNotEmpty()) kept.clear()
    LaunchedEffect(screenKey) { state.catalog.homeHidden = screenKey != HOME }
    Box(modifier) {
        kept.forEach { tab ->
            key(tab) {
                KeptPage(state, tab == now, screenKey, light, gone = { if (tab != HOME && tab != "tab:" + state.currentTab.name) kept -= tab }) {
                    pages.SaveableStateProvider(tab) { TabPage(state, tab) }
                }
            }
        }
        AnimatedContent(
            targetState = screenKey,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                fun grows(key: String) = key.startsWith("details:") && state.posterFlight.carries(key.removePrefix("details:"))
                when {
                    light -> PovaMotion.plain()
                    grows(targetState) || (grows(initialState) && state.posterFlight.pageAtTop) -> PovaMotion.behindPoster()
                    isPage(targetState) -> PovaMotion.open()
                    isPage(initialState) -> PovaMotion.close()
                    else -> PovaMotion.switchTab()
                }
            },
            label = "pova_screen_transition",
        ) { key ->
            if (keeps && key in KEPT) Box(Modifier.fillMaxSize())
            else pages.SaveableStateProvider(key) {
                when {
                    key.startsWith("details:") && state.selectedDetails != null -> ContentDetailsScreen(state.selectedDetails!!, state)
                    key.startsWith("actor:") && state.shell.actors.isNotEmpty() -> ActorScreen(state, state.shell.actors.last().member)
                    key == "movienight" -> MovieNightScreen(state)
                    key.startsWith("category:") && state.categoryRow != null -> CategoryGridScreen(state.categoryRow!!, state)
                    else -> TabPage(state, key)
                }
            }
            DisposableEffect(key) {
                onDispose { if (key.startsWith("details:")) pages.removeState(key) }
            }
        }
    }
}

@Composable
private fun TabPage(state: PovaAppState, key: String) = when {
    key == HOME && !state.showWhoWatching && !state.showAuth -> HomeScreen(state)
    key == "tab:SEARCH" -> SearchScreen(state)
    key == "tab:LIVE" -> LiveScreen(state)
    key == "tab:LIBRARY" -> LibraryScreen(state)
    key == "tab:SETTINGS" -> SettingsScreen(state)
    else -> Unit
}

/** A page that stays ready while another one covers it. Covered, it is not placed: nothing of it is drawn and it cannot be touched. */
@Composable
private fun KeptPage(state: PovaAppState, shown: Boolean, screenKey: String, light: Boolean, gone: () -> Unit, content: @Composable () -> Unit) {
    val presence = remember { Animatable(0f) }
    val away = remember { mutableFloatStateOf(0.95f) }
    val visible by remember { derivedStateOf { presence.value > 0f } }
    val focus = LocalFocusManager.current
    LaunchedEffect(shown) {
        val underPage = state.selectedDetails != null || isPage(screenKey) || away.floatValue == 1.06f || away.floatValue == 1f
        away.floatValue = when {
            light || (state.posterFlight.origin != null && (!shown || state.posterFlight.pageAtTop)) -> 1f
            underPage -> 1.06f
            else -> if (shown) 0.95f else 1.04f
        }
        if (shown) presence.animateTo(1f, tween(if (light) 130 else 280, easing = PovaMotion.ease))
        else {
            // Otherwise the keyboard of the search field stays open over the next page.
            focus.clearFocus()
            presence.animateTo(0f, tween(if (light) 90 else 200, easing = PovaMotion.ease))
            if (screenKey.startsWith("tab:")) { away.floatValue = 0.95f; gone() }
        }
    }
    // An open film colours the theme. The page below keeps its own colours, or it would be made anew twice for nobody.
    val colours = LocalPovaColors.current
    val own = remember { arrayOf(colours) }
    val covered = state.selectedDetails != null
    var settled by remember { mutableStateOf(true) }
    LaunchedEffect(covered) { if (covered) settled = false else if (!settled) { delay(900); settled = true } }
    if (!covered && settled) own[0] = colours
    CompositionLocalProvider(LocalPovaColors provides own[0]) {
        Box(
            Modifier.fillMaxSize().layout { measurable, constraints ->
                val page = measurable.measure(constraints)
                layout(page.width, page.height) {
                    if (visible || shown) page.placeWithLayer(0, 0) {
                        val at = presence.value
                        alpha = at
                        val size = away.floatValue + (1f - away.floatValue) * at
                        scaleX = size; scaleY = size
                    }
                }
            },
        ) { content() }
    }
}
