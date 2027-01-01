package com.pova.ui.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** The one thing worth saying about a show right now. [at] is only there for a confirmed broadcast. */
data class ShowBadge(val kind: Kind, val season: Int, val episode: Int, val day: String = "", val at: Long = 0L) {
    enum class Kind { NEW_EPISODE, NEW_SEASON, NEXT }
}

/** How long an episode counts as new. */
internal const val NEW_DAYS = 7L

private val overStatus = setOf("ended", "canceled", "cancelled", "completed", "finished")

/** When it came out, where the add-on says so to the hour. Midnight is only another way to write a day. */
private val EpisodeItem.releaseMoment: Long?
    get() = if ('T' !in released) null else runCatching { Instant.parse(released) }.getOrNull()?.takeIf { it.epochSecond % 86_400L != 0L }?.toEpochMilli()

/**
 * New episodes come first, then the next one. Only days that somebody published count. [seen] is about the profile that watches:
 * what it has watched is no longer new. [announced] is the next episode as TMDB knows it, for add-ons without days.
 */
internal fun showBadge(
    episodes: List<EpisodeItem>, next: Broadcast?, announced: EpisodeItem?, status: String, seen: (EpisodeItem) -> Boolean,
    now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault(),
): ShowBadge? {
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val todayText = today.toString()
    val oldest = today.minusDays(NEW_DAYS).toString()
    val coming = next?.takeIf { it.at > now }
    fun waits(ep: EpisodeItem) = (coming != null && ep.episode == coming.episode && (coming.season == null || ep.season == coming.season)) || (ep.releaseMoment ?: 0L) > now
    val fresh = episodes.filter { ep -> ep.season > 0 && ep.releaseDay.let { it != null && it > oldest && it <= todayText } && !waits(ep) && !seen(ep) }
    if (fresh.isNotEmpty()) {
        val latest = fresh.maxWith(compareBy({ it.season }, { it.episode }))
        val opens = fresh.any { ep -> ep.season > 1 && ep.season == latest.season && episodes.none { it.season == ep.season && it.episode < ep.episode } }
        return ShowBadge(if (opens) ShowBadge.Kind.NEW_SEASON else ShowBadge.Kind.NEW_EPISODE, latest.season, latest.episode, latest.releaseDay.orEmpty())
    }
    if (status.trim().lowercase() in overStatus) return null
    if (coming != null) return ShowBadge(ShowBadge.Kind.NEXT, coming.season ?: 0, coming.episode, Instant.ofEpochMilli(coming.at).atZone(zone).toLocalDate().toString(), coming.at)
    return (episodes + listOfNotNull(announced))
        .filter { ep -> ep.season > 0 && ep.releaseDay.let { it != null && (it > todayText || (it == todayText && waits(ep))) } }
        .minWithOrNull(compareBy({ it.releaseDay }, { it.season }, { it.episode }))
        ?.let { ShowBadge(ShowBadge.Kind.NEXT, it.season, it.episode, it.releaseDay.orEmpty()) }
}

/** The same from the calendar of the saved shows, so that nothing is asked for a poster. */
internal fun showBadge(show: CatalogItem, calendar: List<ComingUp>, seen: (EpisodeItem) -> Boolean, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): ShowBadge? {
    val own = calendar.filter { it.showKey == "${show.type}:${show.id}" }
    if (own.isEmpty()) return null
    val next = own.filter { it.at > now }.minByOrNull { it.at }?.let { Broadcast(it.episode, it.at, it.season) }
    // The calendar holds only a part of a season: whether an episode opens it shows its number.
    val episodes = own.map { EpisodeItem("${it.season}:${it.episode}", it.title, it.season, it.episode, thumbnail = null, overview = "", released = it.day) }
    val badge = showBadge(episodes, next, null, show.status, seen, now, zone) ?: return null
    return if (badge.kind == ShowBadge.Kind.NEW_SEASON && episodes.none { it.season == badge.season && it.episode == 1 }) badge.copy(kind = ShowBadge.Kind.NEW_EPISODE) else badge
}

/** What came out in the last days. The calendar keeps it for the badge. */
internal fun justOut(show: CatalogItem, episodes: List<EpisodeItem>, today: LocalDate): List<ComingUp> =
    releasedSince(episodes, today.minusDays(NEW_DAYS).toString(), today.minusDays(1).toString()).takeLast(12)
        .map { ComingUp("${show.type}:${show.id}", show.title, show.posterUrl ?: show.backgroundUrl, it.season, it.episode, it.title, it.releaseDay.orEmpty()) }
