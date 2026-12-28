package com.pova.ui.model

import androidx.compose.ui.graphics.Color
import com.pova.ui.data.CatalogItem
import com.pova.ui.data.StreamSource

enum class HeroStyle(val label: String) {
    TOP_DECK("Top Deck"),
    FULL("Full screen");

    companion object { val DEFAULT = TOP_DECK }
}

/** How the Daily Top 10 looks. */
enum class TopTenLook(val label: String) {
    WIDE("Wide cards"),
    NUMBERS("Big numbers"),
}

/** How the films of a row on Home stand next to each other. */
enum class RowStyle(val label: String) {
    MIDDLE("Middle stands out"),
    NAMED("Side by side"),
    FRAMED("Framed in its colour"),
}

enum class PosterSize(val label: String, val widthDp: Int, val heightDp: Int) {
    COMPACT("Compact", 116, 171),
    STANDARD("Standard", 142, 209),
    LARGE("Large", 168, 248),
}

/** How round the cards are. Large cards are a little rounder than posters, a poster inside a frame a little less. */
enum class CardCorners(val label: String, val posterDp: Int, val largeDp: Int, val framedDp: Int) {
    SHARP("Sharp", 8, 12, 5),
    MEDIUM("Medium", 14, 18, 9),
    SOFT("Soft", 18, 24, 12),
}

enum class LaunchStyle(val label: String) {
    CINEMA_RIBBON("Cinema Ribbon"),
}

enum class MainTab(val label: String) {
    HOME("Home"),
    SEARCH("Search"),
    LIVE("Live"),
    LIBRARY("Library"),
    SETTINGS("Settings"),
}

data class UserProfile(
    val id: String,
    val name: String,
    val initial: String,
    val color: Color,
    /** Sees only what is meant for children, and needs the PIN to leave. */
    val kids: Boolean = false,
    /** The key of a drawn picture, the mark of their own photo, or nothing for the letter. */
    val picture: String = "",
)

/** A list someone made, such as "Weekend". */
data class OwnList(val id: String, val name: String)

/** Someone from the cast, and the title page they were opened from. */
data class ActorVisit(val member: com.pova.ui.data.CastMember, val from: CatalogItem?)

data class PlayerSession(
    val item: CatalogItem,
    val videoId: String,
    val episodeLabel: String,
    val stream: StreamSource,
)
