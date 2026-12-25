package com.pova.ui.data

import android.content.Context
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale

/** A series of films, such as a trilogy, in the order they came out. */
data class FilmSeries(val name: String, val films: List<CatalogItem>)

/** Where a title can be watched in one country. The names come from JustWatch through TMDB. */
data class WatchOffers(val stream: List<String>, val free: List<String>, val rent: List<String>, val buy: List<String>) {
    val isEmpty get() = stream.isEmpty() && free.isEmpty() && rent.isEmpty() && buy.isEmpty()
}

/** What TMDB adds to the page of one title. */
data class TitleExtras(val similar: List<CatalogItem> = emptyList(), val series: FilmSeries? = null, val offers: WatchOffers? = null)

/** Picture and story of one episode. */
data class EpisodeStill(val picture: String?, val story: String)

/** The most popular titles on one streaming service. */
data class ServiceChart(val id: Int, val name: String, val titles: List<CatalogItem>)

/** Asks TMDB, with the token the user entered in Extras. Every answer is kept on the phone by [Online]. */
class Tmdb(private val token: String, private val base: String = "https://api.themoviedb.org/3") {
    private suspend fun get(path: String, keep: Int = Online.DAY): JSONObject? = if (token.isBlank()) null else Online.json("$base/$path", token, keep)

    private fun kind(series: Boolean) = if (series) "tv" else "movie"

    private fun title(found: JSONObject, series: Boolean): CatalogItem? {
        val id = found.optLong("id")
        val name = found.optString(if (series) "name" else "title")
        if (id == 0L || name.isBlank() || found.optBoolean("adult")) return null
        fun picture(field: String, size: String) = found.optString(field).takeIf { it.startsWith("/") }?.let { "https://image.tmdb.org/t/p/$size$it" }
        val vote = found.optDouble("vote_average", 0.0)
        return CatalogItem(
            id = "$MARK$id", type = if (series) "series" else "movie", title = name,
            posterUrl = picture("poster_path", "w342"), backgroundUrl = picture("backdrop_path", "w780"),
            description = found.optString("overview"), year = found.optString(if (series) "first_air_date" else "release_date").take(4),
            rating = if (vote > 0) String.format(Locale.US, "%.1f", vote) else "",
            genres = found.optJSONArray("genre_ids")?.let { ids -> (0 until ids.length()).mapNotNull { GENRES[ids.optInt(it)] } }.orEmpty(),
            addonName = "TMDB", addonBaseUrl = "",
        )
    }

    /** Add-ons know titles by their IMDb number, so it is looked up once somebody opens one. */
    suspend fun withImdb(item: CatalogItem): CatalogItem {
        if (!item.id.startsWith(MARK)) return item
        val imdb = item.imdbKey ?: get("${kind(item.isSeries)}/${item.id.removePrefix(MARK)}/external_ids", 30 * Online.DAY)?.optString("imdb_id")
        return if (imdb != null && imdb.matches(IMDB)) item.copy(id = imdb, imdbKey = imdb) else item
    }

    private suspend fun numberOf(item: CatalogItem): Long? {
        if (item.id.startsWith(MARK)) return item.id.removePrefix(MARK).toLongOrNull()
        val imdb = listOfNotNull(item.imdbKey, item.id).firstOrNull { it.matches(IMDB) }
        if (imdb != null) get("find/$imdb?external_source=imdb_id", 30 * Online.DAY)
            ?.optJSONArray("${kind(item.isSeries)}_results").objects().firstOrNull()?.let { return it.optLong("id") }
        val words = URLEncoder.encode(item.title, "UTF-8")
        val year = item.year.take(4).takeIf { it.length == 4 } ?: return null
        val named = if (item.isSeries) "name" else "title"
        return get("search/${kind(item.isSeries)}?query=$words&${if (item.isSeries) "first_air_date_year" else "year"}=$year", 7 * Online.DAY)
            ?.optJSONArray("results").objects().firstOrNull { it.optString(named).equals(item.title, true) }?.optLong("id")
    }

    /** Similar titles, the other films of the series and where to watch, mostly from one answer. */
    suspend fun extras(item: CatalogItem, similar: Boolean, series: Boolean, country: String?): TitleExtras {
        if (!similar && !series && country == null) return TitleExtras()
        val number = numberOf(item) ?: return TitleExtras()
        val page = get("${kind(item.isSeries)}/$number?append_to_response=recommendations,similar,watch/providers") ?: return TitleExtras()
        fun titles(field: String) = page.optJSONObject(field)?.optJSONArray("results").objects().mapNotNull { title(it, item.isSeries) }
        val alike = if (!similar) emptyList() else titles("recommendations").ifEmpty { titles("similar") }.filter { it.posterUrl != null }.distinctBy { it.id }.take(15)
        val belongs = page.optJSONObject("belongs_to_collection")?.optLong("id")?.takeIf { series && it != 0L }
        val films = belongs?.let { id -> get("collection/$id", 7 * Online.DAY) }?.let { found ->
            val parts = found.optJSONArray("parts").objects().mapNotNull { title(it, false) }.filter { it.posterUrl != null }
                .sortedBy { it.year.ifBlank { "9999" } }
                .map { if (it.id == "$MARK$number") it.copy(id = item.id, imdbKey = item.imdbKey) else it }
            if (parts.size < 2) null else FilmSeries(found.optString("name"), parts)
        }
        val offers = country?.let { page.optJSONObject("watch/providers")?.optJSONObject("results")?.optJSONObject(it) }?.let { here ->
            fun names(field: String) = here.optJSONArray(field).objects().sortedBy { it.optInt("display_priority", 999) }
                .map { serviceName(it.optString("provider_name")) }.filter { it.isNotBlank() }.distinct()
            WatchOffers(names("flatrate"), (names("free") + names("ads")).distinct(), names("rent"), names("buy")).takeIf { !it.isEmpty }
        }
        return TitleExtras(alike, films, offers)
    }

    /** By episode number. */
    suspend fun season(item: CatalogItem, season: Int): Map<Int, EpisodeStill> {
        val number = numberOf(item) ?: return emptyMap()
        return get("tv/$number/season/$season")?.optJSONArray("episodes").objects().associate { found ->
            found.optInt("episode_number") to EpisodeStill(
                found.optString("still_path").takeIf { it.startsWith("/") }?.let { "https://image.tmdb.org/t/p/w300$it" }, found.optString("overview"),
            )
        }
    }

    /** Today's ten most popular films. One that add-ons cannot find is left out, and the next one moves up. */
    suspend fun daily(): List<CatalogItem> = coroutineScope {
        val films = get("trending/movie/day", 3 * Online.HOUR)?.optJSONArray("results").objects().mapNotNull { title(it, false) }.distinctBy { it.id }
        films.take(16).map { async { withImdb(it) } }.awaitAll().filter { it.imdbKey != null }.take(10)
    }

    /** What is popular on each streaming service of a country, the most used services first. */
    suspend fun streaming(country: String, most: Int = 8): List<ServiceChart> = coroutineScope {
        val known = get("watch/providers/movie?watch_region=$country", 7 * Online.DAY)?.optJSONArray("results").objects()
            .mapNotNull { found ->
                val name = found.optString("provider_name")
                if (SOLD_INSIDE.containsMatchIn(name)) return@mapNotNull null
                val place = found.optJSONObject("display_priorities")?.optInt(country, 999) ?: found.optInt("display_priority", 999)
                Triple(found.optInt("provider_id"), serviceName(name), place)
            }
            .filter { it.second in SUBSCRIPTIONS }.sortedBy { it.third }.distinctBy { it.second }.take(most)
        known.map { (id, name, _) ->
            async {
                val titles = listOf(false, true).flatMap { series ->
                    get("discover/${kind(series)}?with_watch_providers=$id&watch_region=$country&with_watch_monetization_types=flatrate&sort_by=popularity.desc")
                        ?.optJSONArray("results").objects().mapNotNull { found -> title(found, series)?.let { it to found.optDouble("popularity", 0.0) } }
                }
                ServiceChart(id, name, titles.filter { it.first.posterUrl != null }.sortedByDescending { it.second }.map { it.first }.distinctBy { it.type to it.id }.take(10))
            }
        }.awaitAll().filter { it.titles.size >= 3 }
    }

    companion object {
        /** Starts the id of a title that is only known by its TMDB number. */
        const val MARK = "tmdb:"
        private val IMDB = Regex("tt[0-9]+")
        private val SOLD_INSIDE = Regex("(?i)channel|with ads|premium")
        private val SUBSCRIPTIONS = setOf(
            "Netflix", "Prime Video", "JioHotstar", "Disney+", "Apple TV+", "Max", "Hulu", "Paramount+", "Peacock", "ZEE5", "SonyLIV", "Sun NXT", "aha",
            "Lionsgate Play", "Crunchyroll", "MUBI", "Hoichoi", "ManoramaMAX", "Sky Go", "NOW", "Canal+", "Stan", "Crave", "Viu", "Globoplay", "U-NEXT",
        )

        /** One short name for each service, however TMDB writes it at the moment. */
        internal fun serviceName(raw: String): String {
            val name = raw.trim()
            val low = name.lowercase()
            return when {
                "channel" in low -> name
                low.startsWith("netflix") -> "Netflix"
                low.startsWith("amazon prime") || low == "prime video" -> "Prime Video"
                "hotstar" in low -> "JioHotstar"
                low.startsWith("disney") -> "Disney+"
                low == "apple tv+" || low == "apple tv plus" -> "Apple TV+"
                low == "hbo max" || low == "max" -> "Max"
                low.startsWith("paramount") -> "Paramount+"
                low.startsWith("peacock") -> "Peacock"
                low == "zee5" -> "ZEE5"
                low == "sony liv" || low == "sonyliv" -> "SonyLIV"
                low == "sun nxt" || low == "sunnxt" -> "Sun NXT"
                low == "aha" -> "aha"
                else -> name
            }
        }

        private val GENRES = mapOf(
            28 to "Action", 12 to "Adventure", 16 to "Animation", 35 to "Comedy", 80 to "Crime", 99 to "Documentary", 18 to "Drama", 10751 to "Family",
            14 to "Fantasy", 36 to "History", 27 to "Horror", 10402 to "Music", 9648 to "Mystery", 10749 to "Romance", 878 to "Sci-Fi", 53 to "Thriller",
            10752 to "War", 37 to "Western", 10759 to "Action", 10762 to "Kids", 10764 to "Reality", 10765 to "Sci-Fi", 10766 to "Soap", 10768 to "War",
        )
    }
}

/** The countries JustWatch covers best. The phone's own one is chosen at the start. */
object WatchCountry {
    private val codes = listOf(
        "IN", "US", "GB", "CA", "AU", "NZ", "IE", "ZA", "AE", "SA", "SG", "MY", "ID", "PH", "TH", "JP", "KR", "HK", "TW", "DE", "AT", "CH", "FR", "BE", "NL",
        "ES", "PT", "IT", "SE", "NO", "DK", "FI", "PL", "CZ", "HU", "RO", "GR", "TR", "BR", "MX", "AR", "CL", "CO", "PE", "NG", "KE", "EG", "PK",
    )
    fun name(code: String): String = Locale("", code).getDisplayCountry(Locale.ENGLISH).ifBlank { code }
    val all: List<String> = codes.take(1) + codes.drop(1).sortedBy(::name)

    /** From the SIM card, then the network, then the language of the phone. No permission is needed for that. */
    fun ofPhone(context: Context): String {
        val phone = context.getSystemService(Context.TELEPHONY_SERVICE) as? android.telephony.TelephonyManager
        return listOf(phone?.simCountryIso, phone?.networkCountryIso, Locale.getDefault().country)
            .firstNotNullOfOrNull { found -> found?.uppercase(Locale.ROOT)?.takeIf { it in codes } } ?: "US"
    }
}
