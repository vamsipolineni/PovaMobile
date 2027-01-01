package com.pova.ui.data

/**
 * Watched episodes stand in the same list as watched titles, so that backups and accounts carry them along.
 * A title is "series:tt1", an episode "episode:series:tt1|2:5".
 */
internal object WatchedEpisodes {
    private const val MARK = "episode:"
    private val inLabel = Regex("""^S(\d+)\s*·?\s*E(\d+)\b.*""")

    fun isEpisode(key: String) = key.startsWith(MARK)

    private fun show(type: String, id: String) = "$MARK$type:${id.replace(',', '_').replace('\n', '_')}|"

    /** An add-on may learn the IMDb number of a show only later, so both names count. */
    fun shows(item: CatalogItem) = listOfNotNull(item.id, item.imdbKey?.ifBlank { null }).distinct().map { show(item.type, it) }

    fun key(item: CatalogItem, season: Int, episode: Int) = shows(item).first() + "$season:$episode"

    fun has(all: Set<String>, item: CatalogItem, season: Int, episode: Int) = shows(item).any { it + "$season:$episode" in all }

    fun any(all: Set<String>, item: CatalogItem) = shows(item).let { names -> all.any { key -> names.any(key::startsWith) } }

    /** Season and number of what was played, from its line or its id. */
    fun spot(videoId: String, label: String?): EpisodeSpot? =
        label?.let { inLabel.matchEntire(it.trim()) }?.destructured?.let { (s, e) -> runCatching { EpisodeSpot(s.toInt(), e.toInt()) }.getOrNull() } ?: episodeSpot(videoId)
}
