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
    var currentTab by mutableStateOf(MainTab.HOME)
    var librarySubTab by mutableStateOf("Saved")
    // Preserved scroll & search filter states across tab switches and Details navigation
    val homeListState = androidx.compose.foundation.lazy.LazyListState()
    val searchGridState = androidx.compose.foundation.lazy.grid.LazyGridState()
    var homeScrollToTopTick by mutableIntStateOf(0)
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
    /** What happens once the PIN was entered. */
    var pinAction by mutableStateOf<(() -> Unit)?>(null)
    var choosingPin by mutableStateOf(false)
    var cwPopupItem by mutableStateOf<CatalogItem?>(null)
    var posterPopupItem by mutableStateOf<CatalogItem?>(null)
}
