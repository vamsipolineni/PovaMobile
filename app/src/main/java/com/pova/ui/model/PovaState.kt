package com.pova.ui.model

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.paging.filter
import kotlinx.coroutines.flow.map
import com.pova.ui.data.KidsRules
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.pova.ui.components.takeOff
import com.pova.ui.data.CatalogItem
import com.pova.ui.data.CatalogRow
import com.pova.ui.data.InstalledAddon
import com.pova.ui.data.PovaStorage
import com.pova.ui.data.StreamSource
import com.pova.ui.data.from
import com.pova.ui.data.isShow

/**
 * One handle on every feature's ViewModel. It holds no state itself: screens that use a single
 * feature can take that ViewModel directly instead.
 */
@Stable
class PovaAppState(
    val storage: PovaStorage,
    val session: AppSession,
    val settings: SettingsViewModel,
    val shell: ShellViewModel,
    val profilesModel: ProfilesViewModel,
    val search: SearchViewModel,
    val updates: UpdatesViewModel,
    val library: LibraryViewModel,
    val catalog: CatalogViewModel,
    val details: DetailsViewModel,
    val playback: PlaybackViewModel,
    val discover: DiscoverViewModel,
    val sync: SyncViewModel,
    val account: AccountViewModel,
    val live: LiveViewModel,
) {
    fun catalogPages(row: CatalogRow) =
        if (!isKids) catalog.pages(row) else catalog.pages(row).map { page -> page.filter(::mayWatch) }

    /** Live TV is in the menu once there is a playlist, unless it is switched off in Sources. Nobody can say which channels are fit for children, so kids do not have it. */
    val hasLive: Boolean get() = !isKids && showLiveTv && live.playlists.isNotEmpty()

    val intros = com.pova.ui.data.Intros()

    /** Subtitles from OpenSubtitles, with the person's own key. */
    val subtitles by lazy { com.pova.ui.data.OpenSubtitles(storage) }

    // Kids: everything screens show passes through here
    val isKids: Boolean get() = activeProfile.kids
    val pin = com.pova.ui.data.PinLock(storage)
    fun mayWatch(item: CatalogItem) = !isKids || KidsRules.allows(item, profilesModel.allowedForKids.toSet())
    private fun suited(items: List<CatalogItem>): List<CatalogItem> {
        if (!isKids) return items
        val allowed = profilesModel.allowedForKids.toSet()
        return items.filter { KidsRules.allows(it, allowed) }
    }
    private val kidsRows by derivedStateOf {
        catalog.catalogRows.map { it.copy(items = suited(it.items)) }.filter { it.items.isNotEmpty() }
    }
    private val kidsHero by derivedStateOf {
        (suited(catalog.heroItems) + kidsRows.flatMap { it.items }).distinctBy { it.type to it.id }.take(8)
    }

    /** Runs [action] at once, or after the PIN when a kids profile is active. */
    fun afterPin(action: () -> Unit) {
        if (isKids && pin.isSet) shell.pinAsked = PinAsked(null, action) else action()
    }

    fun isLocked(profile: UserProfile) = profilesModel.isLocked(profile)

    /** Runs [action] after the PIN of [person], or at once when they have none. */
    fun afterPinOf(person: UserProfile, action: () -> Unit) {
        if (isLocked(person)) shell.pinAsked = PinAsked(person, action) else action()
    }

    /** The PIN for grown-ups opens every profile. So changing it takes the old one, and the first one takes the PINs of all who have their own. */
    fun chooseGrownUpsPin() {
        if (pin.isSet) {
            shell.pinAsked = PinAsked(null) { shell.choosingPin = true }
            return
        }
        var ask = { shell.choosingPin = true }
        profiles.filter(::isLocked).forEach { person ->
            val next = ask
            ask = { afterPinOf(person, next) }
        }
        ask()
    }

    /** At the start, also for somebody alone who has a PIN. */
    fun askWhoIsWatching() {
        shell.whoOpensItself = true
        showWhoWatching = profiles.size >= 2 || profiles.any(::isLocked)
    }

    /** Whether [profile] opens without a question. */
    fun opensFreely(profile: UserProfile) = !isLocked(profile) && !needsGrownUp(profile)
    private fun needsGrownUp(profile: UserProfile) = !profile.kids && pin.isSet && (isKids || showWhoWatching && profiles.any { it.kids })

    /** From the first screen to the page with everybody, as a grown-up. */
    fun manageProfiles() {
        val grownUps = (listOf(activeProfile) + profiles).filter { !it.kids }
        switchTo(grownUps.firstOrNull { !isLocked(it) } ?: grownUps.first()) {
            showWhoWatching = false
            currentTab = MainTab.SETTINGS
            settingsSubRoute = "profiles"
        }
    }

    /** Somebody with a PIN is asked for it. Leaving a kids profile, or starting with a grown-up one while there are kids, takes the one for grown-ups. */
    fun switchTo(profile: UserProfile, then: () -> Unit) {
        val go = {
            activeProfile = profile
            heroIndex = 0
            leavePages()
            then()
        }
        when {
            isLocked(profile) -> shell.pinAsked = PinAsked(profile, go)
            needsGrownUp(profile) -> shell.pinAsked = PinAsked(null, go)
            else -> go()
        }
    }

    /** Back to the tabs, with nothing open. */
    fun leavePages() {
        activePlayer = null
        showStreamPicker = false
        showQuickProfile = false
        cwPopupItem = null
        posterPopupItem = null
        episodePopup = null
        categoryRow = null
        selectedDetails = null
        shell.actors.clear()
        discover.showMovieNight = false
        discover.showPick = false
        settingsSubRoute = null
        if (isKids && (currentTab == MainTab.SETTINGS || currentTab == MainTab.LIVE)) currentTab = MainTab.HOME
    }

    fun openActor(member: com.pova.ui.data.CastMember) {
        shell.actors.add(ActorVisit(member, selectedDetails))
        selectedDetails = null
    }

    fun closeActor() {
        selectedDetails = shell.actors.removeLastOrNull()?.from
    }

    /** Plays a finished download inside pova, from where it was left. */
    fun playDownload(task: com.pova.ui.data.FastDownloadTask) {
        val about = task.about
        val item = about?.item ?: CatalogItem("download:" + task.id, "movie", task.title, null, null, description = "", year = "", rating = "",
            genres = emptyList(), addonName = task.addonName, addonBaseUrl = "")
        val video = about?.videoId ?: item.id
        val resume = library.continueWatching.firstOrNull { it.id == item.id && it.type == item.type && it.lastEpisodeId == video }?.positionMs ?: 0L
        activePlayer = PlayerSession(
            item.copy(positionMs = resume), video, about?.label?.ifBlank { null } ?: task.title,
            StreamSource("Download", task.title, android.net.Uri.fromFile(java.io.File(task.filePath)).toString(), "Downloaded"),
        )
    }

    /** An episode was watched to the end. With smart downloads its file makes room for the next one. */
    fun finishedEpisode(session: PlayerSession, context: android.content.Context) {
        if (!smartDownloads) return
        val task = com.pova.ui.work.watchedDownload(com.pova.ui.data.PovaDownloader.tasks, activeProfile.id, session.videoId) ?: return
        val about = task.about ?: return
        com.pova.ui.work.SmartDownloadWorker.start(context, about, task.profileId)
        com.pova.ui.data.PovaDownloader.remove(context, task.id)
        toastMessage = "Watched episode deleted. The next one comes over Wi-Fi"
    }

    // Settings
    var look by settings::look
    var glassOn by settings::glassOn
    var christmas by settings::christmas
    var effects by settings::effects
    var glassStrength by settings::glassStrength
    val glass get() = settings.glass
    var accentColor by settings::accentColor
    var heroStyle by settings::heroStyle
    var showHero by settings::showHero
    var heroCinematicBg by settings::heroCinematicBg
    var showHeroRating by settings::showHeroRating
    var heroTmdbFiltersRaw by settings::heroTmdbFiltersRaw
    var tmdbMasterEnabled by settings::tmdbMasterEnabled
    var tmdbDailyChartEnabled by settings::tmdbDailyChartEnabled
    var tmdbHeroFiltersEnabled by settings::tmdbHeroFiltersEnabled
    var tmdbArtworkEnabled by settings::tmdbArtworkEnabled
    var tmdbSimilarEnabled by settings::tmdbSimilarEnabled
    var tmdbCollectionsEnabled by settings::tmdbCollectionsEnabled
    var tmdbProvidersEnabled by settings::tmdbProvidersEnabled
    var tmdbEpisodeStillsEnabled by settings::tmdbEpisodeStillsEnabled
    var tmdbRatingMapEnabled by settings::tmdbRatingMapEnabled
    var tmdbStreamingEnabled by settings::tmdbStreamingEnabled
    var watchCountry by settings::watchCountry
    var topTenLook by settings::topTenLook
    var mdblistMasterEnabled by settings::mdblistMasterEnabled
    var mdblistApiKey by settings::mdblistApiKey
    var mdblistImdbEnabled by settings::mdblistImdbEnabled
    var mdblistRtEnabled by settings::mdblistRtEnabled
    var mdblistPopcornEnabled by settings::mdblistPopcornEnabled
    var mdblistMetacriticEnabled by settings::mdblistMetacriticEnabled
    var mdblistLetterboxdEnabled by settings::mdblistLetterboxdEnabled
    var mdblistTmdbEnabled by settings::mdblistTmdbEnabled
    var mdblistTraktEnabled by settings::mdblistTraktEnabled
    var mdblistAvgEnabled by settings::mdblistAvgEnabled
    var mdblistDigitalEnabled by settings::mdblistDigitalEnabled
    var mdblistListsEnabled by settings::mdblistListsEnabled
    val heroSourceRowKeys get() = settings.heroSourceRowKeys
    var cleanRowTitles by settings::cleanRowTitles
    var pillButtons by settings::pillButtons
    var showDots by settings::showDots
    var showCwRow by settings::showCwRow
    var showCwTime by settings::showCwTime
    var showCwBar by settings::showCwBar
    var rowStyle by settings::rowStyle
    var posterSize by settings::posterSize
    var cardCorners by settings::cardCorners
    var showPosterMeta by settings::showPosterMeta
    var showNavLabels by settings::showNavLabels
    var showLiveTv by settings::showLiveTv
    var hardwareDecoding by settings::hardwareDecoding
    var haptics by settings::haptics
    var episodeAlerts by settings::episodeAlerts
    var smartDownloads by settings::smartDownloads
    var autoPlayNext by settings::autoPlayNext
    var skipIntroEnabled by settings::skipIntroEnabled
    var moreIntros by settings::moreIntros
    var preferredAudioLang by settings::preferredAudioLang
    var subtitleSizeLevel by settings::subtitleSizeLevel
    var subtitleBgMode by settings::subtitleBgMode
    var subtitleEdgeMode by settings::subtitleEdgeMode
    var defaultResizeMode by settings::defaultResizeMode
    var defaultSpeedIdx by settings::defaultSpeedIdx
    var betaAccessEnabled by settings::betaAccessEnabled
    val hiddenHomeRowKeys get() = settings.hiddenHomeRowKeys
    val homeRowOrder get() = settings.homeRowOrder
    fun isHomeRowVisible(key: String) = settings.isHomeRowVisible(key)
    fun toggleHomeRowVisible(key: String) = settings.toggleHomeRowVisible(key)
    fun orderedHomeRowKeys(available: List<String>) = settings.orderedHomeRowKeys(available)
    fun moveHomeRow(key: String, delta: Int, available: List<String>) = settings.moveHomeRow(key, delta, available)
    fun persistPrefs() = settings.persistPrefs()
    fun resetLayout() = settings.resetLayout()
    fun saveIntegrationPrefs() = settings.saveIntegrationPrefs()

    // Shell
    var showSplash by shell::showSplash
    var showAuth by shell::showAuth
    var showWhoWatching by shell::showWhoWatching
    var currentTab by shell::currentTab
    var librarySubTab by shell::librarySubTab
    val homeListState get() = shell.homeListState
    val searchGridState get() = shell.searchGridState
    var homeScrollToTopTick by shell::homeScrollToTopTick
    var liveScrollToTopTick by shell::liveScrollToTopTick
    var settingsSubRoute by shell::settingsSubRoute
    var categoryRow by shell::categoryRow
    val posterFlight get() = shell.posterFlight
    var isDockVisible by shell::isDockVisible
    var showQuickProfile by shell::showQuickProfile
    var showAddProfile by shell::showAddProfile
    var cwPopupItem by shell::cwPopupItem
    var posterPopupItem by shell::posterPopupItem

    // Session
    var toastMessage by session::toastMessage
    var isOffline by session::isOffline
    fun tap() = session.tap()
    val installedAddons get() = session.installedAddons

    // Search
    var searchQuery by search::searchQuery
    var searchFilter by search::searchFilter
    var searchGenre by search::searchGenre
    var searchSort by search::searchSort
    var lastAppliedSearchKey by search::lastAppliedSearchKey
    val searchResults: List<CatalogItem> get() = if (isKids) suited(search.searchResults) else search.searchResults
    var isSearching by search::isSearching
    suspend fun runSearch(query: String) = search.runSearch(query)

    // Updates
    var availableUpdate by updates::availableUpdate
    var isCheckingUpdate by updates::isCheckingUpdate
    var isDownloadingUpdate by updates::isDownloadingUpdate
    var updateProgress by updates::updateProgress
    suspend fun checkForUpdates(currentVersion: String, manual: Boolean) = updates.checkForUpdates(currentVersion, manual)

    // Details
    var selectedDetails by details::selectedDetails
    var detailsMeta by details::detailsMeta
    var isLoadingDetails by details::isLoadingDetails
    /** [from] is the poster that was tapped: the page then grows out of it. */
    fun openDetails(item: CatalogItem, from: com.pova.ui.components.PosterSpot? = null, art: String? = null) {
        if (!mayWatch(item)) {
            toastMessage = "This one is not for kids"
            return
        }
        posterFlight.takeOff(item.type + ":" + item.id, art, from)
        details.openDetails(item, catalog.artOf(item))
        library.noteOpened(item)
    }
    /** Held in a place where pova offers something: there it can also be sent away. */
    fun holdPick(item: CatalogItem) = shell.holdPick(item)
    fun speedOf(item: CatalogItem) = com.pova.ui.player.speedOf(storage, activeProfile.id, item, defaultSpeedIdx)
    suspend fun loadDetails(item: CatalogItem, context: android.content.Context) = details.loadDetails(item, context)

    // Playback
    var showStreamPicker by playback::showStreamPicker
    var streamTargetVideoId by playback::streamTargetVideoId
    var streamTargetLabel by playback::streamTargetLabel
    var isLoadingStreams by playback::isLoadingStreams
    var streamResults by playback::streamResults
    var streamError by playback::streamError
    var activePlayer by playback::activePlayer
    var streamItem by playback::streamItem
    var pendingProviders by playback::pendingProviders
    var failedProviders by playback::failedProviders
    fun openStreamPicker(item: CatalogItem, videoId: String, label: String, inPlayer: Boolean = false) = playback.openStreamPicker(item, videoId, label, inPlayer)
    fun retrySources(inPlayer: Boolean = false) = playback.retrySources(inPlayer)
    fun playSource(source: StreamSource, position: Long? = null) = playback.playSource(source, position)

    val isAutoPicking get() = playback.isAutoPicking
    fun playAutomatically(item: CatalogItem, videoId: String, label: String, position: Long? = null, onNothing: () -> Unit) =
        playback.playAutomatically(item, videoId, label, position, onNothing)
    fun stopAutoPick() = playback.stopAutoPick()

    fun playNextSource(position: Long) = playback.playNextSource(position)
    val autoSwitchesLeft get() = playback.autoSwitchesLeft

    // Library
    val savedItems: List<CatalogItem> get() = if (isKids) suited(library.savedItems) else library.savedItems
    val watchedKeys get() = library.watchedKeys
    val continueWatching: List<CatalogItem> get() = if (isKids) suited(library.continueWatching) else library.continueWatching
    val kinds get() = session.kinds
    fun toggleSaved(item: CatalogItem) {
        library.toggleSaved(item)
        sync.onSaved(item, library.isSaved(item))
    }
    fun itemsOf(list: OwnList) = suited(library.itemsOf(list))
    fun isSaved(item: CatalogItem) = library.isSaved(item)
    fun isWatched(item: CatalogItem) = library.isWatched(item)
    fun toggleWatched(item: CatalogItem) {
        library.toggleWatched(item)
        sync.onWatched(item, library.isWatched(item))
    }
    fun isEpisodeWatched(item: CatalogItem, episode: com.pova.ui.data.EpisodeItem) = library.isEpisodeWatched(item, episode.season, episode.episode)
    fun markEpisodes(item: CatalogItem, episodes: List<com.pova.ui.data.EpisodeItem>, all: List<com.pova.ui.data.EpisodeItem>, watched: Boolean) {
        session.tap()
        library.markEpisodes(item, episodes, all, watched)
        sync.onEpisodes(item, episodes, watched)
    }
    /** Of an episode whose story must stay a surprise. */
    fun isSpoiler(item: CatalogItem, episode: com.pova.ui.data.EpisodeItem) = settings.hideSpoilers && !isEpisodeWatched(item, episode)

    /** Puts episodes on the list of downloads, for whoever is watching. */
    suspend fun downloadEpisodes(context: android.content.Context, item: CatalogItem, episodes: List<com.pova.ui.data.EpisodeItem>) {
        // Add-ons ask for the IMDb number, which the page may not know yet.
        val real = details.withImdb(item)
        val taste = playback.tasteFor(real)
        val count = com.pova.ui.data.PovaDownloader.enqueueEpisodes(
            context, episodes.map { com.pova.ui.data.DownloadAbout(real, it.id, "S${it.season} · E${it.episode} · ${it.title}", taste) }, activeProfile.id,
        )
        toastMessage = when (count) { 0 -> "Already in your downloads"; 1 -> "1 episode added to downloads"; else -> "$count episodes added to downloads" }
    }
    /** What is new about a show, from the calendar of the saved ones. */
    internal fun badgeOf(item: CatalogItem) = if (!item.isShow) null else com.pova.ui.data.showBadge(item, discover.upcoming, { library.isEpisodeWatched(item, it.season, it.episode) })
    var episodePopup by shell::episodePopup
    fun viewingHistory() = library.viewingHistory()
    fun updateContinueWatching(item: CatalogItem, episodeId: String?, episodeLabel: String?, posMs: Long, durMs: Long) {
        val next = if (!item.isShow || !isFinished(posMs, durMs)) null else followingEpisode(item, episodeId)
        library.updateContinueWatching(item, episodeId, episodeLabel, posMs, durMs, next)
    }

    private var askedNext: String? = null
    /** From the page of the show, or else the add-ons are asked once and Continue Watching gets it a moment later. */
    private fun followingEpisode(item: CatalogItem, episodeId: String?): com.pova.ui.data.EpisodeItem? {
        val current = episodeId ?: return null
        val known = detailsMeta?.takeIf { it.item.id == item.id }?.episodes.orEmpty()
        if (known.any { it.id == current }) return com.pova.ui.data.nextEpisode(known, current)
        val question = "${activeProfile.id}|${item.type}|${item.id}|$current"
        if (isOffline || askedNext == question || item.id.startsWith("download:")) return null
        askedNext = question
        val person = activeProfile.id
        library.launch {
            val all = kotlinx.coroutines.withTimeoutOrNull(20_000L) { com.pova.ui.data.episodesOf(storage.appContext, storage.loadAddons(), item) }.orEmpty()
            val next = com.pova.ui.data.nextEpisode(all, current)
            if (next != null && activeProfile.id == person) library.continueWith(item, next)
        }
        return null
    }
    fun addWatchTime(item: CatalogItem, genres: List<String>, ms: Long) = library.addWatchTime(item, genres, ms)
    fun removeFromContinueWatching(item: CatalogItem) = library.removeFromContinueWatching(item)

    // Profiles
    val profiles get() = profilesModel.profiles
    var activeProfile by profilesModel::activeProfile
    fun persistProfiles() = profilesModel.persistProfiles()
    fun deleteProfile(profile: UserProfile) = profilesModel.deleteProfile(profile)

    // Catalog
    var loadedTmdbHeroFilterKey by catalog::loadedTmdbHeroFilterKey
    val enrichedHeroKeys get() = catalog.enrichedHeroKeys
    var isLoadingHome by catalog::isLoadingHome
    var addonError by catalog::addonError
    val catalogRows: List<CatalogRow> get() = if (isKids) kidsRows else catalog.catalogRows
    val heroItems: List<CatalogItem> get() = if (isKids) kidsHero else catalog.heroItems
    var heroIndex by catalog::heroIndex
    val hasEnabledAddons get() = catalog.hasEnabledAddons
    suspend fun addAddonByUrl(rawUrl: String) = catalog.addAddonByUrl(rawUrl)
    suspend fun refreshAddonManifest(addon: InstalledAddon) = catalog.refreshAddonManifest(addon)
    fun syncCatalogs() = catalog.syncCatalogs()
    fun isAddonEnabled(baseUrl: String) = catalog.isAddonEnabled(baseUrl)
    suspend fun toggleAddonEnabled(addon: InstalledAddon) = catalog.toggleAddonEnabled(addon)
    suspend fun removeAddon(addon: InstalledAddon) = catalog.removeAddon(addon)
    suspend fun moveAddon(index: Int, delta: Int) = catalog.moveAddon(index, delta)
    fun toggleAddonResource(addon: InstalledAddon, resourceName: String) = catalog.toggleAddonResource(addon, resourceName)
    fun applyHomeCatalogs(addon: InstalledAddon, selected: Set<String>) = catalog.applyHomeCatalogs(addon, selected)
    val hasSelectedHomeCatalogs get() = catalog.hasSelectedHomeCatalogs
    suspend fun refreshHomeCatalogs() = catalog.refreshHomeCatalogs()
    suspend fun enrichHeroItems(context: android.content.Context) = catalog.enrichHeroItems(context)
    fun rebuildHeroFromCurrentRows() = catalog.rebuildHeroFromCurrentRows()
    fun setHeroSources(keys: List<String>) = catalog.setHeroSources(keys)

    init {
        profilesModel.onLocked = {
            leavePages()
            shell.whoOpensItself = false
            showWhoWatching = true
        }
    }

    /** After a backup was restored. */
    fun reloadFromStorage() {
        subtitles.reload()
        settings.reload()
        profilesModel.reload()
        library.reload()
        catalog.reload()
        if (currentTab == MainTab.LIVE && !hasLive) currentTab = MainTab.HOME
    }
}

/** Keeps the shared session for as long as the ViewModels that use it. */
class SessionHolder(storage: PovaStorage) : ViewModel() {
    val session = AppSession(storage)
}

@Composable
private inline fun <reified T : ViewModel> model(crossinline create: () -> T): T =
    viewModel(factory = viewModelFactory { initializer { create() } })

/** Call only after the storage has been read. */
@Composable
fun rememberPovaAppState(storage: PovaStorage): PovaAppState {
    val session = model { SessionHolder(storage) }.session
    val settings = model { SettingsViewModel(storage, session) }
    val shell = model { ShellViewModel() }
    val profiles = model { ProfilesViewModel(storage, session) }
    val search = model { SearchViewModel(session) }
    val updates = model { UpdatesViewModel(settings, session) }
    val library = model { LibraryViewModel(storage, profiles, session) }
    val catalog = model { CatalogViewModel(storage, settings, search, session) }
    val details = model { DetailsViewModel(storage, settings, session) }
    val playback = model { PlaybackViewModel(storage, details, catalog, search, session) { com.pova.ui.data.StreamDevice.from(storage.appContext) } }
    val discover = model { DiscoverViewModel(storage, session) }
    val sync = model { SyncViewModel(storage, library, profiles, session, find = { item ->
        val token = if (settings.tmdbMasterEnabled) storage.getString("daily_token", "") else ""
        com.pova.ui.data.TitleFinder(com.pova.ui.PovaApp.ready(), session.installedAddons.toList(), token).find(item)
    }) }
    val account = model { AccountViewModel(storage, library, profiles, session) }
    val context = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val live = model { LiveViewModel(context, storage, profiles, playback, session) }
    return remember(settings) {
        PovaAppState(storage, session, settings, shell, profiles, search, updates, library, catalog, details, playback, discover, sync, account, live)
    }
}
