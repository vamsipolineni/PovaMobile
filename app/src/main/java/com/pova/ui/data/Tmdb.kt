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

/** What TMDB knows about the making of a title. Whatever it does not say stays empty. */
data class TitleFacts(
    val originalTitle: String = "", val status: String = "", /** As 2026-05-12. */ val released: String = "", val runtime: String = "", val genres: List<String> = emptyList(),
    val countries: List<String> = emptyList(), val language: String = "", val seasons: Int = 0, val episodes: Int = 0,
    val creators: List<String> = emptyList(), val directors: List<String> = emptyList(), val writers: List<String> = emptyList(),
    val networks: List<String> = emptyList(), val studios: List<String> = emptyList(), val budget: Long = 0L, val revenue: Long = 0L,
    val cast: List<CastMember> = emptyList(), /** As it is written in the country, like 16+ or TV-MA. */ val age: String = "",
    val advisories: List<String> = emptyList(),
    /** The next episode with its day, when one is announced. */ val next: EpisodeItem? = null,
)

/** What TMDB adds to the page of one title. */
data class TitleExtras(
    val similar: List<CatalogItem> = emptyList(), val series: FilmSeries? = null, val offers: WatchOffers? = null,
    /** TMDB has this title. */
    val isKnown: Boolean = false,
    /** It has the title, but no service in the country does. */
    val isNowhere: Boolean = false,
    val facts: TitleFacts = TitleFacts(),
)

/** Picture and story of one episode. */
data class EpisodeStill(val picture: String?, val story: String, /** Out of ten; zero while nobody has voted. */ val score: Double = 0.0, val name: String = "", val day: String = "")

/** The most popular titles on one streaming service. */
data class ServiceChart(val id: Int, val name: String, val titles: List<CatalogItem>, val country: String = "")

/** A streaming service, and the country its chart comes from. [isUsual] ones are shown until somebody chooses. */
data class StreamingService(val id: Int, val name: String, val country: String, val isUsual: Boolean = false)

/** What the Daily Top 10 is made of. No [country] means the whole world. */
data class TopTen(val kind: Kind = Kind.MOVIES, val week: Boolean = false, val country: String = "") {
    enum class Kind(val label: String) { MOVIES("Movies"), SERIES("Series"), BOTH("Both") }
}

/** Asks TMDB, with the token the user entered in Extras. Every answer is kept on the phone by [Online]. */
class Tmdb(private val token: String, private val base: String = CinemetaEnricher.tmdbBase) {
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
            posterUrl = picture("poster_path", "w342"), backgroundUrl = picture("backdrop_path", "w1280"),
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

    /**
     * "movie" or "tv", and the number there. Add-ons call shows "anime", "show" or "other", so where TMDB knows better, that counts.
     * Null when it is not sure which title is meant.
     */
    private suspend fun placeOf(item: CatalogItem): Pair<String, Long>? {
        val kind = kind(item.isShow)
        if (item.id.startsWith(MARK)) return item.id.removePrefix(MARK).toLongOrNull()?.let { kind to it }
        val imdb = listOfNotNull(item.imdbKey, item.id).firstOrNull { it.matches(IMDB) }
        if (imdb != null) get("find/$imdb?external_source=imdb_id", 30 * Online.DAY)?.let { found ->
            for (each in listOf(kind, kind(!item.isShow))) found.optJSONArray("${each}_results").objects().firstOrNull()?.let { return each to it.optLong("id") }
        }
        val year = item.year.take(4).takeIf { it.length == 4 }
        // Without knowing whether it is a film or a show, the first film of that name and year may be another title.
        if (year != null && item.saysKind) {
            val words = URLEncoder.encode(item.title, "UTF-8")
            get("search/$kind?query=$words&${if (item.isShow) "first_air_date_year" else "year"}=$year", 7 * Online.DAY)?.optJSONArray("results").objects()
                .firstOrNull { it.optString(if (item.isShow) "name" else "title").equals(item.title, true) }?.let { return kind to it.optLong("id") }
        }
        return CinemetaEnricher.atTmdb(item, token)
    }

    /** Pictures without letters on them, and logos: English ones first, then those in the title's own language. */
    internal suspend fun tvdb(item: CatalogItem): Long? {
        val number = placeOf(item)?.takeIf { it.first == "tv" }?.second ?: return null
        return get("tv/$number/external_ids", 30 * Online.DAY)?.optLong("tvdb_id")?.takeIf { it > 0 }
    }

    suspend fun art(item: CatalogItem, preference: String = "Automatic"): TitleArt {
        if (token.isBlank() || item.isLive) return TitleArt()
        val (kind, number) = placeOf(item) ?: return TitleArt()
        val found = get("$kind/$number?append_to_response=images&include_image_language=$ART_LANGUAGES") ?: return TitleArt()
        val own = found.optString("original_language")
        val images = found.optJSONObject("images") ?: return TitleArt()
        fun language(picture: JSONObject) = if (picture.isNull("iso_639_1")) "" else picture.optString("iso_639_1")
        fun best(field: String) = images.optJSONArray(field).objects().filter { it.optString("file_path").startsWith("/") }.sortedByDescending { it.optDouble("vote_average", 0.0) }
        val wide = best("backdrops").firstOrNull { language(it).isEmpty() }
        val logos = best("logos")
        val priority = when (preference) {
            "Original" -> listOf(own, "en", "")
            "Text-free" -> listOf("", "en", own)
            else -> listOf("en", own, "")
        }
        val ordered = priority.distinct().mapNotNull { wanted -> logoPath(logos.filter { language(it) == wanted }) }
        return TitleArt(
            wide?.let { "https://image.tmdb.org/t/p/w1280${it.optString("file_path")}" },
            ordered.map { "https://image.tmdb.org/t/p/w500$it" },
            best("posters").firstOrNull { language(it).isEmpty() }?.let { "https://image.tmdb.org/t/p/w780${it.optString("file_path")}" },
        )
    }

    /** Similar titles, the other films of the series and where to watch, mostly from one answer. */
    suspend fun extras(item: CatalogItem, similar: Boolean, series: Boolean, country: String?): TitleExtras {
        if (!similar && !series && country == null) return TitleExtras()
        val (kind, number) = placeOf(item) ?: return TitleExtras()
        val show = kind == "tv"
        val page = get("$kind/$number?append_to_response=recommendations,similar,watch/providers,credits,${if (show) "content_ratings" else "release_dates"}") ?: return TitleExtras()
        fun titles(field: String) = page.optJSONObject(field)?.optJSONArray("results").objects().mapNotNull { title(it, show) }
        val alike = if (!similar) emptyList() else titles("recommendations").ifEmpty { titles("similar") }.filter { it.posterUrl != null }.distinctBy { it.id }.take(21)
        val belongs = page.optJSONObject("belongs_to_collection")?.optLong("id")?.takeIf { series && it != 0L }
        val films = belongs?.let { id -> get("collection/$id", 7 * Online.DAY) }?.let { found ->
            val parts = found.optJSONArray("parts").objects().mapNotNull { title(it, false) }.filter { it.posterUrl != null }
                .sortedBy { it.year.ifBlank { "9999" } }
                .map { if (it.id == "$MARK$number") it.copy(id = item.id, imdbKey = item.imdbKey) else it }
            if (parts.size < 2) null else FilmSeries(found.optString("name"), parts)
        }
        val everywhere = page.optJSONObject("watch/providers")?.optJSONObject("results")
        val offers = country?.let { everywhere?.optJSONObject(it) }?.let { here ->
            fun names(field: String) = here.optJSONArray(field).objects().sortedBy { it.optInt("display_priority", 999) }
                .map { serviceName(it.optString("provider_name")) }.filter { it.isNotBlank() }.distinct()
            WatchOffers(names("flatrate"), (names("free") + names("ads")).distinct(), names("rent"), names("buy")).takeIf { !it.isEmpty }
        }
        return TitleExtras(alike, films, offers, isKnown = true, isNowhere = country != null && everywhere != null && offers == null, facts = facts(page, country))
    }

    /** For whom a title is, in [country], or else in the United States, whose ratings are known almost everywhere. */
    internal fun descriptors(page: JSONObject, country: String?): List<String> {
        val places = (page.optJSONObject("content_ratings") ?: page.optJSONObject("release_dates"))
            ?.optJSONArray("results").objects()
        for (region in listOfNotNull(country, "US").distinct()) {
            val entry = places.firstOrNull { it.optString("iso_3166_1") == region } ?: continue
            val record = entry.optJSONArray("release_dates").objects()
                .firstOrNull { it.optString("certification").isNotBlank() } ?: entry
            if (record.optString("certification", record.optString("rating")) == age(page, country)) return advisoryTags(record)
        }
        return emptyList()
    }

    private fun age(page: JSONObject, country: String?): String {
        fun word(o: JSONObject, field: String) = if (o.isNull(field)) "" else o.optString(field).trim()
        val places = (page.optJSONObject("content_ratings") ?: page.optJSONObject("release_dates"))?.optJSONArray("results").objects()
        fun of(place: String) = places.firstOrNull { it.optString("iso_3166_1") == place }?.let { found ->
            word(found, "rating").ifEmpty { found.optJSONArray("release_dates").objects().firstNotNullOfOrNull { word(it, "certification").ifEmpty { null } }.orEmpty() }
        }.orEmpty().takeUnless { it.equals("NR", true) }.orEmpty()
        return listOfNotNull(country, "US").distinct().firstNotNullOfOrNull { of(it).ifEmpty { null } }.orEmpty()
    }

    private fun facts(page: JSONObject, country: String?): TitleFacts {
        fun word(field: String) = if (page.isNull(field)) "" else page.optString(field).trim()
        fun names(field: String) = page.optJSONArray(field).objects().map { it.optString("name").trim() }.filter { it.isNotEmpty() }.distinct()
        val credits = page.optJSONObject("credits")
        val crew = credits?.optJSONArray("crew").objects()
        fun people(vararg jobs: String) = crew.filter { it.optString("job") in jobs }.map { it.optString("name").trim() }.filter { it.isNotEmpty() }.distinct()
        val code = word("original_language")
        val minutes = page.optInt("runtime").takeIf { it > 0 } ?: page.optJSONArray("episode_run_time")?.optInt(0) ?: 0
        return TitleFacts(
            age = age(page, country),
            advisories = descriptors(page, country),
            next = page.optJSONObject("next_episode_to_air")?.let { found ->
                val day = found.optString("air_date").takeIf { it.length == 10 } ?: return@let null
                EpisodeItem("", if (found.isNull("name")) "" else found.optString("name"), found.optInt("season_number"), found.optInt("episode_number"), thumbnail = null, overview = "", released = day)
            },
            originalTitle = word("original_title").ifEmpty { word("original_name") }, status = word("status"),
            released = word("release_date").ifEmpty { word("first_air_date") }, runtime = if (minutes > 0) "$minutes min" else "", genres = names("genres"),
            countries = names("production_countries"), language = if (code.isEmpty() || code == "xx") "" else Locale(code).getDisplayLanguage(Locale.ENGLISH),
            seasons = page.optInt("number_of_seasons"), episodes = page.optInt("number_of_episodes"),
            creators = names("created_by"), directors = people("Director"), writers = people("Screenplay", "Writer", "Story"),
            networks = names("networks"), studios = names("production_companies"), budget = page.optLong("budget"), revenue = page.optLong("revenue"),
            cast = credits?.optJSONArray("cast").objects().mapNotNull { found ->
                val name = found.optString("name").trim()
                if (name.isEmpty()) null else CastMember(
                    name, if (found.isNull("character")) "" else found.optString("character").trim(),
                    found.optString("profile_path").takeIf { it.startsWith("/") }?.let { "https://image.tmdb.org/t/p/w185$it" },
                )
            },
        )
    }

    /** By episode number. */
    suspend fun season(item: CatalogItem, season: Int): Map<Int, EpisodeStill> {
        val number = placeOf(item)?.takeIf { it.first == "tv" }?.second ?: return emptyMap()
        return get("tv/$number/season/$season")?.optJSONArray("episodes").objects().associate { found ->
            found.optInt("episode_number") to EpisodeStill(
                found.optString("still_path").takeIf { it.startsWith("/") }?.let { "https://image.tmdb.org/t/p/w300$it" }, found.optString("overview"),
                if (found.optInt("vote_count") > 0) found.optDouble("vote_average", 0.0).coerceIn(0.0, 10.0) else 0.0,
                if (found.isNull("name")) "" else found.optString("name"), if (found.isNull("air_date")) "" else found.optString("air_date"),
            )
        }
    }

    private suspend fun popular(path: String, series: Boolean): List<Pair<CatalogItem, Double>> = get(path, 3 * Online.HOUR)?.optJSONArray("results").objects()
        .mapNotNull { found -> title(found, series)?.let { it to found.optDouble("popularity", 0.0) } }

    /** The ten most popular titles. One that add-ons cannot find is left out, and the next one moves up. */
    suspend fun daily(chart: TopTen = TopTen()): List<CatalogItem> = coroutineScope {
        val kinds = when (chart.kind) { TopTen.Kind.MOVIES -> listOf(false); TopTen.Kind.SERIES -> listOf(true); TopTen.Kind.BOTH -> listOf(false, true) }
        val found = kinds.map { series ->
            // Trends are only known for the whole world. For a country these are its own films and series, by how popular they are now.
            async { popular(if (chart.country.isEmpty()) "trending/${kind(series)}/${if (chart.week) "week" else "day"}" else "discover/${kind(series)}?with_origin_country=${chart.country}&sort_by=popularity.desc", series) }
        }.awaitAll()
        val titles = (if (found.size == 1) found[0] else found.flatten().sortedByDescending { it.second }).map { it.first }.distinctBy { it.type to it.id }
        titles.take(16).map { async { withImdb(it) } }.awaitAll().filter { it.imdbKey != null }.take(10)
    }

    private suspend fun servicesIn(country: String): List<StreamingService> = get("watch/providers/movie?watch_region=$country", 7 * Online.DAY)?.optJSONArray("results").objects()
        .mapNotNull { found ->
            val name = found.optString("provider_name")
            val id = found.optInt("provider_id")
            // The shop of Apple had the name that its service has now.
            if (SOLD_INSIDE.containsMatchIn(name) || id == APPLE_SHOP) return@mapNotNull null
            StreamingService(id, serviceName(name), country) to (found.optJSONObject("display_priorities")?.optInt(country, 999) ?: found.optInt("display_priority", 999))
        }
        .filter { it.first.name in SUBSCRIPTIONS }.sortedBy { it.second }.map { it.first }.distinctBy { it.name }

    /** What one can choose from: the services of a country, the most used first, and then large ones that are only elsewhere. */
    suspend fun services(country: String): List<StreamingService> = coroutineScope {
        val abroad = async { if (country == ELSEWHERE) emptyList() else servicesIn(ELSEWHERE) }
        val here = servicesIn(country)
        if (here.isEmpty()) return@coroutineScope emptyList()
        here.mapIndexed { place, service -> service.copy(isUsual = place < 8) } +
            abroad.await().filter { service -> service.name in FROM_ELSEWHERE && here.none { it.name == service.name } }
                .sortedBy { FROM_ELSEWHERE.indexOf(it.name) }.map { it.copy(isUsual = it.name in USUAL_FROM_ELSEWHERE) }
    }

    /** What is popular on each of these services. */
    suspend fun streaming(services: List<StreamingService>) = streaming(services, TmdbSelection.all)

    internal suspend fun streaming(services: List<StreamingService>, selection: TmdbSelection): List<ServiceChart> = coroutineScope {
        services.map { service ->
            async {
                val titles = listOf(false, true).flatMap { series ->
                    val path = "discover/${kind(series)}?with_watch_providers=${service.id}&watch_region=${service.country}&with_watch_monetization_types=flatrate&sort_by=popularity.desc"
                    get(selection.filters.query(path, series))?.optJSONArray("results").objects().mapNotNull { found ->
                        if (!selection.filters.matches(found, series)) return@mapNotNull null
                        title(found, series)?.let { it to found.optDouble("popularity", 0.0) }
                    }
                }
                val ranked = titles.filter { it.first.posterUrl != null }.sortedByDescending { it.second }
                    .map { it.first }.distinctBy { it.type to it.id }
                val picked = mutableListOf<CatalogItem>()
                for (item in ranked) {
                    if (selection.needsIds) {
                        val id = item.id.removePrefix(MARK).toIntOrNull() ?: continue
                        val imdb = Online.cachedImdb("$base/${kind(item.isSeries)}/$id/external_ids")
                        if (selection.hidden(item.isSeries, id, imdb)) continue
                    }
                    picked.add(item)
                    if (picked.size == 10) break
                }
                ServiceChart(service.id, service.name, picked, service.country)
            }
        }.awaitAll().filter { it.titles.size >= 3 }
    }

    companion object {
        /** The best of these logos. Some exist only as a drawing (SVG), which TMDB also gives as a PNG under the same name. */
        internal fun logoPath(sorted: List<JSONObject>): String? {
            val paths = sorted.map { it.optString("file_path") }.filter { it.startsWith("/") }
            return paths.firstOrNull { !it.endsWith(".svg", true) } ?: paths.firstOrNull()?.let { it.dropLast(4) + ".png" }
        }

        /** Starts the id of a title that is only known by its TMDB number. */
        const val MARK = "tmdb:"
        private val IMDB = Regex("tt[0-9]+")
        /** "null" is TMDB's word for pictures without letters. */
        internal const val ART_LANGUAGES = "en,null,hi,te,ta,ml,kn,bn,mr,pa,gu,ur,ja,ko,zh,th,id,tr,ar,fa,ru,uk,pl,cs,de,fr,es,pt,it,nl,sv,no,da,fi"
        private val SOLD_INSIDE = Regex("(?i)channel|with ads")
        private const val APPLE_SHOP = 2
        private const val ELSEWHERE = "US"
        private val FROM_ELSEWHERE = listOf("HBO Max", "Hulu", "Apple TV", "Disney+", "Paramount+", "Peacock")
        private val USUAL_FROM_ELSEWHERE = setOf("HBO Max", "Hulu", "Apple TV")
        private val SUBSCRIPTIONS = setOf(
            "Netflix", "Prime Video", "JioHotstar", "Disney+", "Apple TV", "HBO Max", "Hulu", "Paramount+", "Peacock", "ZEE5", "SonyLIV", "Sun NXT", "aha",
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
                low == "apple tv+" || low == "apple tv plus" || low == "apple tv" -> "Apple TV"
                low == "hbo max" || low == "max" -> "HBO Max"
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
            10752 to "War", 37 to "Western", 10759 to "Action", 10762 to "Kids", 10763 to "News", 10764 to "Reality", 10767 to "Talk Show", 10765 to "Sci-Fi", 10766 to "Soap", 10768 to "War",
        )
    }
}

/** Pictures for the page of a title. */
data class TitleArt(val wide: String? = null, val logos: List<String> = emptyList(), /** A poster without letters. */ val tall: String? = null) {
    /** TMDB says that this picture has no letters, whatever size it is asked for in. */
    fun isClean(url: String) = listOfNotNull(wide, tall).any { it.substringAfterLast('/') == url.substringAfterLast('/') }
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
