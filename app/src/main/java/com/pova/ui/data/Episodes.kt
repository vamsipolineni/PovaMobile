package com.pova.ui.data

import java.time.LocalDate

private val DAY = Regex("""\d{4}-\d{2}-\d{2}""")

/** The release day, or null when the add-on gives none. */
val EpisodeItem.releaseDay: String? get() = released.take(10).takeIf { DAY.matches(it) }

private val inOrder = compareBy<EpisodeItem>({ it.season }, { it.episode })

/** What follows [currentId]: the rest of its season, then the next one. Unreleased episodes and stray specials are left out. */
fun nextEpisode(episodes: List<EpisodeItem>, currentId: String, today: String = LocalDate.now().toString()): EpisodeItem? {
    val current = episodes.firstOrNull { it.id == currentId } ?: return null
    return episodes
        .filter { inOrder.compare(it, current) > 0 && (current.season != 0 || it.season == 0) }
        .minWithOrNull(inOrder)
        ?.takeIf { next -> next.releaseDay.let { it == null || it <= today } }
}

/** Episodes that came out after [since] and up to [today], newest last. Specials do not count. */
fun releasedSince(episodes: List<EpisodeItem>, since: String, today: String): List<EpisodeItem> =
    episodes.filter { ep -> ep.season > 0 && ep.releaseDay.let { it != null && it > since && it <= today } }.sortedWith(inOrder)

val EpisodeItem.label: String get() = "S$season E$episode · $title"

/** Where someone last watched from: enough to find a similar source for another episode. */
data class SourceTaste(val addonName: String, val name: String, val quality: SourceQuality)

fun StreamSource.taste() = SourceTaste(addonName, name, sourceFacts(this).quality)

/** The source closest to [taste]; between equals, the one the add-on listed first. */
fun closestSource(sources: List<StreamSource>, taste: SourceTaste?): StreamSource? {
    val playable = sources.filter { !it.url.isNullOrBlank() }
    if (taste == null) return playable.firstOrNull()
    return playable.maxByOrNull { it.likeness(taste) }
}

internal fun StreamSource.likeness(taste: SourceTaste?): Int = if (taste == null) 0 else
    (if (addonName == taste.addonName) 4 else 0) + (if (sourceFacts(this).quality == taste.quality) 3 else 0) + (if (name == taste.name) 1 else 0)

/** Every episode of [show] the add-ons know of, or Cinemeta when they know none. */
suspend fun episodesOf(context: android.content.Context, addons: List<InstalledAddon>, show: CatalogItem): List<EpisodeItem> {
    val meta = AddonRepository.fetchMeta(addons, show)
    return meta.episodes.ifEmpty { CinemetaEnricher.enrichFullMeta(context, meta).episodes }
}
