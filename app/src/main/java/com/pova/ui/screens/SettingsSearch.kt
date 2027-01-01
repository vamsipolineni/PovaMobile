package com.pova.ui.screens

import com.pova.ui.data.Lang

/** A setting that can be searched. [title] is exactly what its row says, so that the page can scroll to it; [words] are other names people use. */
internal class SettingEntry(val title: String, val route: String, val page: String, val words: String = "", val whole: Boolean = false)

internal val settingEntries: List<SettingEntry> = buildList {
    fun page(route: String, name: String, words: String, vararg rows: Pair<String, String>) {
        add(SettingEntry(name, route, "Settings", words, whole = true))
        rows.forEach { (title, more) -> add(SettingEntry(title, route, name, more)) }
    }
    page("appearance", "Appearance", "theme look design style midnight artwork",
        "Liquid glass" to "transparent blur see-through", "Artwork language" to "logo poster text-free", "Language" to "Hindi Telugu English",
        "App font" to "letters typography rounded Inter Google Sans system", "Effects" to "animation speed battery light")
    page("layout", "Home & layout", "home screen design",
        "Hero" to "top cards style deck full", "Show hero" to "top banner", "Cinematic background" to "backdrop", "Rating on the cards" to "IMDb score", "Round buttons" to "pill", "Dots" to "indicator",
        "What the hero shows" to "source charts", "Edit Home rows" to "order move hide catalogs", "Continue Watching" to "resume row", "Show this row" to "Continue Watching hide", "Time left" to "remaining ends", "Progress line" to "bar",
        "Film rows" to "style framed named", "Poster size" to "big small cards", "Card corners" to "round shape", "Ratings" to "IMDb score poster", "Short row names" to "add-on name",
        "Anime airing schedules" to "AniList broadcast countdown", "Hide spoilers" to "blur episodes story", "Daily Top 10" to "numbers chart", "Names on the menu" to "navigation bar labels")
    page("playback", "Playback", "player video",
        "Hold for 2× speed" to "fast 2x gesture", "Double-tap to seek" to "skip seconds forward back 10", "Brightness swipe" to "gesture", "Volume swipe" to "gesture sound",
        "Downloads at once" to "queue parallel", "Download over Wi-Fi only" to "mobile data", "Download notifications" to "alerts", "Play next episode" to "autoplay automatic", "Skip intro button" to "opening",
        "Smart downloads" to "delete watched automatic", "Use the graphics chip" to "hardware decoder", "Sound language" to "audio dub", "Picture size" to "aspect ratio fit fill zoom", "Speed" to "default faster slower")
    page("subtitles", "Subtitles", "captions", "Text size" to "captions bigger font", "Background" to "captions box", "Edge" to "outline shadow", "Import subtitle font" to "TTF OTF captions")
    page("sorting", "Sources", "streams quality sorting", "Smart sorting" to "rank best stream")
    page("discovery", "Add-ons", "Stremio providers install manifest", "Add an add-on" to "install link address manifest", "Add-on health" to "slow failures response", "TV playlists" to "M3U live channels IPTV guide")
    for ((route, name, words) in listOf(
        Triple("tmdb", "TMDB", "key token artwork details integration"), Triple("mdblist", "MDBList", "key ratings lists integration"), Triple("opensubtitles", "OpenSubtitles", "key login subtitles integration"),
        Triple("fanart", "Fanart.tv", "key logos backgrounds integration"), Triple("omdb", "OMDb", "key ratings awards integration"),
    )) add(SettingEntry(name, route, "Add-ons", words, whole = true))
    page("account", "Library & stats", "saved watched hours statistics")
    page("profiles", "Profiles", "kids PIN lock photo people")
    page("year", "Your year", "statistics share card")
    page("login", "Account", "sign in Google email")
    page("sync", "Keep in sync", "Trakt SIMKL AniList scrobble")
    page("storage", "Storage", "clear cache space memory free", "Pictures" to "artwork posters logos cache", "Details and lists" to "metadata cache", "Subtitles" to "cache", "Downloads" to "offline films episodes")
    page("backup", "Backup & Restore", "export import save settings move phone", "Save a backup" to "export", "Protect with a password" to "encrypted API keys lock", "Restore" to "import")
    page("licences", "Licences", "open source TMDB")
}

/** Settings whose name, page or other words hold every word of [query], in the chosen language or in English. The best ones first. */
internal fun findSettings(query: String, all: List<SettingEntry> = settingEntries): List<SettingEntry> {
    fun plain(text: String) = text.lowercase().replace("-", "").replace("&", " ")
    val wanted = plain(query).split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (wanted.isEmpty()) return emptyList()
    fun starts(text: String, word: String) = text.startsWith(word) || " $word" in text
    return all.mapNotNull { entry ->
        val names = listOf(plain(Lang.t(entry.title)), plain(entry.title))
        val rest = names + plain(entry.words) + plain(Lang.t(entry.page)) + plain(entry.page)
        val rank = when {
            names.any { name -> name.startsWith(wanted.joinToString(" ")) } -> 0
            names.any { name -> wanted.all { starts(name, it) } } -> 1
            wanted.all { word -> rest.any { starts(it, word) } } -> 2
            wanted.all { word -> word.length > 2 && names.any { word in it } } -> 3
            else -> return@mapNotNull null
        }
        entry to rank
    }.sortedBy { (entry, rank) -> rank * 2 + if (entry.whole) 0 else 1 }.map { it.first }
}
