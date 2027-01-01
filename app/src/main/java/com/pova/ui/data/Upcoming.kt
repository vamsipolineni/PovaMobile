package com.pova.ui.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** One episode of a saved show that is still to come. */
data class ComingUp(val showKey: String, val show: String, val posterUrl: String?, val season: Int, val episode: Int, val title: String, val day: String, /** When it is broadcast, where that is confirmed. Zero otherwise. */ val at: Long = 0L)

/** Shows that can have new episodes. Live channels cannot. */
/** Some add-ons send titles without a name that can be seen. */
val CatalogItem.hasName: Boolean get() = isName(title)
internal fun isName(text: String) = text.any { it.isLetterOrDigit() || it.category == CharCategory.MATH_SYMBOL || it.isSurrogate() }
val CatalogItem.isShow: Boolean get() = type.lowercase() in setOf("series", "show", "anime")

/** From [today] on, at most [perShow] episodes of each show, so a full season does not bury the rest. */
fun comingUp(show: CatalogItem, episodes: List<EpisodeItem>, today: String, perShow: Int = 12): List<ComingUp> =
    episodes.filter { it.season > 0 && (it.releaseDay ?: "") >= today }
        .sortedWith(compareBy({ it.releaseDay }, { it.season }, { it.episode })).take(perShow)
        .map { ComingUp("${show.type}:${show.id}", show.title, show.posterUrl ?: show.backgroundUrl, it.season, it.episode, it.title, it.releaseDay.orEmpty()) }

/** What it found, and how many shows did not answer. */
data class UpcomingResult(val episodes: List<ComingUp>, val failed: Int)

internal suspend fun loadUpcoming(shows: List<CatalogItem>, broadcast: suspend (CatalogItem) -> Broadcast? = { null }, fetch: suspend (CatalogItem) -> List<EpisodeItem>): UpcomingResult = coroutineScope {
    val day = LocalDate.now()
    val today = day.toString()
    val permits = Semaphore(4)
    val answers = shows.map { show ->
        async {
            permits.withPermit {
                try {
                    coroutineScope {
                        val next = async { kotlinx.coroutines.withTimeoutOrNull(10_000L) { broadcast(show) } }
                        val all = withTimeout(20_000L) { fetch(show) }
                        justOut(show, all, day) + withBroadcast(show, comingUp(show, all, today), next.await())
                    }
                } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                    null
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
            }
        }
    }.awaitAll()
    UpcomingResult(answers.filterNotNull().flatten().sortedWith(compareBy({ it.day }, { it.at }, { it.show }, { it.season }, { it.episode })), answers.count { it == null })
}

/** The calendar of one show with its confirmed broadcast: on the episode it belongs to, or as an entry of its own when the add-ons do not know that one yet. */
internal fun withBroadcast(show: CatalogItem, known: List<ComingUp>, next: Broadcast?, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): List<ComingUp> {
    next ?: return known
    val day = java.time.Instant.ofEpochMilli(next.at).atZone(zone).toLocalDate().toString()
    val place = known.indices.filter { known[it].episode == next.episode && (next.season == null || known[it].season == next.season) }.singleOrNull()
    if (place != null) return known.mapIndexed { i, one -> if (i == place) one.copy(day = day, at = next.at) else one }
    if (known.any { it.episode == next.episode && (next.season == null || it.season == next.season) }) return known
    val season = next.season ?: known.minOfOrNull { it.season } ?: 1
    return listOf(ComingUp("${show.type}:${show.id}", show.title, show.posterUrl ?: show.backgroundUrl, season, next.episode, "", day, next.at)) + known
}

fun encodeUpcoming(list: List<ComingUp>): String = JSONArray().apply {
    list.forEach {
        put(
            JSONObject().put("key", it.showKey).put("show", it.show).put("poster", it.posterUrl ?: "").put("s", it.season)
                .put("e", it.episode).put("title", it.title).put("day", it.day).apply { if (it.at > 0L) put("at", it.at) },
        )
    }
}.toString()

fun decodeUpcoming(raw: String): List<ComingUp> = runCatching {
    val rows = JSONArray(raw)
    List(rows.length()) { rows.getJSONObject(it) }.map {
        ComingUp(it.getString("key"), it.getString("show"), it.optString("poster").ifBlank { null }, it.getInt("s"), it.getInt("e"), it.optString("title"), it.getString("day"), it.optLong("at"))
    }
}.getOrDefault(emptyList())
