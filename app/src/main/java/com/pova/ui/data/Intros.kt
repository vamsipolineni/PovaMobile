package com.pova.ui.data

import org.json.JSONObject

/** Where an opening is, in milliseconds. */
data class IntroSpot(val startMs: Long, val endMs: Long)

/**
 * Where the opening of an episode is, from lists that viewers fill in: TheIntroDB for series and AniSkip for anime.
 * They are told the number of the title, the episode and its length, nothing about the person. Answers stay for a week.
 */
class Intros(
    private val series: String = "https://api.theintrodb.org/v4",
    private val anime: String = "https://api.aniskip.com/v2",
    private val numbers: AnimeNumbers = AnimeNumbers(),
) {
    /** Null when nobody has written it down, or when what they wrote cannot be true for this file. */
    suspend fun find(item: CatalogItem, videoId: String, spot: EpisodeSpot?, durationMs: Long): IntroSpot? {
        if (durationMs < SHORTEST || item.isLive) return null
        AnimeNumbers.own.matchEntire(videoId)?.destructured?.let { (site, id, episode) ->
            val number = episode.toIntOrNull() ?: return null
            return fromAniSkip(numbers.bySite(site, id, AnimeNumbers.MAL) ?: 0, number, durationMs)
        }
        val imdb = videoId.substringBefore(':').takeIf { it.matches(imdbNumber) } ?: item.imdbId ?: return null
        if (spot == null || spot.season < 1) return null
        fromTheIntroDb(imdb, spot, durationMs)?.let { return it }
        if (!item.mayBeAnime) return null
        return fromAniSkip(numbers.byImdb(imdb, spot.season, AnimeNumbers.MAL) ?: 0, spot.episode, durationMs)
    }

    private suspend fun fromTheIntroDb(imdb: String, spot: EpisodeSpot, durationMs: Long): IntroSpot? =
        Online.json("$series/media?imdb_id=$imdb&season=${spot.season}&episode=${spot.episode}&duration_ms=$durationMs", keep = WEEK)
            ?.optJSONArray("intro").objects().firstNotNullOfOrNull { believable(it.optLong("start_ms"), it.optLong("end_ms"), durationMs) }

    private suspend fun fromAniSkip(mal: Int, episode: Int, durationMs: Long): IntroSpot? {
        if (mal <= 0) return null
        val length = durationMs / 1000
        return Online.json("$anime/skip-times/$mal/$episode?types[]=op&types[]=mixed-op&episodeLength=$length", keep = WEEK)
            ?.optJSONArray("results").objects().filter { it.optString("skipType").endsWith("op") }
            // Another cut of the episode has its opening somewhere else.
            .filter { val other = it.optDouble("episodeLength", 0.0); other <= 0.0 || kotlin.math.abs(other - length) <= 20 }
            .firstNotNullOfOrNull { row ->
                val at = row.optJSONObject("interval") ?: JSONObject()
                believable((at.optDouble("startTime", 0.0) * 1000).toLong(), (at.optDouble("endTime", 0.0) * 1000).toLong(), durationMs)
            }
    }

    /** Anybody can write in these lists, so a button must not throw people into the middle of the story. */
    private fun believable(startMs: Long, endMs: Long, durationMs: Long): IntroSpot? =
        if (startMs >= 0 && endMs - startMs in 5_000L..240_000L && startMs < durationMs / 2 && endMs < durationMs) IntroSpot(startMs, endMs) else null

    private companion object {
        const val WEEK = 7 * Online.DAY
        const val SHORTEST = 180_000L
        val imdbNumber = Regex("tt[0-9]+")
    }
}
