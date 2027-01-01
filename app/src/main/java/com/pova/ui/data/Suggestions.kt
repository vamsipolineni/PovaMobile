package com.pova.ui.data

/** The time, for everything that shows it. Tests stop it. */
internal object Clock { @Volatile var now: () -> Long = System::currentTimeMillis }

/** When a started title ends if it goes on now, at the [speed] it is played at. Null when its length is not known. */
internal fun finishesAt(item: CatalogItem, speed: Float, now: Long = Clock.now()): Long? {
    val left = item.durationMs - item.positionMs
    return if (item.durationMs <= 0L || left <= 0L || speed <= 0f) null else now + (left / speed).toLong()
}

private const val ROW = 10

/**
 * Titles of the same kinds as one that was watched, and that one. [hidden] ones never come up. Each [turn] shows others:
 * first for another title that was watched, then the next ones of each. Nothing is asked for it.
 */
internal fun becauseYouWatched(pool: List<CatalogItem>, history: List<CatalogItem>, marked: Set<String>, hidden: Set<String> = emptySet(), turn: Int = 0): Pair<CatalogItem, List<CatalogItem>>? {
    fun key(item: CatalogItem) = item.type + ":" + item.id
    val seen = (history + pool.filter { key(it) in marked }).distinctBy { it.type to it.id }
    fun related(seed: CatalogItem): List<CatalogItem> {
        val genres = seed.genres.ifEmpty { pool.find { it.sameTitle(seed) }?.genres.orEmpty() }.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
        if (genres.isEmpty()) return emptyList()
        return pool.mapNotNull { item ->
            val hits = item.genres.count { it.trim().lowercase() in genres }
            if (hits == 0 || key(item) in hidden || seen.any { it.sameTitle(item) }) null else item to (hits * 3 + if (item.type == seed.type) 1 else 0)
        }.sortedByDescending { it.second }.map { it.first }
    }
    // The first is enough as long as nobody asked for others.
    if (turn == 0) return seen.asSequence().mapNotNull { seed -> related(seed).take(ROW).takeIf { it.isNotEmpty() }?.let { seed to it } }.firstOrNull()
    val all = seen.take(12).mapNotNull { seed -> related(seed).takeIf { it.isNotEmpty() }?.let { seed to it } }
    if (all.isEmpty()) return null
    val (seed, titles) = all[turn % all.size]
    val pages = titles.chunked(ROW).let { if (it.size > 1 && it.last().size < 3) it.dropLast(1) else it }
    return seed to pages[turn / all.size % pages.size]
}

/** Titles for a mood out of what is on the phone already: what was not watched first, then what is rated best. */
internal fun moodTitles(mood: Mood, pool: List<CatalogItem>, marked: Set<String>, hidden: Set<String>): List<CatalogItem> =
    pool.filter { !it.isLive && it.hasName && !it.posterUrl.isNullOrBlank() && "${it.type}:${it.id}" !in hidden && mood.fits(it) }.eachOnce()
        .sortedWith(compareBy<CatalogItem> { "${it.type}:${it.id}" in marked }.thenByDescending { it.rating.toFloatOrNull() ?: 0f })
