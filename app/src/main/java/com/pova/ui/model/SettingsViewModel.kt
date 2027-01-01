package com.pova.ui.model

import com.pova.ui.data.TmdbFilters

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.ViewModel
import com.pova.ui.data.PovaStorage
import com.pova.ui.theme.Effects
import com.pova.ui.theme.PovaLook
import kotlinx.coroutines.launch

/** Appearance, layout, integrations and playback preferences. */
class SettingsViewModel(val storage: PovaStorage, session: AppSession) : ViewModel() {
    private var toastMessage by session::toastMessage
    // Theme & Branding (persisted)
    var look by mutableStateOf(savedLook())
    // "glass_on", used up to 1.4, was saved as on together with any other setting, so it says nothing about a choice.
    var glassOn by mutableStateOf(storage.getBool("liquid_glass", false))
    /** Lights and snow over any theme, in the days of Christmas. */
    var christmas by mutableStateOf(storage.getBool("christmas", false))
    var effects by mutableStateOf(savedEffects())
    /** From clear (0) to tinted (1). */
    var glassStrength by mutableStateOf(savedStrength())
    val glass: Float? get() = if (glassOn) glassStrength else null
    // Up to 1.4 there were only two strengths.
    private fun savedStrength() = storage.getString("glass_strength", "").toFloatOrNull()?.coerceIn(0f, 1f) ?: if (storage.getBool("glass_clear", false)) 0f else 1f

    private fun savedEffects() = Effects.entries.firstOrNull { it.name == storage.getString("effects", "") } ?: Effects.AUTOMATIC
    /** Midnight for whoever is new. Before 1.0.0 it was Artwork, and who already has add-ons keeps what they are used to. Written down at once, or a new add-on would change it. */
    private fun savedLook() = PovaLook.entries.firstOrNull { it.name == storage.getString("look", "") }
        ?: (if (storage.loadAddons().isEmpty()) PovaLook.MIDNIGHT else PovaLook.ARTWORK).also { storage.saveString("look", it.name) }

    /** The colour for [PovaLook.CUSTOM]. */
    var accentColor by mutableStateOf(
        runCatching { Color(android.graphics.Color.parseColor(storage.getString("accent_hex", "#48B861"))) }
            .getOrDefault(Color(0xFF48B861)),
    )
    // Layout Customizer (persisted)
    var heroStyle by mutableStateOf(
        runCatching { HeroStyle.valueOf(storage.getString("hero_style", HeroStyle.DEFAULT.name)) }
            .getOrDefault(HeroStyle.DEFAULT),
    )
    var showHero by mutableStateOf(storage.getBool("show_hero", true))
    var heroCinematicBg by mutableStateOf(storage.getBool("hero_cinematic_bg", true))
    var showHeroRating by mutableStateOf(storage.getBool("show_hero_rating", true))
    internal var tmdbFilters by mutableStateOf(TmdbFilters.decode(storage.getString(TmdbFilters.key, "")))
        private set

    internal fun applyTmdbFilters(filters: TmdbFilters) {
        if (filters == tmdbFilters) return
        storage.saveString(TmdbFilters.key, filters.encode())
        tmdbFilters = filters
    }

    var heroTmdbFiltersRaw by mutableStateOf(storage.getString("hero_tmdb_filters", ""))
    // Manageable TMDB integration toggles
    var tmdbMasterEnabled by mutableStateOf(storage.getBool("tmdb_master_on", true))
    var tmdbDailyChartEnabled by mutableStateOf(storage.getBool("tmdb_daily_chart", true))
    var tmdbHeroFiltersEnabled by mutableStateOf(storage.getBool("tmdb_hero_filters_on", true))
    var tmdbArtworkEnabled by mutableStateOf(storage.getBool("tmdb_artwork_on", true))
    var tmdbSimilarEnabled by mutableStateOf(storage.getBool("tmdb_similar_on", true))
    var tmdbCollectionsEnabled by mutableStateOf(storage.getBool("tmdb_collections_on", true))
    var tmdbProvidersEnabled by mutableStateOf(storage.getBool("tmdb_providers_on", true))
    var tmdbEpisodeStillsEnabled by mutableStateOf(storage.getBool("tmdb_ep_stills_on", true))
    var tmdbRatingMapEnabled by mutableStateOf(storage.getBool("tmdb_rating_map_on", true))
    var tmdbStreamingEnabled by mutableStateOf(storage.getBool("tmdb_streaming_on", true))
    var topTenLook by mutableStateOf(savedTopTenLook())
    var topTenKind by mutableStateOf(savedTopTenKind())
    var topTenWeek by mutableStateOf(storage.getBool("top_ten_week", false))
    /** Only what was made in the country of [watchCountry]. */
    var topTenHere by mutableStateOf(storage.getBool("top_ten_here", false))
    /** Services somebody switched on or off, by name. */
    var pickedServices by mutableStateOf(savedServices())
    fun shows(service: com.pova.ui.data.StreamingService) = pickedServices[service.name] ?: service.isUsual
    fun pick(service: com.pova.ui.data.StreamingService, on: Boolean) { pickedServices = pickedServices + (service.name to on); saveIntegrationPrefs() }
    private fun savedTopTenLook() = TopTenLook.entries.firstOrNull { it.name == storage.getString("top_ten_look", "") } ?: TopTenLook.WIDE
    private fun savedTopTenKind() = com.pova.ui.data.TopTen.Kind.entries.firstOrNull { it.name == storage.getString("top_ten_kind", "") } ?: com.pova.ui.data.TopTen.Kind.MOVIES
    private fun savedServices() = storage.getString("streaming_services", "").lines().filter { '=' in it }.associate { it.substringBeforeLast('=') to it.endsWith("=1") }
    /** Where titles are watched; blank follows the phone. */
    var watchCountry by mutableStateOf(storage.getString("watch_country", ""))
    // Manageable MDBList integration state & toggles
    var fanKey by mutableStateOf(storage.getString(com.pova.ui.data.OptionalMedia.KEY, ""))
    var fanOn by mutableStateOf(storage.getBool("fanart_on", false))
    var airing by mutableStateOf(storage.getBool("anime_airing", false))
    val activeFanKey get() = if (fanOn) fanKey else ""
    /** What decides which logos and pictures are found. Empty as pova comes. */
    val artSetup get() = listOfNotNull(artLanguage.takeIf { it != "Automatic" }, "fanart".takeIf { activeFanKey.isNotBlank() }, "no tmdb".takeIf { !tmdbMasterEnabled || !tmdbArtworkEnabled }).joinToString("+")
    var omdbKey by mutableStateOf(storage.getString(com.pova.ui.data.Omdb.KEY, ""))
    var omdbEnabled by mutableStateOf(storage.getBool("omdb_on", false))
    var mdblistMasterEnabled by mutableStateOf(storage.getBool("mdb_master_on", true))
    var mdblistApiKey by mutableStateOf(storage.getString("mdblist_api_key", ""))
    /** IMDb, Rotten Tomatoes and Popcorn show at first. Up to 1.0.3 it was seven, saved together with any other setting; whoever never touched them gets the three too. */
    private fun startScores() {
        if (storage.getBool("mdb_three_first", false)) return
        storage.saveBool("mdb_three_first", true)
        val wereOn = listOf("mdb_metacritic", "mdb_letterboxd", "mdb_avg", "mdb_digital")
        val isUntouched = (listOf("mdb_imdb", "mdb_rt", "mdb_popcorn") + wereOn).all { storage.getBool(it, true) } && !storage.getBool("mdb_tmdb", false) && !storage.getBool("mdb_trakt", false)
        if (isUntouched) wereOn.forEach { storage.saveBool(it, false) }
    }
    init { startScores() }
    var mdblistImdbEnabled by mutableStateOf(storage.getBool("mdb_imdb", true))
    var mdblistRtEnabled by mutableStateOf(storage.getBool("mdb_rt", true))
    var mdblistPopcornEnabled by mutableStateOf(storage.getBool("mdb_popcorn", true))
    var mdblistMetacriticEnabled by mutableStateOf(storage.getBool("mdb_metacritic", false))
    var mdblistLetterboxdEnabled by mutableStateOf(storage.getBool("mdb_letterboxd", false))
    var mdblistTmdbEnabled by mutableStateOf(storage.getBool("mdb_tmdb", false))
    var mdblistTraktEnabled by mutableStateOf(storage.getBool("mdb_trakt", false))
    var mdblistAvgEnabled by mutableStateOf(storage.getBool("mdb_avg", false))
    var mdblistDigitalEnabled by mutableStateOf(storage.getBool("mdb_digital", false))
    var mdblistListsEnabled by mutableStateOf(storage.getBool("mdb_lists", true))
    val heroSourceRowKeys = mutableStateListOf<String>().apply {
        val saved = storage.getString("hero_source_keys", "")
        if (saved.isNotBlank()) {
            addAll(saved.split(",").map { it.trim() }.filter { it.isNotBlank() }.take(2))
        }
    }
    var cleanRowTitles by mutableStateOf(storage.getBool("clean_row_titles", true))
    var pillButtons by mutableStateOf(storage.getBool("pill_buttons", true))
    var showDots by mutableStateOf(storage.getBool("show_dots", true))
    var showCwRow by mutableStateOf(storage.getBool("show_cw_row", true))
    var showCwTime by mutableStateOf(storage.getBool("show_cw_time", true))
    var showCwBar by mutableStateOf(storage.getBool("show_cw_bar", true))
    var rowStyle by mutableStateOf(savedRowStyle())
    private fun savedRowStyle() = RowStyle.entries.firstOrNull { it.name == storage.getString("row_style", "") } ?: RowStyle.NAMED
    var posterSize by mutableStateOf(savedPosterSize())
    // "poster_size", used up to 1.5, was saved as Large together with any other setting, so it says nothing about a choice.
    private fun savedPosterSize() = PosterSize.entries.firstOrNull { it.name == storage.getString("poster_size_2", "") } ?: PosterSize.COMPACT
    var cardCorners by mutableStateOf(savedCardCorners())
    private fun savedCardCorners() = CardCorners.entries.firstOrNull { it.name == storage.getString("card_corners", "") } ?: CardCorners.SHARP
    /** The rating on each poster. Up to 1.6 this was the name and the year below it. */
    var showPosterMeta by mutableStateOf(storage.getBool("show_poster_meta", true))
    var showNavLabels by mutableStateOf(storage.getBool("show_nav_labels", false))
    var showLiveTv by mutableStateOf(storage.getBool("show_live_tv", true))
    /** Light vibration on tabs, saving and skipping. */
    var haptics by mutableStateOf(storage.getBool("haptics", true))
    var episodeAlerts by mutableStateOf(storage.getBool("episode_alerts", true))
    // Playback prefs (persisted)
    var hardwareDecoding by mutableStateOf(storage.getBool("hw_decode", true))
    var smartDownloads by mutableStateOf(storage.getBool("smart_downloads", false))
    var downloadsAtOnce by mutableIntStateOf(storage.getString("downloads_at_once", "3").toIntOrNull()?.coerceIn(1, 3) ?: 3)
    var downloadsWifiOnly by mutableStateOf(storage.getBool("downloads_wifi_only", false))
    /** Episodes nobody has seen yet show neither their picture nor their story. */
    var hideSpoilers by mutableStateOf(storage.getBool("hide_spoilers", false))
    var autoPlayNext by mutableStateOf(storage.getBool("auto_play_next", true))
    internal var streamRules by mutableStateOf(com.pova.ui.data.StreamRules.read(storage))
    var holdSpeed by mutableStateOf(storage.getBool("hold_speed", true))
    var tapSeconds by mutableIntStateOf(seekSeconds(storage.getString("tap_seconds", "10")))
    var brightnessSwipe by mutableStateOf(storage.getBool("brightness_swipe", true))
    var volumeSwipe by mutableStateOf(storage.getBool("volume_swipe", true))
    var skipIntroEnabled by mutableStateOf(storage.getBool("skip_intro", true))
    var moreIntros by mutableStateOf(storage.getBool("more_intros", true))
    var preferredAudioLang by mutableStateOf(storage.getString("pref_audio_lang", "auto"))
    var subtitleSizeLevel by mutableIntStateOf(storage.getString("sub_size_lvl", "1").toIntOrNull() ?: 1) // 0=S, 1=M, 2=L, 3=XL
    var subtitleBgMode by mutableIntStateOf(storage.getString("sub_bg_mode", "0").toIntOrNull() ?: 0) // 0=None, 1=Translucent, 2=Solid
    var subtitleEdgeMode by mutableIntStateOf(storage.getString("sub_edge_mode", "0").toIntOrNull() ?: 0) // 0=Outline, 1=Shadow, 2=None
    var defaultResizeMode by mutableIntStateOf(storage.getString("def_resize", "0").toIntOrNull() ?: 0) // 0=Fit, 1=Fill, 2=Zoom
    var defaultSpeedIdx by mutableIntStateOf(storage.getString("def_speed_idx", "1").toIntOrNull() ?: 1) // 1 = 1.0x
    // In-app updater state (GitHub Releases)
    var betaAccessEnabled by mutableStateOf(storage.getBool("beta_access", false))
    // User-customizable Home row visibility & order (persisted locally)
    val hiddenHomeRowKeys = mutableStateListOf<String>().apply {
        val raw = storage.getString("hidden_home_rows", "")
        if (raw.isNotBlank()) addAll(raw.split("\n").filter { it.isNotBlank() })
    }
    val homeRowOrder = mutableStateListOf<String>().apply {
        val raw = storage.getString("home_row_order", "")
        if (raw.isNotBlank()) addAll(raw.split("\n").filter { it.isNotBlank() })
    }

    fun isHomeRowVisible(key: String): Boolean = key !in hiddenHomeRowKeys

    fun toggleHomeRowVisible(key: String) {
        if (key in hiddenHomeRowKeys) hiddenHomeRowKeys.remove(key) else hiddenHomeRowKeys.add(key)
        storage.saveString("hidden_home_rows", hiddenHomeRowKeys.joinToString("\n"))
    }

    fun orderedHomeRowKeys(available: List<String>): List<String> {
        val existing = homeRowOrder.filter { it in available }.distinct()
        val remaining = available.filter { it !in existing }.distinct()
        return existing + remaining
    }

    fun moveHomeRow(key: String, delta: Int, available: List<String>) {
        val list = orderedHomeRowKeys(available).toMutableList()
        val idx = list.indexOf(key)
        val target = idx + delta
        if (idx < 0 || target !in list.indices) return
        val tmp = list[idx]
        list[idx] = list[target]
        list[target] = tmp
        homeRowOrder.clear()
        homeRowOrder.addAll(list)
        storage.saveString("home_row_order", homeRowOrder.joinToString("\n"))
    }

    fun persistPrefs() {
        storage.saveString("top_ten_look", topTenLook.name)
        storage.saveString("look", look.name)
        storage.saveBool("liquid_glass", glassOn)
        storage.saveBool("christmas", christmas)
        storage.saveString("effects", effects.name)
        storage.saveString("glass_strength", glassStrength.toString())
        val hex = String.format("#%06X", 0xFFFFFF and accentColor.toArgb())
        storage.saveString("accent_hex", hex)
        storage.saveString("hero_style", heroStyle.name)
        storage.saveBool("show_hero", showHero)
        storage.saveBool("hero_cinematic_bg", heroCinematicBg)
        storage.saveBool("show_hero_rating", showHeroRating)
        storage.saveString("hero_source_keys", heroSourceRowKeys.joinToString(","))
        storage.saveBool("clean_row_titles", cleanRowTitles)
        storage.saveBool("pill_buttons", pillButtons)
        storage.saveBool("show_dots", showDots)
        storage.saveBool("show_cw_row", showCwRow)
        storage.saveBool("show_cw_time", showCwTime)
        storage.saveBool("show_cw_bar", showCwBar)
        storage.saveString("row_style", rowStyle.name)
        storage.saveString("poster_size_2", posterSize.name)
        storage.saveString("card_corners", cardCorners.name)
        storage.saveBool("show_poster_meta", showPosterMeta)
        storage.saveBool("show_nav_labels", showNavLabels)
        storage.saveBool("show_live_tv", showLiveTv)
        storage.saveBool("haptics", haptics)
        storage.saveBool("episode_alerts", episodeAlerts)
        storage.saveBool("hw_decode", hardwareDecoding)
        storage.saveBool("auto_play_next", autoPlayNext)
        storage.saveBool("smart_downloads", smartDownloads)
        storage.saveString("downloads_at_once", "$downloadsAtOnce")
        storage.saveBool("downloads_wifi_only", downloadsWifiOnly)
        storage.saveBool("hide_spoilers", hideSpoilers)
        streamRules.save(storage)
        storage.saveBool("hold_speed", holdSpeed)
        storage.saveString("tap_seconds", tapSeconds.toString())
        storage.saveBool("brightness_swipe", brightnessSwipe)
        storage.saveBool("volume_swipe", volumeSwipe)
        storage.saveBool("skip_intro", skipIntroEnabled)
        storage.saveBool("more_intros", moreIntros)
        storage.saveString("pref_audio_lang", preferredAudioLang)
        storage.saveString("sub_size_lvl", subtitleSizeLevel.toString())
        storage.saveString("sub_bg_mode", subtitleBgMode.toString())
        storage.saveString("sub_edge_mode", subtitleEdgeMode.toString())
        storage.saveString("def_resize", defaultResizeMode.toString())
        storage.saveString("def_speed_idx", defaultSpeedIdx.toString())
    }

    var artLanguage by mutableStateOf(storage.getString("art_language", "Automatic"))
    var appFont by mutableStateOf(com.pova.ui.theme.AppFont.of(storage.getString("app_font", "")))
        private set
    fun use(font: com.pova.ui.theme.AppFont) { appFont = font; storage.saveString("app_font", font.name) }
    /** The title of the row a search in Settings leads to; its page takes it. */
    var sought: String? = null
    var downloadAlerts by mutableStateOf(storage.getBool("download_alerts", true))

    fun resetSection(route: String) {
        when (route) {
            "appearance" -> {
                look = PovaLook.MIDNIGHT
                glassOn = false
                christmas = false
                effects = Effects.AUTOMATIC
                glassStrength = 1f
                accentColor = Color(0xFF48B861)
                use(com.pova.ui.theme.AppFont.ORIGINAL)
                artLanguage = "Automatic"
                storage.saveString("art_language", artLanguage)
                storage.saveString("language", "en")
            }
            "playback" -> {
                holdSpeed = true
                tapSeconds = 10
                brightnessSwipe = true
                volumeSwipe = true
                hardwareDecoding = true
                smartDownloads = false
                autoPlayNext = true
                skipIntroEnabled = true
                moreIntros = true
                preferredAudioLang = "auto"
                defaultResizeMode = 0
                defaultSpeedIdx = 1
                downloadAlerts = true
                storage.saveBool("download_alerts", true)
            }
            "subtitles" -> {
                subtitleSizeLevel = 1
                subtitleBgMode = 0
                subtitleEdgeMode = 0
            }
        }
    }

    fun resetLayout() {
        heroStyle = HeroStyle.DEFAULT
        showHero = true
        heroCinematicBg = true
        showHeroRating = true
        heroSourceRowKeys.clear()
        cleanRowTitles = true
        pillButtons = true
        showDots = true
        showCwRow = true
        showCwTime = true
        showCwBar = true
        rowStyle = RowStyle.NAMED
        posterSize = PosterSize.COMPACT
        cardCorners = CardCorners.SHARP
        showPosterMeta = true
        showNavLabels = false
        topTenLook = TopTenLook.WIDE
        persistPrefs()
        toastMessage = "Layout is back to how it was"
    }

    fun saveIntegrationPrefs() {
        storage.saveBool("tmdb_master_on", tmdbMasterEnabled)
        storage.saveBool("tmdb_daily_chart", tmdbDailyChartEnabled)
        storage.saveBool("tmdb_hero_filters_on", tmdbHeroFiltersEnabled)
        storage.saveBool("tmdb_artwork_on", tmdbArtworkEnabled)
        storage.saveBool("tmdb_similar_on", tmdbSimilarEnabled)
        storage.saveBool("tmdb_collections_on", tmdbCollectionsEnabled)
        storage.saveBool("tmdb_providers_on", tmdbProvidersEnabled)
        storage.saveBool("tmdb_ep_stills_on", tmdbEpisodeStillsEnabled)
        storage.saveBool("tmdb_rating_map_on", tmdbRatingMapEnabled)
        storage.saveBool("tmdb_streaming_on", tmdbStreamingEnabled)
        storage.saveString("watch_country", watchCountry)
        storage.saveString("top_ten_kind", topTenKind.name)
        storage.saveBool("top_ten_week", topTenWeek)
        storage.saveBool("top_ten_here", topTenHere)
        storage.saveString("streaming_services", pickedServices.entries.joinToString("\n") { it.key + if (it.value) "=1" else "=0" })
        storage.saveString(com.pova.ui.data.OptionalMedia.KEY, fanKey)
        storage.saveBool("fanart_on", fanOn)
        storage.saveBool("anime_airing", airing)
        storage.saveString(com.pova.ui.data.Omdb.KEY, omdbKey)
        storage.saveBool("omdb_on", omdbEnabled)
        storage.saveBool("mdb_master_on", mdblistMasterEnabled)
        storage.saveString("mdblist_api_key", mdblistApiKey)
        storage.saveBool("mdb_imdb", mdblistImdbEnabled)
        storage.saveBool("mdb_rt", mdblistRtEnabled)
        storage.saveBool("mdb_popcorn", mdblistPopcornEnabled)
        storage.saveBool("mdb_metacritic", mdblistMetacriticEnabled)
        storage.saveBool("mdb_letterboxd", mdblistLetterboxdEnabled)
        storage.saveBool("mdb_tmdb", mdblistTmdbEnabled)
        storage.saveBool("mdb_trakt", mdblistTraktEnabled)
        storage.saveBool("mdb_avg", mdblistAvgEnabled)
        storage.saveBool("mdb_digital", mdblistDigitalEnabled)
        storage.saveBool("mdb_lists", mdblistListsEnabled)
        storage.saveBool("beta_access", betaAccessEnabled)
    }

    fun reload() {
        fanKey = storage.getString(com.pova.ui.data.OptionalMedia.KEY, "")
        fanOn = storage.getBool("fanart_on", false)
        airing = storage.getBool("anime_airing", false)
        artLanguage = storage.getString("art_language", "Automatic")
        appFont = com.pova.ui.theme.AppFont.of(storage.getString("app_font", ""))
        downloadAlerts = storage.getBool("download_alerts", true)
        look = savedLook()
        glassOn = storage.getBool("liquid_glass", false)
        christmas = storage.getBool("christmas", false)
        effects = savedEffects()
        glassStrength = savedStrength()
        accentColor = runCatching { Color(android.graphics.Color.parseColor(storage.getString("accent_hex", "#48B861"))) }.getOrDefault(Color(0xFF48B861))
        heroStyle = runCatching { HeroStyle.valueOf(storage.getString("hero_style", HeroStyle.DEFAULT.name)) }.getOrDefault(HeroStyle.DEFAULT)
        showHero = storage.getBool("show_hero", true)
        heroCinematicBg = storage.getBool("hero_cinematic_bg", true)
        showHeroRating = storage.getBool("show_hero_rating", true)
        tmdbFilters = TmdbFilters.decode(storage.getString(TmdbFilters.key, ""))
        heroTmdbFiltersRaw = storage.getString("hero_tmdb_filters", "")
        tmdbMasterEnabled = storage.getBool("tmdb_master_on", true)
        tmdbDailyChartEnabled = storage.getBool("tmdb_daily_chart", true)
        tmdbHeroFiltersEnabled = storage.getBool("tmdb_hero_filters_on", true)
        tmdbArtworkEnabled = storage.getBool("tmdb_artwork_on", true)
        tmdbSimilarEnabled = storage.getBool("tmdb_similar_on", true)
        tmdbCollectionsEnabled = storage.getBool("tmdb_collections_on", true)
        tmdbProvidersEnabled = storage.getBool("tmdb_providers_on", true)
        tmdbEpisodeStillsEnabled = storage.getBool("tmdb_ep_stills_on", true)
        tmdbRatingMapEnabled = storage.getBool("tmdb_rating_map_on", true)
        tmdbStreamingEnabled = storage.getBool("tmdb_streaming_on", true)
        watchCountry = storage.getString("watch_country", "")
        topTenLook = savedTopTenLook()
        topTenKind = savedTopTenKind()
        topTenWeek = storage.getBool("top_ten_week", false)
        topTenHere = storage.getBool("top_ten_here", false)
        pickedServices = savedServices()
        omdbKey = storage.getString(com.pova.ui.data.Omdb.KEY, "")
        omdbEnabled = storage.getBool("omdb_on", false)
        mdblistMasterEnabled = storage.getBool("mdb_master_on", true)
        mdblistApiKey = storage.getString("mdblist_api_key", "")
        startScores()
        mdblistImdbEnabled = storage.getBool("mdb_imdb", true)
        mdblistRtEnabled = storage.getBool("mdb_rt", true)
        mdblistPopcornEnabled = storage.getBool("mdb_popcorn", true)
        mdblistMetacriticEnabled = storage.getBool("mdb_metacritic", false)
        mdblistLetterboxdEnabled = storage.getBool("mdb_letterboxd", false)
        mdblistTmdbEnabled = storage.getBool("mdb_tmdb", false)
        mdblistTraktEnabled = storage.getBool("mdb_trakt", false)
        mdblistAvgEnabled = storage.getBool("mdb_avg", false)
        mdblistDigitalEnabled = storage.getBool("mdb_digital", false)
        mdblistListsEnabled = storage.getBool("mdb_lists", true)
        betaAccessEnabled = storage.getBool("beta_access", false)
        heroSourceRowKeys.clear()
        val savedHeroKeys = storage.getString("hero_source_keys", "")
        if (savedHeroKeys.isNotBlank()) heroSourceRowKeys.addAll(savedHeroKeys.split(",").filter { it.isNotBlank() })
        cleanRowTitles = storage.getBool("clean_row_titles", true)
        pillButtons = storage.getBool("pill_buttons", true)
        showDots = storage.getBool("show_dots", true)
        showCwRow = storage.getBool("show_cw_row", true)
        showCwTime = storage.getBool("show_cw_time", true)
        showCwBar = storage.getBool("show_cw_bar", true)
        rowStyle = savedRowStyle()
        posterSize = savedPosterSize()
        cardCorners = savedCardCorners()
        showPosterMeta = storage.getBool("show_poster_meta", true)
        showNavLabels = storage.getBool("show_nav_labels", false)
        showLiveTv = storage.getBool("show_live_tv", true)
        hardwareDecoding = storage.getBool("hw_decode", true)
        haptics = storage.getBool("haptics", true)
        episodeAlerts = storage.getBool("episode_alerts", true)
        autoPlayNext = storage.getBool("auto_play_next", true)
        smartDownloads = storage.getBool("smart_downloads", false)
        downloadsAtOnce = storage.getString("downloads_at_once", "3").toIntOrNull()?.coerceIn(1, 3) ?: 3
        downloadsWifiOnly = storage.getBool("downloads_wifi_only", false)
        hideSpoilers = storage.getBool("hide_spoilers", false)
        streamRules = com.pova.ui.data.StreamRules.read(storage)
        holdSpeed = storage.getBool("hold_speed", true)
        tapSeconds = seekSeconds(storage.getString("tap_seconds", "10"))
        brightnessSwipe = storage.getBool("brightness_swipe", true)
        volumeSwipe = storage.getBool("volume_swipe", true)
        skipIntroEnabled = storage.getBool("skip_intro", true)
        moreIntros = storage.getBool("more_intros", true)
        preferredAudioLang = storage.getString("pref_audio_lang", "auto")
        subtitleSizeLevel = storage.getString("sub_size_lvl", "1").toIntOrNull() ?: 1
        subtitleBgMode = storage.getString("sub_bg_mode", "0").toIntOrNull() ?: 0
        subtitleEdgeMode = storage.getString("sub_edge_mode", "0").toIntOrNull() ?: 0
        defaultResizeMode = storage.getString("def_resize", "0").toIntOrNull() ?: 0
        defaultSpeedIdx = storage.getString("def_speed_idx", "1").toIntOrNull() ?: 1
        hiddenHomeRowKeys.clear()
        val rawHidden = storage.getString("hidden_home_rows", "")
        if (rawHidden.isNotBlank()) hiddenHomeRowKeys.addAll(rawHidden.split("\n").filter { it.isNotBlank() })
        homeRowOrder.clear()
        val rawOrder = storage.getString("home_row_order", "")
        if (rawOrder.isNotBlank()) homeRowOrder.addAll(rawOrder.split("\n").filter { it.isNotBlank() })
    }
}
