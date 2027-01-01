package com.pova.ui.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.pova.ui.data.CatalogItem
import com.pova.ui.data.CatalogRow
import kotlinx.coroutines.launch

/** Where the user is: tab, open sheet, popup. */
class ShellViewModel() : ViewModel() {
    // Global Navigation & Overlays (Crown launch splash plays once on cold start)
    var showSplash by mutableStateOf(true)
    var showAuth by mutableStateOf(false)
    var showWhoWatching by mutableStateOf(false)
    /** At the start the last one goes in by itself after a while; somebody who asked for the others chooses. */
    var whoOpensItself by mutableStateOf(true)
    var currentTab by mutableStateOf(MainTab.HOME)
    var librarySubTab by mutableStateOf("Saved")
    // Preserved scroll & search filter states across tab switches and Details navigation
    val homeListState = androidx.compose.foundation.lazy.LazyListState()
    val searchGridState = androidx.compose.foundation.lazy.grid.LazyGridState()
    var homeScrollToTopTick by mutableIntStateOf(0)
    var liveScrollToTopTick by mutableIntStateOf(0)
    var settingsSubRoute by mutableStateOf<String?>(null)
    var categoryRow by mutableStateOf<CatalogRow?>(null)
    val posterFlight = com.pova.ui.components.PosterFlight()
    var isDockVisible by mutableStateOf(true)
    var showQuickProfile by mutableStateOf(false)
    var showAddProfile by mutableStateOf(false)
    /** Pages of actors on top of each other; empty when none is open. */
    val actors = mutableStateListOf<ActorVisit>()
    /** The title being put on own lists. */
    var listsFor by mutableStateOf<CatalogItem?>(null)
    /** The PIN that is asked for now. */
    var pinAsked by mutableStateOf<PinAsked?>(null)
    /** TMDB was just switched on, and pova asks whether to start again with it. */
    var asksRestart by mutableStateOf(false)
    /** Choosing the PIN for grown-ups. */
    var choosingPin by mutableStateOf(false)
    /** Choosing the PIN of one person. */
    var choosingPinOf by mutableStateOf<UserProfile?>(null)
    var cwPopupItem by mutableStateOf<CatalogItem?>(null)
    var episodePopup by mutableStateOf<EpisodePopup?>(null)
    /** The title of [posterPopupItem] when it was a recommendation. */
    var heldPick by mutableStateOf<CatalogItem?>(null)
        private set
    private var popup by mutableStateOf<CatalogItem?>(null)
    var posterPopupItem: CatalogItem?
        get() = popup
        set(value) { popup = value; heldPick = null }
    fun holdPick(item: CatalogItem) { popup = item; heldPick = item }
}

/** One episode that was pressed long, with the whole show around it. */
class EpisodePopup(val item: CatalogItem, val episode: com.pova.ui.data.EpisodeItem, val all: List<com.pova.ui.data.EpisodeItem>, val picture: String?)

/** The PIN of [person], or the one for grown-ups, and what happens once it was right. */
class PinAsked(val person: UserProfile?, val then: () -> Unit)
