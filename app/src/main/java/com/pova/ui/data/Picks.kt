package com.pova.ui.data

import kotlin.random.Random

/** What someone feels like. A title fits when it has one of [genres] and none of [without]. */
enum class Mood(val label: String, val genres: Set<String>, val without: Set<String> = emptySet()) {
    LAUGH("Make me laugh", setOf("comedy"), setOf("horror", "thriller")),
    COSY("Something cosy", setOf("family", "animation", "romance", "music", "musical"), setOf("horror", "thriller", "crime", "war")),
    THRILL("Edge of my seat", setOf("thriller", "mystery", "crime")),
    ACTION("Big adventure", setOf("action", "adventure", "sci-fi", "science fiction", "fantasy")),
    LOVE("A love story", setOf("romance"), setOf("horror")),
    SCARE("Scare me", setOf("horror")),
    MOVE("Move me", setOf("drama"), setOf("horror", "action")),
    LEARN("Teach me something", setOf("documentary", "history", "biography")),
    ;

    fun fits(item: CatalogItem): Boolean {
        val own = item.genres.map { it.trim().lowercase() }
        return own.any { it in genres } && own.none { it in without }
    }
}

enum class TimeLeft(val label: String, val minutes: IntRange) {
    ANY("Any length", 0..Int.MAX_VALUE),
    SHORT("Under 1½ hours", 1..90),
    MEDIUM("Under 2 hours", 1..120),
    LONG("2 hours or more", 120..Int.MAX_VALUE),
}

private val hours = Regex("""(\d+)\s*h""", RegexOption.IGNORE_CASE)
private val minutes = Regex("""(\d+)\s*m""", RegexOption.IGNORE_CASE)

/** "1h 45m", "105 min" or "105" in minutes; null when it says nothing useful. */
fun runtimeMinutes(text: String): Int? {
    val h = hours.find(text)?.groupValues?.get(1)?.toIntOrNull()
    val m = minutes.find(text)?.groupValues?.get(1)?.toIntOrNull()
    val total = if (h != null || m != null) (h ?: 0) * 60 + (m ?: 0) else text.trim().toIntOrNull()
    return total?.takeIf { it > 0 }
}

/** A suggestion and why it was chosen. */
data class Pick(val item: CatalogItem, val reason: String)

/**
 * Chooses something to watch tonight: saved titles come up more often, then the kinds this person watches most,
 * then what is well rated. Finished titles and those in [skip] never come up.
 */
fun pickOne(
    candidates: List<CatalogItem>, saved: List<CatalogItem>, history: List<CatalogItem>,
    watchedKeys: Set<String>, skip: Set<String> = emptySet(), random: Random = Random.Default,
): Pick? {
    fun key(item: CatalogItem) = item.type + ":" + item.id
    val savedKeys = saved.map(::key).toSet()
    val seen = watchedKeys + history.map(::key) + skip
    val likes = history.flatMap { it.genres }.groupingBy { it }.eachCount()
    val most = (likes.values.maxOrNull() ?: 1).toFloat()
    val all = (saved + candidates).distinctBy(::key).filter { key(it) !in seen }
        // Many add-ons call their films "other", so what a title is counts and not only its label.
        .filter { it.hasName || key(it) in savedKeys }
        .let { all -> val shelves = Shelves(all); all.filter { shelves.of(it) !in setOf(Shelf.LIVE, Shelf.OTHER) } }
    // An empty card is no good idea, unless the add-ons have no pictures at all.
    val options = all.filter { !it.posterUrl.isNullOrBlank() || !it.backgroundUrl.isNullOrBlank() || key(it) in savedKeys }.ifEmpty { all }
    if (options.isEmpty()) return null
    fun liked(item: CatalogItem) = item.genres.maxByOrNull { likes[it] ?: 0 }?.takeIf { (likes[it] ?: 0) > 0 }
    val weights = options.map { item ->
        val rating = item.rating.toFloatOrNull() ?: 6f
        1f + (if (key(item) in savedKeys) 4f else 0f) + (liked(item)?.let { 3f * likes.getValue(it) / most } ?: 0f) + ((rating - 6f).coerceIn(0f, 3f))
    }
    var left = random.nextFloat() * weights.sum()
    val index = weights.indexOfFirst { left -= it; left <= 0f }.takeIf { it >= 0 } ?: options.lastIndex
    val item = options[index]
    val genre = liked(item)
    val reason = when {
        key(item) in savedKeys -> "You saved this one"
        genre != null -> "You often watch $genre"
        (item.rating.toFloatOrNull() ?: 0f) >= 7.5f -> "Rated ${item.rating} by viewers"
        else -> "Something new for you"
    }
    return Pick(item, reason)
}
