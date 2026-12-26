package com.pova.ui.data

/** Where a title belongs in Discover. */
enum class Shelf { MOVIE, SERIES, TV_SHOW, LIVE, OTHER, /** A film or a show, but nobody said which. */ UNSURE }

private val studio = setOf("talk", "talk show", "talk-show", "reality", "reality tv", "reality-tv", "game show", "game-show", "news")
private val films = setOf("movie", "movies", "film")
private val drawn = setOf("anime", "animation")
private val notWatched = setOf("podcast", "podcasts", "book", "books", "audiobook", "music", "game", "games", "radio", "event", "events")
private val season = Regex("""(?i)\bseason\s*\d{1,2}\b|\bS\d{1,2}(?:\s*E\d{1,3})?\b""")
private val seasonOn = Regex("""(?i)[\s:(\[–—-]*(?:\bseason\s*\d{1,2}\b|\bS\d{1,2}(?:\s*E\d{1,3})?\b).*$""")
/** Films that only sound like a season. */
private val filmNames = Regex("""(?i)\b(?:open|hunting|silly|mating|killing) season\s*\d""")

/** "Dark Season 2" and "Harry Potter • S1" are shows, whatever an add-on calls them. */
internal fun namesSeason(title: String) = season.containsMatchIn(title) && !filmNames.containsMatchIn(title)
/** The name of the show alone, as catalogs know it. */
internal fun withoutSeason(title: String) = if (namesSeason(title)) title.replace(seasonOn, "").trimEnd(' ', '•', '·', '|', ',').ifBlank { title } else title

/**
 * Sorts titles onto shelves. Add-ons label some shows as films, so the label alone is not believed: the name, the genre and
 * what other add-ons call the same title count too. [all] is everything that is known at the moment.
 */
internal class Shelves(all: List<CatalogItem>, private val known: (CatalogItem) -> Boolean? = { null }) {
    private fun numbers(item: CatalogItem) = listOfNotNull(item.id, item.imdbKey).filter { it.startsWith("tt") }
    private fun name(item: CatalogItem) = foldedName(item.title.replace(seasonOn, ""))
    private fun year(item: CatalogItem) = item.year.take(4).toIntOrNull()

    private val shows = all.flatMap { listOf(it) + it.alternatives }.filter { it.isShow }
    private val showNumbers = shows.flatMap(::numbers).toSet()
    private val showNames = shows.groupBy(::name)

    fun of(item: CatalogItem): Shelf {
        val group = listOf(item) + item.alternatives
        val genres = group.flatMap { it.genres }.map { it.trim().lowercase() }.toSet()
        val inStudio = genres.any { it in studio } && genres.none { it in drawn }
        val named = namesSeason(item.title)
        return when {
            group.any { it.isShow || known(it) == true } || named -> if (inStudio) Shelf.TV_SHOW else Shelf.SERIES
            item.isLive -> Shelf.LIVE
            item.type.lowercase() in notWatched -> Shelf.OTHER
            // "News" alone is also what films about newspapers have.
            inStudio && genres.any { it in studio && it != "news" } && "documentary" !in genres -> Shelf.TV_SHOW
            isKnownShow(item) -> Shelf.SERIES
            group.any { it.type.lowercase() in films || known(it) == false } -> Shelf.MOVIE
            // "other" is not a film. Shows that were only called "other" stood among the films before.
            else -> Shelf.UNSURE
        }
    }

    /** Called a film here, but a show by another add-on. A film and a show can share a name, so number or year must agree. */
    private fun isKnownShow(item: CatalogItem): Boolean {
        val own = (listOf(item) + item.alternatives).flatMap(::numbers)
        if (own.isNotEmpty()) return own.any { it in showNumbers }
        val year = year(item) ?: return false
        return showNames[name(item)].orEmpty().any { year(it) == year }
    }
}
