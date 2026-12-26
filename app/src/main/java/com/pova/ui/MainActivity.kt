package com.pova.ui

import com.pova.ui.components.fieldColors
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Info
import com.pova.ui.components.PopupAction
import com.pova.ui.theme.PovaShape
import com.pova.ui.theme.PovaSpace
import com.pova.ui.theme.PovaTextSize
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.ManageAccounts
import androidx.compose.material.icons.rounded.ViewAgenda
import com.pova.ui.components.Icon
import androidx.compose.material3.OutlinedTextField
import com.pova.ui.components.Text
import androidx.compose.material3.Text as NameText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pova.ui.components.behindGlass
import com.pova.ui.components.glass
import com.pova.ui.components.facts
import com.pova.ui.components.score
import com.pova.ui.components.accentFill
import com.pova.ui.components.pageBackdrop
import com.pova.ui.components.pane
import com.pova.ui.components.rememberGlassBackdrop
import com.pova.ui.data.isShow
import com.pova.ui.components.LongPressPopupContainer
import com.pova.ui.components.PovaBottomBar
import com.pova.ui.components.PovaCrownLaunchOverlay
import com.pova.ui.components.RealPosterImage
import com.pova.ui.data.AppUpdater
import com.pova.ui.data.PovaStorage
import com.pova.ui.model.MainTab
import com.pova.ui.model.PovaAppState
import com.pova.ui.model.UserProfile
import com.pova.ui.screens.AccountScreen
import com.pova.ui.screens.CategoryGridScreen
import com.pova.ui.screens.ContentDetailsScreen
import com.pova.ui.screens.HomeScreen
import com.pova.ui.screens.LibraryScreen
import com.pova.ui.screens.SearchScreen
import com.pova.ui.screens.SettingsScreen
import com.pova.ui.screens.WhoIsWatchingScreen
import com.pova.ui.theme.LocalPovaColors
import com.pova.ui.theme.PovaTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRequester
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    /** Where a widget, shortcut or notification wants to go, until the app gets there. */
    private var link by mutableStateOf<AppLink?>(null)

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        link = AppLink.from(intent) ?: link
    }

    override fun onPause() {
        super.onPause()
        if (!BuildConfig.IS_TV) PovaApp.scope.launch { com.pova.ui.work.refreshHomeScreenLinks(applicationContext) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // After a rotation or restore the link was already followed.
        if (savedInstanceState == null) link = AppLink.from(intent)
        // Always crisp white/light icons on dark theme status & navigation bars
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        setContent {
            // The launch animation covers the time it takes to read the library.
            val storage by androidx.compose.runtime.produceState<PovaStorage?>(null) { value = PovaApp.ready().storage }
            var launching by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(true) }
            val loaded = storage
            if (launching || loaded == null) {
                PovaCrownLaunchOverlay { launching = false }
                return@setContent
            }
            val state = com.pova.ui.model.rememberPovaAppState(loaded)
            val reveal = remember { androidx.compose.animation.core.Animatable(0f) }
            LaunchedEffect(state) {
                if (state.showSplash) {
                    state.isOffline = !PovaStorage.isNetworkAvailable(applicationContext)
                    state.showAuth = state.account.shouldAsk && !state.isOffline
                    if (!state.showAuth) state.askWhoIsWatching()
                }
                reveal.animateTo(1f, androidx.compose.animation.core.tween(230))
                if (!state.showSplash) return@LaunchedEffect
                // Home starts on its loading shapes rather than flashing "nothing here".
                state.isLoadingHome = state.hasEnabledAddons
                state.showSplash = false
                androidx.compose.runtime.snapshotFlow { !state.showAuth && !state.showWhoWatching }.first { it }
                // Offline this still puts the saved rows on Home.
                if (state.hasEnabledAddons) state.refreshHomeCatalogs()
                if (!state.isOffline) {
                    state.account.syncQuietly()
                    state.checkForUpdates(AppUpdater.getCurrentVersion(applicationContext), manual = false)
                }
            }
            FollowNetwork(state)
            // Every profile has its own accounts. Home goes first.
            LaunchedEffect(state, state.activeProfile.id) {
                androidx.compose.runtime.snapshotFlow { !state.showSplash && !state.showAuth && !state.showWhoWatching }.first { it }
                kotlinx.coroutines.delay(5_000)
                if (!state.isOffline) state.sync.syncIfDue()
            }
            androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_STOP) { PovaApp.scope.launch(kotlinx.coroutines.Dispatchers.Main) { state.account.quietly() } }
            FeelTaps(state)
            AskAfterSavingASeries(state)
            LaunchedEffect(state, link) {
                val target = link ?: return@LaunchedEffect
                androidx.compose.runtime.snapshotFlow { !state.showSplash && !state.showAuth && !state.showWhoWatching }.first { it }
                link = null
                state.follow(target)
            }
            val artwork = if (state.look == com.pova.ui.theme.PovaLook.ARTWORK) com.pova.ui.screens.contentAccent(state) else null
            val seed = artwork?.settled ?: state.accentColor
            val isTv = remember { com.pova.ui.components.isTelevision(applicationContext) }
            val christmas = com.pova.ui.components.Christmas(com.pova.ui.components.Christmas.isHere(java.time.LocalDate.now()), state.christmas)
            PovaTheme(seed, state.look, state.glass, com.pova.ui.components.rememberLightEffects(state.effects), ahead = artwork?.now ?: seed) { com.pova.ui.components.TvSupport(isTv) { androidx.compose.runtime.CompositionLocalProvider(com.pova.ui.theme.LocalCardCorners provides state.cardCorners, com.pova.ui.components.LocalChristmas provides christmas) {
                Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black)) {
                    Box(Modifier.fillMaxSize().graphicsLayer { alpha = reveal.value }) { PovaRoot(state) }
                }
            } } }
        }
    }
}

/** Performs the light vibrations the app asks for. */
@Composable
private fun FeelTaps(state: PovaAppState) {
    val view = androidx.compose.ui.platform.LocalView.current
    LaunchedEffect(state, view) {
        state.session.taps.collect {
            if (state.haptics) view.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
        }
    }
}

/** New episode alerts need permission on Android 13; the moment a first series is saved is when it makes sense. */
@Composable
private fun AskAfterSavingASeries(state: PovaAppState) {
    val activity = androidx.activity.compose.LocalActivity.current
    LaunchedEffect(state) {
        var before = state.savedItems.size
        androidx.compose.runtime.snapshotFlow { state.savedItems.toList() }.collect { saved ->
            val savedASeries = saved.size > before && saved.first().isShow
            before = saved.size
            if (savedASeries && state.episodeAlerts && !state.storage.getBool("asked_for_alerts", false)) {
                state.storage.saveBool("asked_for_alerts", true)
                com.pova.ui.work.askToNotify(activity)
            }
        }
    }
}

private fun PovaAppState.follow(link: AppLink) {
    val known = { type: String, id: String -> (continueWatching + savedItems).firstOrNull { it.type == type && it.id == id } }
    when (link) {
        AppLink.Search -> { leavePages(); currentTab = MainTab.SEARCH }
        AppLink.Downloads -> { leavePages(); currentTab = MainTab.LIBRARY; librarySubTab = "Downloads" }
        is AppLink.Open -> known(link.type, link.id)?.let { leavePages(); currentTab = MainTab.HOME; openDetails(it) }
            ?: run { toastMessage = "That title is no longer in your library" }
        is AppLink.Resume -> known(link.type, link.id)?.let { item ->
            leavePages()
            currentTab = MainTab.HOME
            openDetails(item)
            val video = item.lastEpisodeId ?: item.id
            val label = item.lastEpisodeLabel ?: item.title
            toastMessage = "Resuming ${item.title}"
            playAutomatically(item, video, label) { openStreamPicker(item, video, label) }
        } ?: run { toastMessage = "That title is no longer in Continue Watching" }
    }
}

/** Keeps [PovaAppState.isOffline] true to the network, and reloads Home when a connection comes back. */
@Composable
private fun FollowNetwork(state: com.pova.ui.model.PovaAppState) {
    val context = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.DisposableEffect(state) {
        val manager = context.getSystemService(android.net.ConnectivityManager::class.java)
        val callback = object : android.net.ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: android.net.Network, caps: android.net.NetworkCapabilities) {
                state.isOffline = !PovaStorage.isOnline(caps)
            }
            override fun onLost(network: android.net.Network) {
                state.isOffline = true
            }
        }
        manager.registerDefaultNetworkCallback(callback, android.os.Handler(android.os.Looper.getMainLooper()))
        onDispose { manager.unregisterNetworkCallback(callback) }
    }
    LaunchedEffect(state) {
        var wasOffline = state.isOffline
        androidx.compose.runtime.snapshotFlow { state.isOffline }.collect { offline ->
            if (wasOffline && !offline && !state.showSplash && state.hasEnabledAddons) launch { state.refreshHomeCatalogs() }
            wasOffline = offline
        }
    }
}

@Composable
private fun PovaRoot(state: PovaAppState) {
    val c = LocalPovaColors.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(state.toastMessage) {
        if (state.toastMessage != null) {
            delay(1800)
            state.toastMessage = null
        }
    }

    BackHandler(
        enabled = state.activePlayer != null ||
            state.showStreamPicker ||
            state.cwPopupItem != null ||
            state.posterPopupItem != null ||
            state.showQuickProfile ||
            state.categoryRow != null ||
            state.shell.actors.isNotEmpty() ||
            state.discover.showMovieNight ||
            state.selectedDetails != null ||
            state.settingsSubRoute != null,
    ) {
        when {
            state.activePlayer != null -> state.activePlayer = null
            state.showStreamPicker -> state.showStreamPicker = false
            state.cwPopupItem != null -> state.cwPopupItem = null
            state.posterPopupItem != null -> state.posterPopupItem = null
            state.showQuickProfile -> state.showQuickProfile = false
            state.selectedDetails != null -> state.selectedDetails = null
            state.shell.actors.isNotEmpty() -> state.closeActor()
            state.discover.showMovieNight -> state.discover.showMovieNight = false
            state.categoryRow != null -> state.categoryRow = null
            state.settingsSubRoute != null -> state.settingsSubRoute = com.pova.ui.screens.settingsParent(state.settingsSubRoute)
        }
    }

    val glass = rememberGlassBackdrop()
    val overlays = remember { com.pova.ui.components.Overlays() }
    androidx.compose.runtime.CompositionLocalProvider(
        com.pova.ui.components.LocalGlassBackdrop provides glass,
        com.pova.ui.components.LocalOverlays provides overlays,
    ) {
    Box(modifier = Modifier.fillMaxSize().pageBackdrop()) {
        val screenKey = when {
            state.selectedDetails != null -> "details:${state.selectedDetails!!.type}:${state.selectedDetails!!.id}"
            state.shell.actors.isNotEmpty() -> "actor:${state.shell.actors.last().member.name}"
            state.discover.showMovieNight -> "movienight"
            state.categoryRow != null -> "category:${state.categoryRow!!.key}"
            else -> "tab:${state.currentTab.name}"
        }
        LaunchedEffect(screenKey, state.settingsSubRoute) {
            state.isDockVisible = true
        }
        val dockScrollConnection = remember {
            object : NestedScrollConnection {
                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                    val dy = consumed.y
                    if (dy < -14f && state.isDockVisible) {
                        state.isDockVisible = false
                    } else if (dy + available.y > 10f && !state.isDockVisible) {
                        // Also when a list is too short to move: there would be no other way to get the menu back.
                        state.isDockVisible = true
                    }
                    return Offset.Zero
                }
            }
        }
        val light = LocalPovaColors.current.light
        androidx.compose.runtime.SideEffect { state.posterFlight.enabled = !light }
        val isTv = com.pova.ui.components.LocalIsTv.current
        val showRail = isTv && !state.showSplash && !state.showAuth && !state.showWhoWatching && state.selectedDetails == null && state.shell.actors.isEmpty()
        // A remote needs something chosen on every new page; tabs keep it on the bar that opened them.
        val pageFocus = remember { androidx.compose.ui.focus.FocusRequester() }
        var pageHasFocus by remember { mutableStateOf(false) }
        LaunchedEffect(screenKey, state.settingsSubRoute, state.activePlayer == null) {
            if (!isTv || state.activePlayer != null || (screenKey.startsWith("tab:") && state.settingsSubRoute == null && showRail)) return@LaunchedEffect
            delay(380)
            if (!pageHasFocus) runCatching { pageFocus.requestFocus() }
        }
        com.pova.ui.screens.Stage(
            state, screenKey,
            Modifier.fillMaxSize().drawWithContent { if (state.activePlayer == null) drawContent() }
                .behindGlass(glass).then(if (glass == null) Modifier else Modifier.pageBackdrop()).navigationBarsPadding().nestedScroll(dockScrollConnection)
                .padding(start = if (showRail && screenKey != "tab:HOME") com.pova.ui.components.TvRailSpace else 0.dp)
                .focusRequester(pageFocus).onFocusChanged { pageHasFocus = it.hasFocus }
                // Home runs on behind the side bar. As a group it would not be to the right of it, and a remote could not get in.
                .then(if (screenKey == "tab:HOME") Modifier else Modifier.focusGroup()),
        )
        com.pova.ui.components.FallingSnow(
            screenKey == "tab:HOME" && !state.showSplash && !state.showAuth && !state.showWhoWatching && state.activePlayer == null && !state.showQuickProfile &&
                state.cwPopupItem == null && state.posterPopupItem == null && state.showHero && state.catalogRows.isNotEmpty(),
            state.homeListState,
        )
        com.pova.ui.components.PosterFlightLayer(
            state.posterFlight, state.selectedDetails?.let { it.type + ":" + it.id }, com.pova.ui.screens.pageArtHeight(state.selectedDetails?.isSeries == true),
        )

        // True floating liquid dock overlaying bottom content (adaptive hide/show on scroll)
        val selectTab: (MainTab) -> Unit = { tab ->
            state.tap()
            val go = {
            val alreadyOnHomeRoot = tab == MainTab.HOME &&
                state.currentTab == MainTab.HOME &&
                state.selectedDetails == null &&
                state.categoryRow == null &&
                state.settingsSubRoute == null
            if (alreadyOnHomeRoot) {
                state.homeScrollToTopTick++
            }
            state.selectedDetails = null
            state.categoryRow = null
            state.settingsSubRoute = null
            state.discover.showMovieNight = false
            state.live.showGuide = false
            state.currentTab = tab
            }
            if (tab == MainTab.SETTINGS) state.afterPin(go) else go()
        }
        if (showRail && state.activePlayer == null) com.pova.ui.components.PovaSideRail(state.currentTab, selectTab, Modifier.align(Alignment.CenterStart), state.settingsSubRoute == null, state.hasLive)
        val showDock = !isTv && !state.showSplash && !state.showAuth && !state.showWhoWatching && state.activePlayer == null && state.selectedDetails == null && state.shell.actors.isEmpty() && state.isDockVisible
        AnimatedVisibility(
            visible = showDock,
            enter = androidx.compose.animation.slideInVertically(
                animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.80f, stiffness = 340f),
            ) { it } + fadeIn(androidx.compose.animation.core.tween(220)),
            exit = androidx.compose.animation.slideOutVertically(
                animationSpec = androidx.compose.animation.core.tween(200),
            ) { it } + fadeOut(androidx.compose.animation.core.tween(160)),
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding(),
        ) {
            PovaBottomBar(
                activeTab = state.currentTab,
                showLabels = state.showNavLabels,
                onSelect = selectTab,
                onPass = { state.session.tap() },
                showLive = state.hasLive,
            )
        }

        // Continue Watching Long-Press Popup
        state.cwPopupItem?.let { item ->
            val savedNow = state.isSaved(item)
            val minutesLeft = ((item.durationMs - item.positionMs) / 60_000L).takeIf { item.durationMs > 0L && it > 0L }
            LongPressPopupContainer(
                title = item.title,
                line = listOfNotNull(item.lastEpisodeLabel?.takeIf { it != item.title }, minutesLeft?.let { "${it}m left" }).joinToString(" · "),
                imageUrl = item.backgroundUrl ?: item.posterUrl,
                progress = if (item.durationMs > 0L) item.positionMs.toFloat() / item.durationMs else null,
                onDismiss = { state.cwPopupItem = null },
                main = "Resume" to {
                    scope.launch {
                        state.openDetails(item)
                        state.openStreamPicker(item, item.lastEpisodeId ?: item.id, item.lastEpisodeLabel ?: item.title)
                    }
                    Unit
                },
                actions = listOf(
                    PopupAction("Details", Icons.Rounded.Info) { state.openDetails(item) },
                    PopupAction(if (savedNow) "Saved" else "Save", if (savedNow) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder, savedNow) { state.toggleSaved(item) },
                    PopupAction("Watched", Icons.Rounded.CheckCircle) {
                        state.toggleWatched(item)
                        state.removeFromContinueWatching(item)
                    },
                ),
                destructiveLabel = "Remove from Continue Watching",
                onDestructive = { state.removeFromContinueWatching(item) },
            )
        }

        // Content Row Poster Long-Press Popup
        state.posterPopupItem?.let { item ->
            val savedNow = state.isSaved(item)
            val ctx = androidx.compose.ui.platform.LocalContext.current
            val forKids = item.type + ":" + item.id in state.profilesModel.allowedForKids
            LongPressPopupContainer(
                title = item.title,
                line = item.facts(),
                score = item.score(),
                imageUrl = item.backgroundUrl ?: item.posterUrl,
                onDismiss = { state.posterPopupItem = null },
                main = "Play" to {
                    scope.launch {
                        state.openDetails(item)
                        state.openStreamPicker(item, item.id, item.title)
                    }
                    Unit
                },
                actions = listOfNotNull(
                    PopupAction("Details", Icons.Rounded.Info) { state.openDetails(item) },
                    PopupAction(if (savedNow) "Saved" else "Save", if (savedNow) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder, savedNow) { state.toggleSaved(item) },
                    if (state.isKids) null else PopupAction("Lists", Icons.AutoMirrored.Rounded.PlaylistAdd) { state.shell.listsFor = item },
                    if (state.isKids || state.profiles.none { it.kids }) null
                    else PopupAction("For kids", Icons.Rounded.ChildCare, forKids) { state.profilesModel.toggleAllowedForKids(item) },
                    if (state.isKids) null else PopupAction("Share", Icons.Rounded.Share) {
                        val shareText = buildString {
                            append("Check out ${item.title}")
                            if (item.year.isNotBlank()) append(" (${item.year.take(4)})")
                            if (item.id.startsWith("tt")) append("\nhttps://www.imdb.com/title/${item.id}/")
                        }
                        runCatching {
                            val sendIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(android.content.Intent.EXTRA_TEXT, shareText)
                            }
                            ctx.startActivity(android.content.Intent.createChooser(sendIntent, "Share ${item.title}"))
                        }
                    },
                ),
            )
        }

        if (state.showQuickProfile) com.pova.ui.screens.ProfilePopup(state)

        if (state.showStreamPicker && state.selectedDetails != null) {
            com.pova.ui.screens.SourceSheet(state)
        }

        // Add Profile Modal (persisted!)
        if (state.showAddProfile) com.pova.ui.screens.ProfileEditor(state, null) { state.showAddProfile = false }

        // Real Media3 ExoPlayer Video Player
        com.pova.ui.player.PovaPlayerHost(state)

        if (state.showAuth) {
            // From Settings it goes back to Settings; at the start, on to who is watching.
            com.pova.ui.components.HoldsRemote { AccountScreen(state) {
                state.showAuth = false
                if (state.settingsSubRoute == null) state.askWhoIsWatching()
            } }
        }

        // Who's Watching? (shown at the start with 2+ profiles, or when somebody has a PIN)
        if (state.showWhoWatching) {
            WhoIsWatchingScreen(
                state = state,
                onSelect = { state.showWhoWatching = false },
                onManage = state::manageProfiles,
            )
        }

        // Premium Update Available Sheet (no changelog details — clean version badge + actions)
        state.availableUpdate?.let { release ->
            val ctx = androidx.compose.ui.platform.LocalContext.current
            val curVer = remember { AppUpdater.getCurrentVersion(ctx) }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(0.76f))
                    .clickable(enabled = !state.isDownloadingUpdate) { state.availableUpdate = null },
                contentAlignment = Alignment.BottomCenter,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = PovaSpace.roomy, vertical = PovaSpace.page)
                        .glass(RoundedCornerShape(28.dp), dense = true)
                        .navigationBarsPadding()
                        .clickable(enabled = false) {}
                        .padding(horizontal = 24.dp, vertical = 26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(PovaSpace.roomy),
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(PovaShape.control)
                            .background(c.accent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        androidx.compose.foundation.Image(
                            painter = androidx.compose.ui.res.painterResource(id = R.drawable.pova_logo),
                            contentDescription = "pova",
                            modifier = Modifier.size(34.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(c.accent.copy(alpha = 0.18f))
                            .padding(horizontal = PovaSpace.medium, vertical = PovaSpace.hair),
                    ) {
                        Text("UPDATE AVAILABLE", color = c.accent, fontSize = PovaTextSize.caption, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp)
                    }
                    Text(
                        "A newer version of pova is ready",
                        color = Color.White,
                        fontSize = PovaTextSize.heading,
                        fontWeight = FontWeight.Bold,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(PovaSpace.snug),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White.copy(0.08f))
                                .padding(horizontal = PovaSpace.medium, vertical = PovaSpace.tight),
                        ) {
                            Text("v$curVer", color = Color.White.copy(0.65f), fontSize = PovaTextSize.small, fontWeight = FontWeight.SemiBold)
                        }
                        Text("→", color = c.accent, fontSize = PovaTextSize.strong, fontWeight = FontWeight.Bold)
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(c.accent.copy(alpha = 0.22f))
                                .padding(horizontal = PovaSpace.medium, vertical = PovaSpace.tight),
                        ) {
                            NameText(release.tag, color = c.accent, fontSize = PovaTextSize.small, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (state.isDownloadingUpdate) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(PovaSpace.small),
                        ) {
                            Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Color.White.copy(0.14f))) {
                                Box(Modifier.fillMaxWidth(state.updateProgress).height(6.dp).clip(CircleShape).accentFill())
                            }
                            Text(
                                "Downloading update… ${(state.updateProgress * 100).toInt()}%",
                                color = Color.White.copy(0.7f),
                                fontSize = PovaTextSize.small,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(PovaSpace.snug),
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(0.09f))
                                    .clickable { state.availableUpdate = null }
                                    .padding(vertical = PovaSpace.medium),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("Later", color = Color.White.copy(0.85f), fontSize = PovaTextSize.body, fontWeight = FontWeight.SemiBold)
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1.4f)
                                    .clip(CircleShape)
                                    .accentFill()
                                    .clickable {
                                        state.isDownloadingUpdate = true
                                        state.updateProgress = 0f
                                        scope.launch {
                                            try {
                                                AppUpdater.downloadAndInstall(ctx, release) { p ->
                                                    state.updateProgress = p
                                                }
                                                state.availableUpdate = null
                                            } catch (e: Exception) {
                                                state.toastMessage = e.message ?: "Update failed"
                                            } finally {
                                                state.isDownloadingUpdate = false
                                            }
                                        }
                                    }
                                    .padding(vertical = PovaSpace.medium),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("Update Now", color = c.onAccent, fontSize = PovaTextSize.body, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        if (state.discover.showPick) com.pova.ui.screens.PickSheet(state)
        state.shell.listsFor?.let { com.pova.ui.screens.ListsSheet(state, it) }
        com.pova.ui.screens.PinQuestions(state)

        com.pova.ui.components.OverlayHost(overlays)

        // Toast
        AnimatedVisibility(
            visible = state.toastMessage != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 96.dp),
        ) {
            Box(
                modifier = Modifier.glass(CircleShape, dense = true).padding(horizontal = PovaSpace.large, vertical = PovaSpace.small),
            ) {
                Text(state.toastMessage.orEmpty(), color = Color.White, fontSize = PovaTextSize.small, fontWeight = FontWeight.Medium)
            }
        }
    }
    }
}
