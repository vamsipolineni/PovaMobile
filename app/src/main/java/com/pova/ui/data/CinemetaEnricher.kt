package com.pova.ui.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.text.Normalizer
import java.util.Locale

object CinemetaEnricher {
    private const val BASE = "https://v3-cinemeta.strem.io"
    private const val PREFS_NAME = "pova_cinemeta_cache"
    private const val DAY_MS = 24L * 60L * 60L * 1000L
    private const val HIT_TTL_MS = 30L * DAY_MS
    private const val MISS_TTL_MS = 7L * DAY_MS

    private val gate = Semaphore(3)

    private val noiseRegex = Regex(
        "(?i)(\\[[^]]*]|\\([^)]*(hindi|tamil|telugu|malayalam|kannada|english|dual|audio|dubbed|4k|1080p|720p|480p|web|hdrip|bluray|cam|hdts|org|esub|hc)[^)]*\\)|\\b(4k|2160p|1080p|720p|480p|web-?dl|webrip|hdrip|bluray|brrip|hdtc|hdts|camrip|dual\\s*audio|hindi\\s*dubbed|full\\s*movie|esub|hc)\\b)",
    )
    private val yearRegex = Regex("\\b(19[5-9]\\d|20[0-3]\\d)\\b")

    private fun cleanTitleAndYear(raw: String): Pair<String, Int?> {
        val noNoise = raw.replace(noiseRegex, " ")
        val yearMatch = yearRegex.find(noNoise)
        val year = yearMatch?.value?.toIntOrNull()
        val stripped = noNoise
            .replace(Regex("\\(\\s*(19[5-9]\\d|20[0-3]\\d)\\s*\\)"), " ")
            .replace(Regex("\\s*[-:|]+\\s*$"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        return (stripped.ifBlank { raw.trim() }) to year
    }

    private fun normalize(value: String): String {
        val decomposed = Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("\\p{M}+"), "")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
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

    private fun cacheKey(item: CatalogItem): String = "${item.type}:${normalize(item.title)}"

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

    private suspend fun searchMatch(item: CatalogItem): CachedEntry? {
        val (cleanName, hintYear) = cleanTitleAndYear(item.title)
        if (cleanName.length < 2) return null
        val normTarget = normalize(cleanName)
        if (normTarget.isEmpty()) return null
        val itemYear = item.year.take(4).toIntOrNull() ?: hintYear

        val typesToTry = if (item.isSeries) listOf("series", "movie") else listOf("movie", "series")
        val encoded = URLEncoder.encode(cleanName, "UTF-8").replace("+", "%20")

        for (t in typesToTry) {
            val json = getJson("$BASE/catalog/$t/top/search=$encoded.json") ?: continue
            val metas = json.optJSONArray("metas") ?: continue
            var best: JSONObject? = null
            var bestScore = -1
            for (i in 0 until metas.length()) {
                val m = metas.optJSONObject(i) ?: continue
                val id = m.optString("id", "")
                if (!id.startsWith("tt")) continue
                val name = m.optString("name", "")
                val normCand = normalize(name)
                if (normCand != normTarget) continue
                val candYear = m.optString("releaseInfo", m.optString("year", "")).take(4).toIntOrNull()
                val score = when {
                    itemYear != null && candYear == itemYear -> 100
                    itemYear != null && candYear != null && kotlin.math.abs(candYear - itemYear) <= 1 -> 80
                    itemYear == null -> 50
                    else -> 20
                }
                if (score > bestScore) {
                    bestScore = score
                    best = m
                }
            }
            if (best != null && bestScore >= 50) {
                val ttId = best.optString("id")
                val genres = buildList {
                    addAll(best.optJSONArray("genres").toStringList())
                    if (isEmpty()) addAll(best.optJSONArray("genre").toStringList())
                }
                return CachedEntry(
                    ts = System.currentTimeMillis(),
                    imdbId = ttId,
                    type = t,
                    year = best.optString("releaseInfo", best.optString("year", "")).take(9),
                    rating = best.optString("imdbRating", ""),
                    runtime = best.optString("runtime", ""),
                    description = best.optString("description", ""),
                    genres = genres,
                    logoUrl = best.optString("logo").takeIf { it.startsWith("http") }
                        ?: "https://images.metahub.space/logo/medium/$ttId/img",
                    backgroundUrl = best.optString("background").takeIf { it.startsWith("http") }
                        ?: "https://images.metahub.space/background/medium/$ttId/img",
                )
            }
        }
        return null
    }

    /** Enriches a catalog item with Cinemeta/MetaHub PNG logo, backdrop, year, rating, and genres. */
    suspend fun enrichItem(context: Context, item: CatalogItem, now: Boolean = false): CatalogItem {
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
                    val found = searchMatch(item) ?: CachedEntry(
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

    private val heroCache = android.util.LruCache<String, JSONObject>(32)

    private val tmdbGenres = mapOf(
        28 to "Action", 12 to "Adventure", 16 to "Animation", 35 to "Comedy", 80 to "Crime",
        99 to "Documentary", 18 to "Drama", 10751 to "Family", 14 to "Fantasy", 36 to "History",
        27 to "Horror", 10402 to "Music", 9648 to "Mystery", 10749 to "Romance", 878 to "Sci-Fi",
        10770 to "TV Movie", 53 to "Thriller", 10752 to "War", 37 to "Western",
        10759 to "Action", 10762 to "Kids", 10765 to "Sci-Fi", 10768 to "War",
    )

    private val tmdbSearchCache = android.util.LruCache<String, JSONObject>(64)
    private val tmdbDetailCache = android.util.LruCache<String, JSONObject>(64)

    private suspend fun enrichFromTmdbSearch(item: CatalogItem, token: String, pictures: Boolean): CatalogItem {
        if (token.isBlank()) return item
        val (cleanName, _) = cleanTitleAndYear(item.title)
        if (cleanName.length < 2) return item
        val normTarget = normalize(cleanName)
        if (normTarget.isEmpty()) return item
        val m = tmdbSearchCache.get(normTarget) ?: run {
            val encoded = URLEncoder.encode(cleanName, "UTF-8").replace("+", "%20")
            val results = Online.json("https://api.themoviedb.org/3/search/multi?query=$encoded&include_adult=false", token)
                ?.optJSONArray("results") ?: return item
            var best: JSONObject? = null
            for (i in 0 until results.length()) {
                val o = results.optJSONObject(i) ?: continue
                val mt = o.optString("media_type")
                if (mt != "movie" && mt != "tv") continue
                val t = o.optString("title", o.optString("name", ""))
                if (normalize(t) == normTarget) {
                    best = o
                    break
                }
            }
            best?.also { tmdbSearchCache.put(normTarget, it) }
        } ?: return item
        val tmdbId = m.optLong("id", 0L)
        val mediaType = m.optString("media_type", "movie")
        var backdrop = m.optString("backdrop_path").takeIf { it.startsWith("/") }?.let { "https://image.tmdb.org/t/p/w780$it" }
        var logoUrl: String? = null
        var runtimeText = ""
        var statusText = ""
        val needImages = item.logoUrl.isNullOrBlank() || item.backgroundUrl.isNullOrBlank() || item.backgroundUrl == item.posterUrl
        val needDetails = item.runtime.isBlank() || item.status.isBlank()
        if (tmdbId > 0L && (needImages || needDetails)) {
            val detKey = "$mediaType/$tmdbId"
            val det = tmdbDetailCache.get(detKey) ?: run {
                Online.json("https://api.themoviedb.org/3/$mediaType/$tmdbId?append_to_response=images&include_image_language=en,null", token)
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
                    // Prefer top-rated English (or null-lang) transparent PNG logo
                    val logos = imgRoot.optJSONArray("logos")
                    if (logos != null) {
                        var bestLogoScore = -1.0
                        for (i in 0 until logos.length()) {
                            val l = logos.optJSONObject(i) ?: continue
                            val path = l.optString("file_path")
                            if (!path.startsWith("/") || path.endsWith(".svg", true)) continue
                            val lang = l.optString("iso_639_1", "")
                            val score = l.optDouble("vote_average", 0.0) + if (lang == "en") 5.0 else 0.0
                            if (score > bestLogoScore) {
                                bestLogoScore = score
                                logoUrl = "https://image.tmdb.org/t/p/w500$path"
                            }
                        }
                    }
                    // Prefer top-rated textless backdrop (iso_639_1 == null)
                    val backs = imgRoot.optJSONArray("backdrops")
                    if (backs != null) {
                        var bestBackScore = -1.0
                        for (i in 0 until backs.length()) {
                            val b = backs.optJSONObject(i) ?: continue
                            val path = b.optString("file_path")
                            if (!path.startsWith("/")) continue
                            val isTextless = b.isNull("iso_639_1") || b.optString("iso_639_1", "").isBlank() || b.optString("iso_639_1") == "null"
                            val score = b.optDouble("vote_average", 0.0) + if (isTextless) 10.0 else 0.0
                            if (score > bestBackScore) {
                                bestBackScore = score
                                backdrop = "https://image.tmdb.org/t/p/w780$path"
                            }
                        }
                    }
                }
            }
        }
        val poster = m.optString("poster_path").takeIf { it.startsWith("/") }?.let { "https://image.tmdb.org/t/p/w500$it" }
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
        val base = enrichItem(context, item, now)
        val cachedEntry = readCache(context, cacheKey(item))
        val id = sequenceOf(item.id, item.imdbKey, cachedEntry?.imdbId)
            .filterNotNull().firstOrNull { it.matches(Regex("tt[0-9]+")) }
        val cinemetaDone = if (id != null) {
            val type = cachedEntry?.type ?: if (item.isSeries) "series" else "movie"
            val key = "$type/$id"
            val m = heroCache.get(key) ?: getJson("$BASE/meta/$key.json")?.optJSONObject("meta")
                ?.also { heroCache.put(key,it) }
            if (m != null) {
                fun field(vararg keys: String) = keys.map { m.optString(it,"").trim() }
                    .firstOrNull { it.isNotBlank() && it != "null" }.orEmpty()
                val cinemetaRating = field("imdbRating")
                val isRawTmdb = base.addonName.equals("TMDB", true)
                val finalRating = if (isRawTmdb && cinemetaRating.isNotBlank()) cinemetaRating else base.rating.ifBlank { cinemetaRating }
                val finalSource = if (isRawTmdb && cinemetaRating.isNotBlank()) "TMDB·IMDb" else base.addonName
                base.copy(
                    imdbKey = id,
                    certification = base.certification.ifBlank { field("certification","rated","mpaRating") },
                    status = base.status.ifBlank { field("status") },
                    language = base.language.ifBlank { field("language","originalLanguage") },
                    rating = finalRating,
                    addonName = finalSource,
                    year = field("releaseInfo").take(9).ifBlank { base.year },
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
        return withContext(Dispatchers.IO) {
            val enrichedItem = enrichItem(context, item, now = true)
            val key = cacheKey(item)
            val cached = readCache(context, key)
            val ttId = if (item.id.startsWith("tt")) item.id else cached?.imdbId
            val metaType = cached?.type ?: if (item.isSeries) "series" else "movie"
            if (ttId.isNullOrBlank()) {
                return@withContext base.copy(item = enrichedItem)
            }
            val json = getJson("$BASE/meta/$metaType/$ttId.json")
                ?: return@withContext base.copy(item = enrichedItem)
            val m = json.optJSONObject("meta")
                ?: return@withContext base.copy(item = enrichedItem)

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
                        ?: "https://images.metahub.space/logo/medium/$ttId/img",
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
