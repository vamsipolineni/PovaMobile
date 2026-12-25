package com.pova.ui.data

private val suffix = Regex("""(?i)\s*(?:\[[^\]]*]|\((?:19|20)\d{2}\)|[–—-]\s*(?:netflix original|web-dl|full movie)|(?:480|720|1080|2160)p\b).*$""")
private val releaseYear = Regex("""\b(?:19|20)\d{2}\b""")
private val punctuation = Regex("""[^\p{L}\p{N}]+""")
// Titles are compared thousands of times, and their plain form never changes.
private val plain = java.util.concurrent.ConcurrentHashMap<String, String>()
private fun CatalogItem.nameKey() = plain.getOrPut(title) {
    if (plain.size > 12_000) plain.clear()
    title.lowercase().replace(suffix, "").replace(punctuation, " ").trim()
}.ifEmpty { id }
private fun CatalogItem.release() = releaseYear.find(year)?.value ?: releaseYear.find(title.substringAfter('(', ""))?.value
private fun CatalogItem.kind() = when (type.lowercase()) {
    "movie", "film" -> "movie"
    "show", "series" -> "series"
    "tv", "channel" -> "live"
    else -> ""
}

/** Each title once. Add-ons do send one twice, and a list on the screen that has the same thing twice closes the app. */
internal fun List<CatalogItem>.eachOnce(): List<CatalogItem> = distinctBy { it.type to it.id }

internal fun CatalogItem.sameTitle(other: CatalogItem): Boolean {
    if (id == other.id && type == other.type) return true
    if (nameKey() != other.nameKey()) return false
    if (kind() != other.kind() && (kind().isNotEmpty() && other.kind().isNotEmpty() || "live" in listOf(kind(), other.kind()))) return false
    if (id.startsWith("tt") && other.id.startsWith("tt") && id != other.id) return false
    return release() == null || other.release() == null || release() == other.release()
}

// Keep every provider ID on the card; a display title alone cannot resolve playback.
internal fun mergeTitles(items: List<CatalogItem>): List<CatalogItem> {
    val buckets = mutableMapOf<String, MutableList<Int>>()
    val rows = mutableListOf<MutableList<CatalogItem>>()
    val known = HashMap<Pair<String, String>, Int>()
    for (item in items.distinctBy { Triple(it.addonBaseUrl, it.type, it.id) }) {
        val slots = buckets.getOrPut(item.nameKey()) { mutableListOf() }
        // The same number is the same title, also when one add-on calls it something else.
        val slot = known[item.type to item.id] ?: slots.firstOrNull { rows[it].all(item::sameTitle) }
        if (slot == null) {
            slots.add(rows.size)
            rows.add(mutableListOf(item))
        } else rows[slot].add(item)
        known.putIfAbsent(item.type to item.id, slot ?: rows.lastIndex)
    }
    return rows.map { group ->
        val first = group.first()
        if (group.size == 1) first else first.copy(
            alternatives = group.drop(1),
            genres = group.flatMap { it.genres }.distinct(),
            posterUrl = group.firstNotNullOfOrNull { it.posterUrl },
            year = group.firstOrNull { it.year.isNotBlank() }?.year.orEmpty(),
        )
    }
}

/** [sameTitle] for code outside this package that works through long lists. */
object TitleMatch {
    infix fun CatalogItem.same(other: CatalogItem) = sameTitle(other)
}
