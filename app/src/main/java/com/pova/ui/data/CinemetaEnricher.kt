package com.pova.ui.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.text.Normalizer
import java.util.Locale

object CinemetaEnricher {
    /** Tests answer from a server of their own. */
    internal var base = "https://v3-cinemeta.strem.io"
    internal var tmdbBase = "https://api.themoviedb.org/3"
    // The second one: the first knew titles only by name, so it also kept facts of another title with that name.
    // The third one kept a title as unknown for a week when there was just no answer.
    internal const val PREFS_NAME = "pova_cinemeta_cache_4"
    private const val DAY_MS = 24L * 60L * 60L * 1000L
    private const val HIT_TTL_MS = 30L * DAY_MS
    private const val MISS_TTL_MS = 7L * DAY_MS

    private val gate = Semaphore(3)

    private val noiseRegex = Regex(
        "(?i)(\\[[^]]*]|\\([^)]*(hindi|tamil|telugu|malayalam|kannada|english|dual|audio|dubbed|4k|1080p|720p|480p|web|hdrip|bluray|cam|hdts|org|esub|hc)[^)]*\\)|\\b(4k|2160p|1080p|720p|480p|web-?dl|webrip|hdrip|bluray|brrip|hdtc|hdts|camrip|dual\\s*audio|hindi\\s*dubbed|full\\s*movie|esub|hc)\\b)",
    )
    private val yearRegex = Regex("[(\\[]\\s*(19[0-9]\\d|20[0-3]\\d)\\s*[)\\]]")

    private fun cleanTitleAndYear(raw: String): Pair<String, Int?> {
        val noNoise = withoutSeason(raw.replace(noiseRegex, " "))
        // Only in brackets: "2012" and "Blade Runner 2049" are names.
        val year = yearRegex.find(noNoise)?.groupValues?.get(1)?.toIntOrNull()
        val stripped = noNoise
            .replace(Regex("\\(\\s*(19[5-9]\\d|20[0-3]\\d)\\s*\\)"), " ")
            .replace(Regex("\\s*[-:|]+\\s*$"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        return (stripped.ifBlank { raw.trim() }) to year
    }

    private val accents = Regex("[\\u0300-\\u036f]+")
    private val notLetters = Regex("[^\\p{L}\\p{M}\\p{N}]+")

    private fun normalize(value: String): String {
        val decomposed = Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        // Every script keeps its letters. With only a to z left, all Telugu and Hindi names were the same empty one.
        return decomposed.replace(accents, "").replace(notLetters, " ").trim()
    }

    private suspend fun getJson(url: String): JSONObject? = Online.json(url)

    private data class CachedEntry(
        val ts: Long,
        val imdbId: String?,
        val type: String?,
        val year: String,
        val rating: String,
        val runtime: String,
        val description: String,
        val genres: List<String>,
        val logoUrl: String?,
        val backgroundUrl: String?,
    )

    /** The number is sure. Without one, a name belongs to several titles, so type and year are part of it. */
    private fun cacheKey(item: CatalogItem): String =
        "${item.type}:" + (imdbOf(item) ?: "${normalize(item.title)}:${yearOf(item) ?: ""}")

    private val imdb = Regex("tt[0-9]+")
    private fun imdbOf(item: CatalogItem) = listOfNotNull(item.id, item.imdbKey).firstOrNull { it.matches(imdb) }
    private fun yearOf(item: CatalogItem) = item.year.take(4).toIntOrNull() ?: cleanTitleAndYear(item.title).second

    /** The types a title can have at the catalogs it is looked up in. Only an unclear one is looked for in both. */
    private fun typesOf(item: CatalogItem) = if (namesSeason(item.title)) listOf("series") else when (item.type.lowercase(Locale.ROOT)) {
        "movie", "film" -> listOf("movie")
        "series", "show" -> listOf("series")
        "anime" -> listOf("series", "movie")
        else -> listOf("movie", "series")
    }

    private fun entryOf(found: JSONObject, id: String, type: String) = CachedEntry(
        ts = System.currentTimeMillis(),
        imdbId = id,
        type = type,
        year = found.optString("releaseInfo", found.optString("year", "")).take(9),
        rating = found.optString("imdbRating", ""),
        runtime = found.optString("runtime", ""),
        description = found.optString("description", ""),
        genres = found.optJSONArray("genres").toStringList().ifEmpty { found.optJSONArray("genre").toStringList() },
        logoUrl = found.optString("logo").takeIf { it.startsWith("http") } ?: "https://images.metahub.space/logo/large/$id/img",
        backgroundUrl = found.optString("background").takeIf { it.startsWith("http") } ?: "https://images.metahub.space/background/large/$id/img",
    )

    /** What the catalog says about a title whose number is known. No other title can come out of this. */
    private suspend fun meta(type: String, id: String): JSONObject? {
        val key = "$type/$id"
        return heroCache.get(key) ?: getJson("$base/meta/$key.json")?.optJSONObject("meta")?.also { heroCache.put(key, it) }
    }

    private suspend fun byNumber(item: CatalogItem, id: String): CachedEntry? {
        for (type in typesOf(item)) return entryOf(meta(type, id) ?: continue, id, type)
        return null
    }

    internal fun clear(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
        heroCache.evictAll(); tmdbSearchCache.evictAll(); tmdbDetailCache.evictAll()
    }

    private fun readCache(context: Context, key: String): CachedEntry? {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(key, null) ?: return null
        return try {
            val o = JSONObject(raw)
            val ts = o.optLong("ts", 0L)
            val imdbId = o.optString("imdbId").takeIf { it.isNotBlank() }
            val ttl = if (imdbId != null) HIT_TTL_MS else MISS_TTL_MS
            if (System.currentTimeMillis() - ts > ttl) return null
            CachedEntry(
                ts = ts,
                imdbId = imdbId,
                type = o.optString("type").takeIf { it.isNotBlank() },
                year = o.optString("year"),
                rating = o.optString("rating"),
                runtime = o.optString("runtime"),
                description = o.optString("description"),
                genres = o.optJSONArray("genres").toStringList(),
                logoUrl = o.optString("logoUrl").takeIf { it.isNotBlank() },
                backgroundUrl = o.optString("backgroundUrl").takeIf { it.isNotBlank() },
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun writeCache(context: Context, key: String, entry: CachedEntry) {
        val obj = JSONObject().apply {
            put("ts", entry.ts)
            put("imdbId", entry.imdbId ?: "")
            put("type", entry.type ?: "")
            put("year", entry.year)
            put("rating", entry.rating)
            put("runtime", entry.runtime)
            put("description", entry.description)
            put("genres", JSONArray(entry.genres))
            put("logoUrl", entry.logoUrl ?: "")
            put("backgroundUrl", entry.backgroundUrl ?: "")
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(key, obj.toString())
            .apply()
    }

    /** [onNoAnswer] runs when the catalog could not be asked, which does not mean that it lacks the title. */
    private suspend fun searchMatch(item: CatalogItem, onNoAnswer: () -> Unit): CachedEntry? {
        val (cleanName, _) = cleanTitleAndYear(item.title)
        if (cleanName.length < 2) return null
        val normTarget = normalize(cleanName)
        if (normTarget.isEmpty()) return null
        val encoded = URLEncoder.encode(cleanName, "UTF-8").replace("+", "%20")
        val named = typesOf(item).associateWith { type ->
            // Without an answer about one type, a title of the other type may be the wrong one.
            val metas = getJson("$base/catalog/$type/top/search=$encoded.json")?.optJSONArray("metas") ?: run { onNoAnswer(); return null }
            (0 until metas.length()).mapNotNull { metas.optJSONObject(it) }
                .filter { it.optString("id").matches(imdb) && normalize(it.optString("name")) == normTarget }.distinctBy { it.optString("id") }
        }
        val (type, place) = theOne(named.mapValues { (_, metas) -> metas.map { it.optString("releaseInfo", it.optString("year", "")).take(4).toIntOrNull() } }, yearOf(item), normTarget) ?: return null
        val found = named.getValue(type)[place]
        return entryOf(found, found.optString("id"), type)
    }

    /**
     * The one title that is meant, by type and place in its list. An add-on that does not say film or series gets an answer
     * only when no other title of either type could be meant: "King" is several films and a series.
     */
    internal fun theOne(years: Map<String, List<Int?>>, wanted: Int?, name: String, knowsAll: Boolean = false): Pair<String, Int>? {
        // One word is too little for a catalog that does not know every film. TMDB does, so a single answer there is enough.
        if (years.size > 1 && wanted == null && (years.values.sumOf { it.size } != 1 || (' ' !in name && !knowsAll))) return null
        return years.mapNotNull { (type, found) -> sameRelease(found, wanted, series = years.size == 1 && (type == "series" || type == "tv"))?.let { type to it } }.singleOrNull()
    }

    /**
     * Which of several titles with the same name and type is meant, by the years they came out. Null when that is not
     * sure: no picture is better than that of another film.
     */
    internal fun sameRelease(years: List<Int?>, wanted: Int?, series: Boolean): Int? {
        if (wanted == null) return if (years.size == 1) 0 else null
        years.indexOf(wanted).takeIf { it >= 0 }?.let { return it }
        // Catalogs differ by a year when a film came out late in some countries.
        years.indices.filter { place -> years[place]?.let { kotlin.math.abs(it - wanted) <= 1 } == true }.let { near -> if (near.isNotEmpty()) return near.singleOrNull() }
        // Some add-ons give the year of the newest season.
        return if (series && years.size == 1 && (years[0] ?: Int.MAX_VALUE) <= wanted) 0 else null
    }

    /** Enriches a catalog item with Cinemeta/MetaHub PNG logo, backdrop, year, rating, and genres. */
    suspend fun enrichItem(context: Context, item: CatalogItem, now: Boolean = false): CatalogItem {
        if (item.isLive) return item
        // Already has an IMDb tt* ID and logo — keep as-is
        if (item.id.startsWith("tt") && !item.logoUrl.isNullOrBlank() && item.rating.isNotBlank()) {
            return item
        }
        return withContext(Dispatchers.IO) {
            // The open page does not wait behind what Home is still looking up.
            (if (now) Semaphore(1) else gate).withPermit {
                val key = cacheKey(item)
                val cached = readCache(context, key)
                val entry = cached ?: run {
                    val number = imdbOf(item)
                    // No answer is not kept as "not there": the connection may be back soon.
                    var answered = true
                    val match = if (number != null) byNumber(item, number) ?: return@withPermit item else searchMatch(item) { answered = false }
                    if (!answered) return@withPermit item
                    val found = match ?: CachedEntry(
                        ts = System.currentTimeMillis(),
                        imdbId = null,
                        type = null,
                        year = "",
                        rating = "",
                        runtime = "",
                        description = "",
                        genres = emptyList(),
                        logoUrl = null,
                        backgroundUrl = null,
                    )
                    writeCache(context, key, found)
                    found
                }
                if (entry.imdbId == null) return@withPermit item
                val resolvedRating = if (item.addonName.equals("TMDB", true) && entry.rating.isNotBlank()) {
                    entry.rating
                } else {
                    item.rating.ifBlank { entry.rating }
                }
                val resolvedSource = if (item.addonName.equals("TMDB", true) && entry.rating.isNotBlank()) {
                    "TMDB·IMDb"
                } else {
                    item.addonName
                }
                item.copy(
                    logoUrl = item.logoUrl ?: entry.logoUrl,
                    backgroundUrl = entry.backgroundUrl ?: item.backgroundUrl,
                    year = item.year.ifBlank { entry.year },
                    rating = resolvedRating,
                    addonName = resolvedSource,
                    runtime = item.runtime.ifBlank { entry.runtime },
                    description = item.description.ifBlank { entry.description },
                    genres = item.genres.ifEmpty { entry.genres },
                )
            }
        }
    }

    /** Whether a title is a show, by its name. Null when both a film and a show, or nothing, have that name. */
    suspend fun isShowByName(item: CatalogItem, token: String): Boolean? = withContext(Dispatchers.IO) {
        atTmdb(item, token)?.let { return@withContext it.first == "tv" }
        val name = cleanTitleAndYear(item.title).first
        val plain = normalize(name)
        val year = yearOf(item)
        // One word alone is the name of many titles, and this catalog does not know them all.
        if (plain.length < 2 || (year == null && ' ' !in plain)) return@withContext null
        val encoded = URLEncoder.encode(name, "UTF-8").replace("+", "%20")
        val kinds = listOf("movie", "series").filter { type ->
            val metas = getJson("$base/catalog/$type/top/search=$encoded.json")?.optJSONArray("metas") ?: return@withContext null
            (0 until metas.length()).mapNotNull { metas.optJSONObject(it) }.any { found ->
                val came = found.optString("releaseInfo", found.optString("year", "")).take(4).toIntOrNull()
                normalize(found.optString("name")) == plain && (year == null || came == null || kotlin.math.abs(came - year) <= 1 || (type == "series" && came <= year))
            }
        }
        kinds.singleOrNull()?.let { it == "series" }
    }

    /** The IMDb number of a title whose add-on does not give one. With its type. Null unless it is sure which title is meant. */
    suspend fun sureNumber(context: Context, item: CatalogItem): Pair<String, String?>? {
        if (item.isLive) return null
        enrichItem(context, item, now = true)
        return withContext(Dispatchers.IO) { readCache(context, cacheKey(item))?.let { found -> found.imdbId?.let { it to found.type } } }
    }

    private val numbered = Regex("(?:episode|ep|e|chapter|part|day)? ?\\d+")
    private val everywhere = setOf("pilot", "finale", "the finale", "season finale", "the end", "the beginning", "trailer", "teaser")

    /** What tells titles of the same name apart: names of episodes that say something, and who plays in it or made it. */
    private class Clues(val episodes: Set<Triple<Int, Int, String>>, val people: Set<String>) {
        /** How many are the same. */
        infix fun with(other: Clues) = episodes.count { it in other.episodes } + people.count { it in other.people }
    }
    private fun clues(title: String, episodes: List<Triple<Int, Int, String>>, people: List<String>): Clues {
        val own = normalize(title)
        return Clues(
            episodes.map { (season, number, name) -> Triple(season, number, normalize(name)) }
                .filter { (_, _, name) -> name.length >= 4 && name != own && !name.matches(numbered) && name !in everywhere }.toSet(),
            people.map(::normalize).filter { ' ' in it }.toSet(),
        )
    }

    /** The one that has at least two things in common with the page, and clearly more than any other. */
    private fun <T> clearlyOne(scored: List<Pair<T, Int>>): T? {
        val best = scored.maxByOrNull { it.second }?.takeIf { it.second >= 2 } ?: return null
        return best.first.takeIf { scored.all { it === best || it.second * 2 < best.second } }
    }

    /**
     * The page with the number and year of its title, where the name alone leaves it open. "Criminal Justice" is a show from
     * India and one from Britain, and some add-ons do not give the year, but the names of the episodes and the cast tell which
     * one it is. The page comes back as it was when that is not sure.
     */
    suspend fun identified(page: FullMeta, token: String): FullMeta = withContext(Dispatchers.IO) {
        val item = page.typedItem()
        if (item.isLive || !item.hasName || imdbOf(item) != null) return@withContext page
        val name = cleanTitleAndYear(item.title).first
        val plain = normalize(name)
        val year = yearOf(item)
        val own = clues(
            item.title, page.episodes.map { Triple(it.season, it.episode, it.title.replace(Regex("^\\s*(?:S\\d+\\s*)?E?\\d+\\s*[.:·-]\\s*"), "")) },
            page.cast + page.castMembers.map { it.name } + page.director + page.writer,
        )
        if (plain.length < 2 || own.episodes.size + own.people.size < 2) return@withContext page
        fun fits(came: Int?, series: Boolean) = year == null || came == null || kotlin.math.abs(came - year) <= 1 || series && came <= year
        fun told(number: String?, came: Int?) = page.copy(item = page.item.copy(imdbKey = number ?: page.item.imdbKey, year = page.item.year.ifBlank { came?.toString().orEmpty() }))
        val encoded = URLEncoder.encode(name, "UTF-8").replace("+", "%20")

        fun cameOf(found: JSONObject) = found.optString("releaseInfo", found.optString("year", "")).take(4).toIntOrNull()
        val listed = typesOf(item).associateWith { type ->
            getJson("$base/catalog/$type/top/search=$encoded.json")?.optJSONArray("metas").objects()
                .filter { it.optString("id").matches(imdb) && normalize(it.optString("name")) == plain }.distinctBy { it.optString("id") }
        }
        // Found by name, type and year as ever.
        if (theOne(listed.mapValues { (_, all) -> all.map(::cameOf) }, year, plain) != null) return@withContext page
        val inCatalog = listed.flatMap { (type, all) -> all.filter { fits(cameOf(it), type == "series") }.map { type to it } }.take(6).map { (type, found) -> async {
            val full = meta(type, found.optString("id")) ?: return@async found to 0
            val episodes = full.optJSONArray("videos").objects().map { Triple(it.optInt("season"), it.optInt("episode", it.optInt("number")), it.optString("name", it.optString("title"))) }
            val people = listOf("cast", "director", "writer").flatMap { full.optJSONArray(it).toStringList() }
            found to (own with clues(item.title, episodes, people))
        } }.awaitAll()
        clearlyOne(inCatalog)?.let { return@withContext told(it.optString("id"), cameOf(it)) }

        if (token.isBlank()) return@withContext page
        val kinds = typesOf(item).map { if (it == "series") "tv" else "movie" }
        fun dateOf(found: JSONObject) = found.optString("release_date", found.optString("first_air_date", "")).take(4).toIntOrNull()
        val season = own.episodes.groupingBy { it.first }.eachCount().maxByOrNull { it.value }?.key ?: 1
        val atTmdb = Online.json("$tmdbBase/search/multi?query=$encoded&include_adult=false", token)?.optJSONArray("results").objects()
            .filter { it.optString("media_type") in kinds && normalize(it.optString("title", it.optString("name", ""))) == plain && fits(dateOf(it), it.optString("media_type") == "tv") }
            .take(6).map { found -> async {
                val kind = found.optString("media_type")
                val full = Online.json("$tmdbBase/$kind/${found.optLong("id")}?append_to_response=credits,external_ids${if (kind == "tv") ",season/$season" else ""}", token) ?: return@async Pair(found, null as String?) to 0
                val episodes = full.optJSONObject("season/$season")?.optJSONArray("episodes").objects().map { Triple(season, it.optInt("episode_number"), it.optString("name")) }
                val people = full.optJSONObject("credits").let { credits -> listOf("cast", "crew").flatMap { credits?.optJSONArray(it).objects() } }.map { it.optString("name") }
                Pair(found, full.optJSONObject("external_ids")?.optString("imdb_id")?.takeIf { it.matches(imdb) }) to (own with clues(item.title, episodes, people))
            } }.awaitAll()
        clearlyOne(atTmdb)?.let { (found, number) -> told(number, dateOf(found)) } ?: page
    }

    /** Whether a number belongs to a show, and its genres. Null when that is not sure. */
    suspend fun factsOf(number: String): Pair<Boolean, List<String>>? = withContext(Dispatchers.IO) {
        listOf("movie", "series").mapNotNull { type ->
            meta(type, number)?.takeIf { it.optString("name").isNotBlank() && it.optString("type", type) == type }
                ?.let { (type == "series") to it.optJSONArray("genres").toStringList().ifEmpty { it.optJSONArray("genre").toStringList() } }
        }.singleOrNull()
    }

    /** Popular titles of the same kind that share the most genres. Needs no key. */
    suspend fun sameGenres(page: FullMeta): List<CatalogItem> = withContext(Dispatchers.IO) {
        val own = page.item.genres.map { it.trim().lowercase(Locale.ROOT) }.toSet()
        // The rarer ones say more about a title than "Drama".
        val asked = LISTED_GENRES.filter { it.lowercase(Locale.ROOT) in own }.take(2)
        if (page.item.isLive || asked.isEmpty()) return@withContext emptyList()
        val type = if (page.tellsShow() == true) "series" else "movie"
        val number = imdbOf(page.item)
        asked.map { genre -> async { getJson("$base/catalog/$type/top/genre=$genre.json")?.optJSONArray("metas").objects() } }.awaitAll().flatten()
            .filter { it.optString("id").matches(imdb) && it.optString("id") != number && normalize(it.optString("name")).let { name -> name.isNotEmpty() && name != normalize(page.item.title) } }
            .distinctBy { it.optString("id") }
            .map { found ->
                val facts = entryOf(found, found.optString("id"), type)
                CatalogItem(
                    id = found.optString("id"), type = type, title = found.optString("name"), posterUrl = found.optString("poster").takeIf { it.startsWith("http") },
                    backgroundUrl = facts.backgroundUrl, logoUrl = facts.logoUrl, description = facts.description, year = facts.year, rating = facts.rating,
                    genres = facts.genres, addonName = "Cinemeta", addonBaseUrl = "", imdbKey = found.optString("id"),
                )
            }
            .filter { it.posterUrl != null }.sortedByDescending { other -> other.genres.count { it.lowercase(Locale.ROOT) in own } }.take(12)
    }

    /** The genres this catalog can be asked for, the most telling first. */
    private val LISTED_GENRES = listOf(
        "Animation", "Documentary", "Horror", "War", "Western", "Sport", "History", "Biography", "Sci-Fi", "Fantasy", "Mystery", "Romance", "Family",
        "Crime", "Thriller", "Adventure", "Comedy", "Action", "Drama",
    )

    private val heroCache = android.util.LruCache<String, JSONObject>(32)

    private val tmdbGenres = mapOf(
        28 to "Action", 12 to "Adventure", 16 to "Animation", 35 to "Comedy", 80 to "Crime",
        99 to "Documentary", 18 to "Drama", 10751 to "Family", 14 to "Fantasy", 36 to "History",
        27 to "Horror", 10402 to "Music", 9648 to "Mystery", 10749 to "Romance", 878 to "Sci-Fi",
        10770 to "TV Movie", 53 to "Thriller", 10752 to "War", 37 to "Western",
        10759 to "Action", 10762 to "Kids", 10763 to "News", 10764 to "Reality", 10767 to "Talk Show", 10765 to "Sci-Fi", 10768 to "War",
    )

    private val tmdbSearchCache = android.util.LruCache<String, JSONObject>(64)
    private val tmdbDetailCache = android.util.LruCache<String, JSONObject>(64)

    /** By number where there is one, or else by name, type and year together. */
    private suspend fun findAtTmdb(item: CatalogItem, name: String, plain: String, token: String): JSONObject? {
        val kinds = typesOf(item).map { if (it == "series") "tv" else "movie" }
        fun JSONObject.rows(field: String) = optJSONArray(field)?.let { rows -> (0 until rows.length()).mapNotNull { rows.optJSONObject(it) } }.orEmpty()
        val number = imdbOf(item)
        if (number != null) {
            val found = Online.json("$tmdbBase/find/$number?external_source=imdb_id", token) ?: return null
            for (kind in kinds) found.rows("${kind}_results").firstOrNull()?.let { return it.put("media_type", kind) }
            return null
        }
        val encoded = URLEncoder.encode(name, "UTF-8").replace("+", "%20")
        val results = Online.json("$tmdbBase/search/multi?query=$encoded&include_adult=false", token)?.rows("results") ?: return null
        // Many add-ons show the poster of TMDB. The same picture is the same film, whatever it is called.
        val poster = item.posterUrl?.takeIf { "tmdb.org/" in it }?.substringAfterLast('/')
        if (poster != null) results.firstOrNull { it.optString("media_type") in listOf("movie", "tv") && it.optString("poster_path").removePrefix("/") == poster }?.let { return it }
        val named = kinds.associateWith { kind -> results.filter { it.optString("media_type") == kind && normalize(it.optString("title", it.optString("name", ""))) == plain } }
        if (named.values.all { it.isEmpty() }) return byOtherName(item, results.filter { it.optString("media_type") in kinds }, plain, token)
        val (kind, place) = theOne(named.mapValues { (_, found) -> found.map { it.optString("release_date", it.optString("first_air_date", "")).take(4).toIntOrNull() } }, yearOf(item), plain, knowsAll = true) ?: return null
        return named.getValue(kind)[place]
    }

    /** Add-ons often use the name a film has in another country, or its working title. Sure only when TMDB lists that very name. */
    private suspend fun byOtherName(item: CatalogItem, results: List<JSONObject>, plain: String, token: String): JSONObject? {
        val year = yearOf(item)
        if (' ' !in plain && year == null) return null
        val meant = results.take(3).filter { found ->
            val kind = found.optString("media_type")
            val came = found.optString("release_date", found.optString("first_air_date", "")).take(4).toIntOrNull()
            if (year != null && came != null && kotlin.math.abs(came - year) > 1) return@filter false
            // "Epic" for "Epic: Part One" of the same year.
            if (year != null && came != null && normalize(found.optString("title", found.optString("name", "")).substringBefore(':')) == plain) return@filter true
            val names = Online.json("$tmdbBase/$kind/${found.optLong("id")}/alternative_titles", token)?.let { it.optJSONArray("titles") ?: it.optJSONArray("results") }
            names != null && (0 until names.length()).any { normalize(names.optJSONObject(it)?.optString("title").orEmpty()) == plain }
        }
        return meant.singleOrNull()
    }

    /** The kind ("movie" or "tv") and number TMDB has for a title, or null when that is not sure. */
    internal suspend fun atTmdb(item: CatalogItem, token: String): Pair<String, Long>? {
        val name = cleanTitleAndYear(item.title).first
        val plain = normalize(name)
        if (token.isBlank() || item.isLive || name.length < 2 || plain.isEmpty()) return null
        val found = tmdbSearchCache.get(cacheKey(item)) ?: findAtTmdb(item, name, plain, token)?.also { tmdbSearchCache.put(cacheKey(item), it) } ?: return null
        return found.optLong("id").takeIf { it > 0 }?.let { found.optString("media_type", "movie") to it }
    }

    private suspend fun enrichFromTmdbSearch(item: CatalogItem, token: String, pictures: Boolean): CatalogItem {
        if (token.isBlank()) return item
        if (item.isLive) return item
        val (cleanName, _) = cleanTitleAndYear(item.title)
        if (cleanName.length < 2) return item
        val normTarget = normalize(cleanName)
        if (normTarget.isEmpty()) return item
        val m = tmdbSearchCache.get(cacheKey(item)) ?: findAtTmdb(item, cleanName, normTarget, token)?.also { tmdbSearchCache.put(cacheKey(item), it) } ?: return item
        val tmdbId = m.optLong("id", 0L)
        val mediaType = m.optString("media_type", "movie")
        var backdrop = m.optString("backdrop_path").takeIf { it.startsWith("/") }?.let { "https://image.tmdb.org/t/p/w1280$it" }
        var logoUrl: String? = null
        var runtimeText = ""
        var statusText = ""
        val needImages = item.logoUrl.isNullOrBlank() || item.backgroundUrl.isNullOrBlank() || item.backgroundUrl == item.posterUrl
        val needDetails = item.runtime.isBlank() || item.status.isBlank()
        if (tmdbId > 0L && (needImages || needDetails)) {
            val detKey = "$mediaType/$tmdbId"
            val det = tmdbDetailCache.get(detKey) ?: run {
                Online.json("$tmdbBase/$mediaType/$tmdbId?append_to_response=images&include_image_language=${Tmdb.ART_LANGUAGES}", token)
                    ?.also { tmdbDetailCache.put(detKey, it) }
            }
            if (det != null) {
                val mins = det.optInt("runtime", 0)
                    .takeIf { it > 0 }
                    ?: det.optJSONArray("episode_run_time")?.optInt(0, 0)?.takeIf { it > 0 }
                if (mins != null && mins > 0) runtimeText = "$mins min"
                statusText = det.optString("status", "").trim().takeIf { it != "null" }.orEmpty()
                val imgRoot = det.optJSONObject("images")
                if (imgRoot != null) {
                    // English first, then the title's own language, then one without a language.
                    val own = det.optString("original_language")
                    fun language(picture: JSONObject) = if (picture.isNull("iso_639_1")) "" else picture.optString("iso_639_1")
                    val drawn = imgRoot.optJSONArray("logos").objects().sortedByDescending { it.optDouble("vote_average", 0.0) }
                    logoUrl = listOf("en", own, "").distinct().firstNotNullOfOrNull { wanted -> Tmdb.logoPath(drawn.filter { language(it) == wanted }) }?.let { "https://image.tmdb.org/t/p/w500$it" }
                    // Prefer top-rated textless backdrop (iso_639_1 == null)
                    val backs = imgRoot.optJSONArray("backdrops")
                    if (backs != null) {
                        var bestBackScore = -1.0
                        for (i in 0 until backs.length()) {
                            val b = backs.optJSONObject(i) ?: continue
                            val path = b.optString("file_path")
                            if (!path.startsWith("/") || language(b) !in listOf("en", own, "")) continue
                            val isTextless = b.isNull("iso_639_1") || b.optString("iso_639_1", "").isBlank() || b.optString("iso_639_1") == "null"
                            val score = b.optDouble("vote_average", 0.0) + if (isTextless) 10.0 else 0.0
                            if (score > bestBackScore) {
                                bestBackScore = score
                                backdrop = "https://image.tmdb.org/t/p/w1280$path"
                            }
                        }
                    }
                }
            }
        }
        val poster = m.optString("poster_path").takeIf { it.startsWith("/") }?.let { "https://image.tmdb.org/t/p/w780$it" }
        val year = m.optString("release_date", m.optString("first_air_date", "")).take(4)
        val rating = m.optDouble("vote_average", 0.0).takeIf { it > 0.0 }?.let { String.format(Locale.US, "%.1f", it) }.orEmpty()
        val genreIds = m.optJSONArray("genre_ids")
        val genres = buildList {
            if (genreIds != null) {
                for (i in 0 until genreIds.length()) {
                    tmdbGenres[genreIds.optInt(i)]?.let { add(it) }
                }
            }
        }.distinct()
        val resolvedType = when {
            item.type.equals("other", true) && mediaType == "tv" -> "series"
            item.type.equals("other", true) -> "movie"
            else -> item.type
        }
        return item.copy(
            type = resolvedType,
            backgroundUrl = backdrop.takeIf { pictures } ?: item.backgroundUrl?.takeIf { it.startsWith("http") },
            posterUrl = item.posterUrl?.takeIf { it.startsWith("http") } ?: poster.takeIf { pictures },
            logoUrl = logoUrl.takeIf { pictures } ?: item.logoUrl,
            year = item.year.ifBlank { year },
            runtime = item.runtime.ifBlank { runtimeText },
            status = item.status.ifBlank { statusText },
            rating = item.rating.ifBlank { rating },
            addonName = if (item.rating.isBlank() && rating.isNotBlank()) "TMDB" else item.addonName,
            description = item.description.ifBlank { m.optString("overview", "").trim() },
            genres = item.genres.ifEmpty { genres },
        )
    }

    private suspend fun enrichFromMdbList(item: CatalogItem, imdbId: String, apiKey: String): CatalogItem {
        if (apiKey.isBlank() || !imdbId.matches(Regex("tt[0-9]+"))) return item
        val mediaPath = if (item.isSeries) "show" else "movie"
        val json = getJson("https://api.mdblist.com/imdb/$mediaPath/$imdbId?apikey=${apiKey.trim()}") ?: return item
        var imdbRating = ""
        val ratings = json.optJSONArray("ratings")
        if (ratings != null) {
            for (i in 0 until ratings.length()) {
                val r = ratings.optJSONObject(i) ?: continue
                if (r.optString("source").equals("imdb", true)) {
                    val v = r.optDouble("value", 0.0)
                    if (v > 0.0) imdbRating = String.format(Locale.US, "%.1f", v)
                    break
                }
            }
        }
        val year = json.optInt("year", 0).takeIf { it in 1900..2035 }?.toString().orEmpty()
        val runtime = json.optInt("runtime", 0).takeIf { it > 0 }?.let { "$it min" }.orEmpty()
        val desc = json.optString("description", "").trim()
        val status = if (json.optString("released", "").isNotBlank()) "Released" else ""
        return item.copy(
            imdbKey = imdbId,
            rating = if (imdbRating.isNotBlank()) imdbRating else item.rating,
            addonName = if (imdbRating.isNotBlank() && item.addonName.equals("TMDB", true)) "TMDB·IMDb" else item.addonName,
            year = item.year.ifBlank { year },
            runtime = item.runtime.ifBlank { runtime },
            description = item.description.ifBlank { desc },
            status = item.status.ifBlank { status },
        )
    }

    suspend fun enrichHero(
        context: Context,
        item: CatalogItem,
        tmdbToken: String = "",
        mdblistApiKey: String = "",
        pictures: Boolean = true,
        now: Boolean = false,
    ): CatalogItem = withContext(Dispatchers.IO) {
        val found = lookUp(context, item, tmdbToken, mdblistApiKey, pictures, now)
        // Another picture would load again and give the whole app another colour while somebody is looking at it.
        val good = item.backgroundUrl?.takeIf { it.startsWith("http") && it != item.posterUrl }
        if (good != null) found.copy(backgroundUrl = good) else found
    }

    private suspend fun lookUp(context: Context, item: CatalogItem, tmdbToken: String, mdblistApiKey: String, pictures: Boolean, now: Boolean): CatalogItem {
        if (item.isLive) return item
        val base = enrichItem(context, item, now)
        val cachedEntry = readCache(context, cacheKey(item))
        val id = sequenceOf(item.id, item.imdbKey, cachedEntry?.imdbId)
            .filterNotNull().firstOrNull { it.matches(Regex("tt[0-9]+")) }
        val cinemetaDone = if (id != null) {
            val m = meta(cachedEntry?.type ?: typesOf(item).first(), id)
            if (m != null) {
                fun field(vararg keys: String) = keys.map { m.optString(it,"").trim() }
                    .firstOrNull { it.isNotBlank() && it != "null" }.orEmpty()
                val cinemetaRating = field("imdbRating")
                val isRawTmdb = base.addonName.equals("TMDB", true)
                val finalRating = if (isRawTmdb && cinemetaRating.isNotBlank()) cinemetaRating else base.rating.ifBlank { cinemetaRating }
                val finalSource = if (isRawTmdb && cinemetaRating.isNotBlank()) "TMDB·IMDb" else base.addonName
                base.copy(
                    imdbKey = id,
                    advisories = base.advisories.ifEmpty { advisoryTags(m) },
                    certification = base.certification.ifBlank { field("certification","rated","mpaRating") },
                    status = base.status.ifBlank { field("status") },
                    awards = base.awards.ifBlank { field("awards") },
                    language = base.language.ifBlank { field("language","originalLanguage") },
                    rating = finalRating,
                    addonName = finalSource,
                    year = field("releaseInfo").take(9).ifBlank { base.year },
                    description = base.description.ifBlank { field("description") },
                    runtime = base.runtime.ifBlank { field("runtime") },
                    genres = base.genres.ifEmpty { m.optJSONArray("genres").toStringList() },
                    backgroundUrl = base.backgroundUrl?.takeIf { it.startsWith("http") && it != base.posterUrl }
                        ?: field("background").takeIf { it.startsWith("https://") && it != base.posterUrl }
                        ?: base.backgroundUrl,
                    logoUrl = base.logoUrl?.takeIf { it.startsWith("http") && it != base.posterUrl }
                        ?: field("logo").takeIf { it.startsWith("https://") && it != base.posterUrl }
                        ?: base.logoUrl
                )
            } else base
        } else base
        // Fallback 1: TMDB search + transparent PNG logo + textless backdrop + runtime
        val needsFallback = cinemetaDone.year.isBlank() ||
            cinemetaDone.rating.isBlank() ||
            cinemetaDone.runtime.isBlank() ||
            cinemetaDone.status.isBlank() ||
            cinemetaDone.genres.isEmpty() ||
            cinemetaDone.description.isBlank() ||
            cinemetaDone.logoUrl.isNullOrBlank()
        val afterTmdb = if (needsFallback && tmdbToken.isNotBlank()) {
            enrichFromTmdbSearch(cinemetaDone, tmdbToken, pictures)
        } else cinemetaDone
        // Fallback 2: MDBList v2 enrichment when enabled and IMDb ID is known
        val finalImdbId = sequenceOf(afterTmdb.imdbKey, id, afterTmdb.id).filterNotNull().firstOrNull { it.matches(Regex("tt[0-9]+")) }
        return if (mdblistApiKey.isNotBlank() && finalImdbId != null && (afterTmdb.rating.isBlank() || afterTmdb.runtime.isBlank() || afterTmdb.addonName.equals("TMDB", true))) {
            enrichFromMdbList(afterTmdb, finalImdbId, mdblistApiKey)
        } else afterTmdb
    }

    /** Fetches richer Details metadata (cast, director, writer, runtime, synopsis) from Cinemeta when addon meta is sparse. */
    suspend fun enrichFullMeta(context: Context, base: FullMeta): FullMeta {
        val item = base.item
        if (item.isLive) return base
        return withContext(Dispatchers.IO) {
            val enrichedItem = enrichItem(context, item, now = true)
            val key = cacheKey(item)
            val cached = readCache(context, key)
            val ttId = if (item.id.startsWith("tt")) item.id else cached?.imdbId
            val metaType = cached?.type ?: typesOf(item).first()
            if (ttId.isNullOrBlank()) {
                return@withContext base.copy(item = enrichedItem)
            }
            // Asks through meta(): in here "base" is the page, not the address of the catalog.
            val m = meta(metaType, ttId) ?: return@withContext base.copy(item = enrichedItem)

            val genres = buildList {
                addAll(m.optJSONArray("genres").toStringList())
                if (isEmpty()) addAll(m.optJSONArray("genre").toStringList())
            }
            val cast = m.optJSONArray("cast").toStringList()
            val director = m.optJSONArray("director").toStringList()
            val writer = m.optJSONArray("writer").toStringList()
            val runtime = m.optString("runtime", "").trim()
            val cert = m.optString("certification", m.optString("rated", "")).trim()
            val castMembers = buildList {
                val rich = m.optJSONObject("app_extras")?.optJSONArray("cast")
                if (rich != null) {
                    for (i in 0 until rich.length()) {
                        val cObj = rich.optJSONObject(i) ?: continue
                        val cName = cObj.optString("name", "").trim()
                        if (cName.isBlank()) continue
                        add(
                            CastMember(
                                name = cName,
                                role = cObj.optString("character", "").trim(),
                                photoUrl = cObj.optString("photo").takeIf { it.startsWith("http") },
                            ),
                        )
                    }
                }
                if (isEmpty()) {
                    cast.forEach { add(CastMember(name = it)) }
                }
            }
            val trailers = buildList {
                val tArr = m.optJSONArray("trailers") ?: JSONArray()
                for (i in 0 until tArr.length()) {
                    val tObj = tArr.optJSONObject(i) ?: continue
                    val ytId = tObj.optString("source", tObj.optString("ytId", "")).trim()
                    if (ytId.isBlank()) continue
                    add(TrailerItem(title = tObj.optString("title", "Trailer").ifBlank { "Trailer" }, ytId = ytId))
                }
                if (isEmpty()) {
                    val tsArr = m.optJSONArray("trailerStreams") ?: JSONArray()
                    for (i in 0 until tsArr.length()) {
                        val tObj = tsArr.optJSONObject(i) ?: continue
                        val ytId = tObj.optString("ytId", "").trim()
                        if (ytId.isBlank()) continue
                        add(TrailerItem(title = tObj.optString("title", "Trailer").ifBlank { "Trailer" }, ytId = ytId))
                    }
                }
            }.distinctBy { it.ytId }
            val episodes = if (base.episodes.isNotEmpty()) {
                base.episodes
            } else {
                val vids = m.optJSONArray("videos") ?: JSONArray()
                buildList {
                    for (i in 0 until vids.length()) {
                        val v = vids.optJSONObject(i) ?: continue
                        val vid = v.optString("id", "")
                        if (vid.isBlank()) continue
                        add(
                            EpisodeItem(
                                id = vid,
                                title = v.optString("title", v.optString("name", "Episode ${v.optInt("episode", i + 1)}")),
                                season = v.optInt("season", 1),
                                episode = v.optInt("episode", v.optInt("number", i + 1)),
                                introStartMs = v.optLong("introStartMs",0),
                                introEndMs = v.optLong("introEndMs",0),
                                thumbnail = v.optString("thumbnail").takeIf { it.isNotBlank() },
                                overview = v.optString("overview", v.optString("description", "")),
                                released = v.optString("released", "").take(10),
                                score = v.episodeScore(),
                            ),
                        )
                    }
                }.sortedWith(compareBy({ it.season }, { it.episode }))
            }

            FullMeta(
                item = enrichedItem.copy(
                    imdbKey = ttId,
                    logoUrl = enrichedItem.logoUrl
                        ?: m.optString("logo").takeIf { it.startsWith("http") }
                        ?: "https://images.metahub.space/logo/large/$ttId/img",
                    backgroundUrl = m.optString("background").takeIf { it.startsWith("http") }
                        ?: enrichedItem.backgroundUrl,
                    description = enrichedItem.description.ifBlank { m.optString("description", "") },
                    year = enrichedItem.year.ifBlank { m.optString("releaseInfo", m.optString("year", "")).take(9) },
                    rating = enrichedItem.rating.ifBlank { m.optString("imdbRating", "") },
                    runtime = enrichedItem.runtime.ifBlank { runtime },
                    country = enrichedItem.country.ifBlank { m.optString("country", "").trim() },
                    language = enrichedItem.language.ifBlank { m.optString("language", "").trim() },
                    status = enrichedItem.status.ifBlank { m.optString("status", "").trim() },
                    awards = enrichedItem.awards.ifBlank { m.optString("awards", "").trim() },
                    advisories = enrichedItem.advisories.ifEmpty { advisoryTags(m) },
                    certification = enrichedItem.certification.ifBlank { cert },
                    genres = enrichedItem.genres.ifEmpty { genres },
                ),
                cast = base.cast.ifEmpty { cast },
                episodes = episodes,
                director = base.director.ifEmpty { director },
                writer = base.writer.ifEmpty { writer },
                runtime = base.runtime.ifBlank { runtime },
                castMembers = if (base.castMembers.any { it.photoUrl != null }) base.castMembers
                else if (castMembers.any { it.photoUrl != null }) castMembers
                else base.castMembers.ifEmpty { castMembers },
                trailers = base.trailers.ifEmpty { trailers },
            )
        }
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return buildList {
            for (i in 0 until length()) {
                optString(i).takeIf { it.isNotBlank() }?.let { add(it) }
            }
        }
    }
}
