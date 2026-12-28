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
data class ComingUp(val showKey: String, val show: String, val posterUrl: String?, val season: Int, val episode: Int, val title: String, val day: String)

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

suspend fun loadUpcoming(shows: List<CatalogItem>, fetch: suspend (CatalogItem) -> List<EpisodeItem>): UpcomingResult = coroutineScope {
    val today = LocalDate.now().toString()
    val permits = Semaphore(4)
    val answers = shows.map { show ->
        async {
            permits.withPermit {
                try {
                    withTimeout(20_000L) { comingUp(show, fetch(show), today) }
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
    UpcomingResult(answers.filterNotNull().flatten().sortedWith(compareBy({ it.day }, { it.show }, { it.season }, { it.episode })), answers.count { it == null })
}

fun encodeUpcoming(list: List<ComingUp>): String = JSONArray().apply {
    list.forEach {
        put(
            JSONObject().put("key", it.showKey).put("show", it.show).put("poster", it.posterUrl ?: "").put("s", it.season)
                .put("e", it.episode).put("title", it.title).put("day", it.day),
        )
    }
}.toString()

fun decodeUpcoming(raw: String): List<ComingUp> = runCatching {
    val rows = JSONArray(raw)
    List(rows.length()) { rows.getJSONObject(it) }.map {
        ComingUp(it.getString("key"), it.getString("show"), it.optString("poster").ifBlank { null }, it.getInt("s"), it.getInt("e"), it.optString("title"), it.getString("day"))
    }
}.getOrDefault(emptyList())
