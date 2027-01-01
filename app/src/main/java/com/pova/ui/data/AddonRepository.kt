package com.pova.ui.data

import okhttp3.HttpUrl.Companion.toHttpUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class AddonCatalog(
    val type: String,
    val id: String,
    val name: String,
    val supportsSearch: Boolean = false,
    val extraRequired: List<String> = emptyList(),
    val defaultGenre: String? = null,
) {
    /** True if this catalog can be fetched directly on Home without user search/library IDs. */
    val isHomeEligible: Boolean
        get() {
            if (extraRequired.isEmpty()) return true
            if (extraRequired.any { it.equals("search", true) || it.equals("lastVideosIds", true) || it.equals("calendarVideosIds", true) }) {
                return false
            }
            if (extraRequired.any { it.equals("genre", true) } && defaultGenre.isNullOrBlank()) {
                return false
            }
            return true
        }
}

data class InstalledAddon(
    val id: String,
    val name: String,
    val description: String,
    val manifestUrl: String,
    val baseUrl: String,
    val version: String,
    val types: List<String>,
    val resources: List<String>,
    val catalogs: List<AddonCatalog>,
    val enabled: Boolean = true,
    val configurable: Boolean = false,
    val configurationRequired: Boolean = false,
    val disabledResources: Set<String> = emptySet(),
    val disabledCatalogKeys: Set<String> = emptySet(),
    val manifestLogo: String? = null,
) {
    fun hasManifestResource(name: String): Boolean = resources.any { it.equals(name, ignoreCase = true) }
    fun isResourceEnabled(name: String): Boolean =
        hasManifestResource(name) && disabledResources.none { it.equals(name, ignoreCase = true) }
    fun supportsResource(name: String): Boolean = isResourceEnabled(name)
    fun rowKey(cat: AddonCatalog): String = "$id:${cat.type}:${cat.id}"
    fun catalogKey(cat: AddonCatalog): String = "${cat.type}:${cat.id}"
    fun isCatalogEnabled(cat: AddonCatalog): Boolean = catalogKey(cat) !in disabledCatalogKeys
    val homeCatalogs: List<AddonCatalog> get() = catalogs.filter { it.isHomeEligible }.distinctBy(::catalogKey)
    val enabledCatalogCount: Int get() = homeCatalogs.count(::isCatalogEnabled)
    val canSearchCatalogs: Boolean get() = enabled && !configurationRequired && isResourceEnabled("catalog")
}

data class CatalogItem(
    val id: String,
    val type: String,
    val title: String,
    val posterUrl: String?,
    val backgroundUrl: String?,
    val logoUrl: String? = null,
    val posterShape: String = "poster",
    val description: String,
    val year: String,
    val rating: String,
    val genres: List<String>,
    val addonName: String,
    val addonBaseUrl: String,
    // Extended metadata (optional, populated by addon meta/catalog)
    val runtime: String = "",
    val country: String = "",
    val language: String = "",
    val status: String = "",
    val awards: String = "",
    val certification: String = "",
    // Playback resume fields (populated for Continue Watching)
    val lastEpisodeId: String? = null,
    val lastEpisodeLabel: String? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val alternatives: List<CatalogItem> = emptyList(),
    val imdbKey: String? = null,
    val advisories: List<String> = emptyList(),
) {
    val isSeries: Boolean get() = type.equals("series", ignoreCase = true)
    /** A channel. Add-ons call them "tv", which is easily taken for a series. */
    val isLive: Boolean get() = type.lowercase() in setOf("tv", "channel", "live")
    val progress: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    val timeLeftLabel: String
        get() {
            if (durationMs <= 0L) return ""
            val remMin = ((durationMs - positionMs).coerceAtLeast(0L) / 60_000L).toInt()
            return if (remMin >= 60) "${remMin / 60}h ${remMin % 60}m left" else "${remMin}m left"
        }
    val metaLine: String
        get() = buildList {
            if (year.isNotBlank()) add(year)
            addAll(genres.take(2))
            if (rating.isNotBlank()) add("★ $rating")
        }.joinToString(" · ")
}

data class EpisodeItem(
    val id: String,
    val title: String,
    val season: Int,
    val episode: Int,
    val introStartMs: Long = 0,
    val introEndMs: Long = 0,
    val thumbnail: String?,
    val overview: String,
    val released: String,
    /** Out of ten; zero when the add-on names none. */
    val score: Double = 0.0,
    val runtime: String = "",
)

/** The open film catalog writes "0" for an episode without votes. */
internal fun JSONObject.episodeScore(): Double = optString("rating").toDoubleOrNull()?.takeIf { it > 0 && it <= 10 } ?: 0.0

data class CastMember(
    val name: String,
    val role: String = "",
    val photoUrl: String? = null,
)

data class TrailerItem(
    val title: String,
    val ytId: String,
) {
    val thumbnailUrl: String get() = "https://img.youtube.com/vi/$ytId/hqdefault.jpg"
    val watchUrl: String get() = "https://www.youtube.com/watch?v=$ytId"
}

data class FullMeta(
    val item: CatalogItem,
    val cast: List<String>,
    val episodes: List<EpisodeItem>,
    val director: List<String> = emptyList(),
    val writer: List<String> = emptyList(),
    val runtime: String = "",
    val castMembers: List<CastMember> = emptyList(),
    val trailers: List<TrailerItem> = emptyList(),
)

data class StreamSource(
    val name: String,
    val title: String,
    val url: String?,
    val addonName: String,
    val headers: Map<String, String> = emptyMap(),
    val captions: List<Pair<String,String>> = emptyList(),
    /** Address of the small pictures for the time bar, from the few add-ons that send them. */
    val previews: String? = null,
)

data class CatalogRow(
    val key: String,
    val title: String,
    val items: List<CatalogItem>,
)

object AddonRepository {
    private val client = OkHttpClient.Builder()
        .dns(TmdbDns.shared)
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun normalizeManifestUrl(raw: String): String {
        var url = raw.trim()
        if (url.startsWith("stremio://", ignoreCase = true)) {
            url = "https://" + url.substring("stremio://".length)
        } else if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
            url = "https://$url"
        }
        val parsed = url.toHttpUrl()
        val path = parsed.encodedPath.trimEnd('/')
        val manifest = if (path.endsWith("/manifest.json", true)) path else "$path/manifest.json"
        return parsed.newBuilder().encodedPath(manifest).fragment(null).build().toString()
    }

    private fun segment(value: String) = URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    fun endpoint(base: String, path: String): String {
        val url = base.toHttpUrl()
        return url.newBuilder().encodedPath(url.encodedPath.trimEnd('/') + "/" + path).build().toString()
    }

    private val streamClient = client.newBuilder().readTimeout(18, TimeUnit.SECONDS).build()
    /** For the page of a title. How long it may take is decided by who asks. */
    private val pageClient = client.newBuilder().readTimeout(30, TimeUnit.SECONDS).build()

    private suspend fun getJson(url: String, http: OkHttpClient = client): JSONObject = suspendCancellableCoroutine { cont ->
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "pova-android")
            .build()
        val call = http.newCall(req)
        cont.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) cont.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { resp ->
                    if (!resp.isSuccessful) {
                        if (cont.isActive) cont.resumeWithException(IllegalStateException("HTTP ${resp.code} from ${resp.request.url.host}"))
                        return
                    }
                    try {
                        val body = resp.body?.string().orEmpty()
                        if (cont.isActive) cont.resume(JSONObject(body).withoutGaps())
                    } catch (e: Exception) {
                        if (cont.isActive) cont.resumeWithException(e)
                    }
                }
            }
        })
    }

    suspend fun fetchManifest(rawUrl: String): InstalledAddon {
        val manifestUrl = normalizeManifestUrl(rawUrl)
        val parsed = manifestUrl.toHttpUrl()
        val baseUrl = parsed.newBuilder().encodedPath(parsed.encodedPath.dropLast("manifest.json".length))
            .build().toString().let { if (parsed.query == null) it.trimEnd('/') else it }
        val json = addonHealth.measure(baseUrl, "Manifest") { getJson(manifestUrl) }

        val id = json.optString("id", baseUrl)
        val name = json.optString("name", "Addon")
        val description = json.optString("description", "")
        val version = json.optString("version", "1.0.0")
        val types = json.optJSONArray("types").toStringList()
        val resources = parseResources(json.optJSONArray("resources")).toMutableList()
        if ((json.optJSONArray("catalogs")?.length() ?: 0) > 0 && resources.none { it.equals("catalog", true) }) resources.add("catalog")
        val hints = json.optJSONObject("behaviorHints")
        val configurable = hints?.optBoolean("configurable", false) ?: false
        val configurationRequired = hints?.optBoolean("configurationRequired", false) ?: false
        val catalogsArr = json.optJSONArray("catalogs") ?: JSONArray()
        val catalogs = buildList {
            for (i in 0 until catalogsArr.length()) {
                val c = catalogsArr.optJSONObject(i) ?: continue
                val cType = c.optString("type", "movie")
                val cId = c.optString("id", "")
                val cName = c.optString("name", cType.replaceFirstChar { it.uppercase() })
                if (cId.isNotBlank()) {
                    val extras = c.optJSONArray("extra") ?: JSONArray()
                    val requiredSet = linkedSetOf<String>()
                    c.optJSONArray("extraRequired")?.let { reqArr ->
                        for (j in 0 until reqArr.length()) {
                            reqArr.optString(j).takeIf { it.isNotBlank() }?.let { requiredSet.add(it) }
                        }
                    }
                    var searchable = requiredSet.any { it.equals("search", true) }
                    var defaultGenre: String? = null
                    c.optJSONArray("extraSupported")?.let { supArr ->
                        for (j in 0 until supArr.length()) {
                            if (supArr.optString(j).equals("search", true)) searchable = true
                        }
                    }
                    for (j in 0 until extras.length()) {
                        if (extras.optString(j).equals("search", true)) searchable = true
                    val ex = extras.optJSONObject(j) ?: continue
                        val exName = ex.optString("name", "")
                        if (exName.equals("search", true)) searchable = true
                        if (ex.optBoolean("isRequired", false) && exName.isNotBlank()) {
                            requiredSet.add(exName)
                        }
                        if (exName.equals("genre", true) && defaultGenre == null) {
                            val opts = ex.optJSONArray("options")
                            if (opts != null && opts.length() > 0) {
                                defaultGenre = opts.optString(0).takeIf { it.isNotBlank() }
                            }
                        }
                    }
                    if (defaultGenre == null) {
                        val gArr = c.optJSONArray("genres")
                        if (gArr != null && gArr.length() > 0) {
                            defaultGenre = gArr.optString(0).takeIf { it.isNotBlank() }
                        }
                    }
                    add(
                        AddonCatalog(
                            type = cType,
                            id = cId,
                            name = cName,
                            supportsSearch = searchable,
                            extraRequired = requiredSet.toList(),
                            defaultGenre = defaultGenre,
                        ),
                    )
                }
            }
        }
        return InstalledAddon(
            id = id,
            name = name,
            description = description,
            manifestUrl = manifestUrl,
            baseUrl = baseUrl,
            version = version,
            types = types,
            resources = resources,
            catalogs = catalogs,
            enabled = true,
            configurable = configurable,
            configurationRequired = configurationRequired,
            manifestLogo = json.optString("logo").trim().takeIf { it.startsWith("https://") || it.startsWith("http://") },
        )
    }

    suspend fun fetchCatalog(
        addon: InstalledAddon,
        catalog: AddonCatalog,
        searchQuery: String? = null,
        skip: Int = 0,
    ): List<CatalogItem> {
        val extras = buildList {
            if (!searchQuery.isNullOrBlank()) add("search=${segment(searchQuery.trim())}")
            if (catalog.extraRequired.any { it.equals("genre", true) } && !catalog.defaultGenre.isNullOrBlank())
                add("genre=${segment(catalog.defaultGenre)}")
            if (skip > 0 || catalog.extraRequired.any { it.equals("skip", true) }) add("skip=$skip")
        }
        val encoded = if (extras.isEmpty()) "" else "/" + extras.joinToString("&")
        val url = endpoint(addon.baseUrl, "catalog/${segment(catalog.type)}/${segment(catalog.id)}$encoded.json")
        val json = addonHealth.measure(addon.baseUrl, "Catalog") { getJson(url) }
        val metas = json.optJSONArray("metas") ?: return emptyList()
        return buildList {
            for (i in 0 until metas.length()) {
                val m = metas.optJSONObject(i) ?: continue
                val parsed = parseMetaSummary(m, addon, catalog.type)
                if (parsed != null) add(parsed)
            }
        }.eachOnce()
    }

    private const val OTHERS_PATIENCE_MS = 1_000L
    const val META_PATIENCE_MS = 8_000L

    suspend fun fetchMeta(
        addons: List<InstalledAddon>,
        item: CatalogItem,
        /** What the title's own add-on says, before the others have answered. */
        first: suspend (FullMeta) -> Unit = {},
        /** How long the title's own add-on may take. The others get the usual time. */
        patience: Long = META_PATIENCE_MS,
        /** The title's own add-on did not answer, or its answer was empty. */
        onSilent: () -> Unit = {},
    ): FullMeta = coroutineScope {
        val candidates = buildList {
            addons.firstOrNull { it.enabled && it.baseUrl == item.addonBaseUrl && it.supportsResource("meta") }?.let { add(it) }
            addons.filter { it.enabled && it.baseUrl != item.addonBaseUrl && it.supportsResource("meta") }.forEach { add(it) }
            // Built-in Cinemeta fallback whenever ID is an IMDb tt* ID
            if (item.id.startsWith("tt") && none { it.baseUrl.contains("v3-cinemeta.strem.io", ignoreCase = true) }) {
                add(
                    InstalledAddon(
                        id = "com.linvo.cinemeta",
                        name = "Cinemeta",
                        description = "Built-in metadata fallback",
                        manifestUrl = "https://v3-cinemeta.strem.io/manifest.json",
                        baseUrl = "https://v3-cinemeta.strem.io",
                        version = "3.0.13",
                        types = listOf("movie", "series"),
                        resources = listOf("meta"),
                        catalogs = emptyList(),
                        enabled = true,
                    ),
                )
            }
        }
        val asked = candidates.map { addon ->
            async(Dispatchers.IO) {
                withTimeoutOrNull(if (addon.baseUrl == item.addonBaseUrl) patience else META_PATIENCE_MS) {
                    try {
                        val encodedId = URLEncoder.encode(item.id, "UTF-8").replace("+", "%20")
                        // The open film catalog knows only films and series. Some add-ons say "anime" or "other" for the same number.
                        val types = if (!addon.baseUrl.contains("v3-cinemeta.strem.io", ignoreCase = true) || item.type in setOf("movie", "series")) listOf(item.type)
                        else if (item.isLive) return@withTimeoutOrNull null else listOf("series", "movie")
                        val meta = types.firstNotNullOfOrNull { type ->
                            val url = endpoint(addon.baseUrl, "meta/${segment(type)}/$encodedId.json")
                            try {
                                addonHealth.measure(addon.baseUrl, "Details") { getJson(url, pageClient) }.optJSONObject("meta")?.takeIf { it.length() > 0 }
                            } catch (e: Exception) {
                                if (type == types.last()) throw e
                                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                                null
                            }
                        } ?: return@withTimeoutOrNull null
                        val updated = parseMetaSummary(meta, addon, item.type, item) ?: item
                        val castArr = meta.optJSONArray("cast")
                        val cast = castArr.toStringList()
                        val director = meta.optJSONArray("director").toStringList()
                        val writer = meta.optJSONArray("writer").toStringList()
                        val runtime = meta.optString("runtime", "").trim()
                        val cert = meta.optString("certification", meta.optString("rated", "")).trim()
                        val castMembers = buildList {
                            val rich = meta.optJSONObject("app_extras")?.optJSONArray("cast")
                                ?: meta.optJSONArray("credits")
                            if (rich != null) {
                                for (i in 0 until rich.length()) {
                                    val cObj = rich.optJSONObject(i) ?: continue
                                    val cName = cObj.optString("name", "").trim()
                                    if (cName.isBlank()) continue
                                    val rawPhoto = cObj.optString("photo", cObj.optString("profile_path", "")).trim()
                                    val photoUrl = when {
                                        rawPhoto.startsWith("http") -> rawPhoto
                                        rawPhoto.startsWith("/") -> "https://image.tmdb.org/t/p/w185$rawPhoto"
                                        else -> null
                                    }
                                    add(
                                        CastMember(
                                            name = cName,
                                            role = cObj.optString("character", cObj.optString("role", "")).trim(),
                                            photoUrl = photoUrl,
                                        ),
                                    )
                                }
                            }
                            if (isEmpty() && castArr != null) {
                                for (i in 0 until castArr.length()) {
                                    val obj = castArr.optJSONObject(i)
                                    if (obj != null) {
                                        val cName = obj.optString("name", "").trim()
                                        if (cName.isNotBlank()) {
                                            val rawPhoto = obj.optString("photo", obj.optString("profile_path", "")).trim()
                                            val photoUrl = when {
                                                rawPhoto.startsWith("http") -> rawPhoto
                                                rawPhoto.startsWith("/") -> "https://image.tmdb.org/t/p/w185$rawPhoto"
                                                else -> null
                                            }
                                            add(CastMember(cName, obj.optString("character", "").trim(), photoUrl))
                                        }
                                    } else {
                                        val str = castArr.optString(i).trim()
                                        if (str.isNotBlank()) add(CastMember(str))
                                    }
                                }
                            }
                            if (isEmpty()) {
                                cast.forEach { add(CastMember(name = it)) }
                            }
                        }
                        val trailers = buildList {
                            val tArr = meta.optJSONArray("trailers") ?: meta.optJSONArray("trailerStreams") ?: JSONArray()
                            for (i in 0 until tArr.length()) {
                                val tObj = tArr.optJSONObject(i) ?: continue
                                val ytId = tObj.optString("source", tObj.optString("ytId", "")).trim()
                                if (ytId.isBlank()) continue
                                val tTitle = tObj.optString("title", tObj.optString("type", "Trailer")).ifBlank { "Trailer" }
                                add(TrailerItem(title = tTitle, ytId = ytId))
                            }
                            if (isEmpty()) {
                                val tsArr = meta.optJSONArray("trailerStreams") ?: JSONArray()
                                for (i in 0 until tsArr.length()) {
                                    val tObj = tsArr.optJSONObject(i) ?: continue
                                    val ytId = tObj.optString("ytId", "").trim()
                                    if (ytId.isBlank()) continue
                                    val tTitle = tObj.optString("title", "Trailer").ifBlank { "Trailer" }
                                    add(TrailerItem(title = tTitle, ytId = ytId))
                                }
                            }
                        }.distinctBy { it.ytId }
                        val vids = meta.optJSONArray("videos") ?: JSONArray()
                        val episodes = buildList {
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
                                        thumbnail = v.picture("thumbnail"),
                                        overview = v.optString("overview", v.optString("description", "")),
                                        released = v.optString("released", "").take(10),
                                        score = v.episodeScore(),
                                        runtime = v.optString("runtime", "").trim().let { raw ->
                                            raw.toIntOrNull()?.let { if (it > 0) "$it min" else "" } ?: raw
                                        },
                                    ),
                                )
                            }
                        }.sortedWith(compareBy({ it.season }, { it.episode }))
                        FullMeta(
                            item = updated.copy(
                                advisories = advisoryTags(meta).ifEmpty { updated.advisories.ifEmpty { item.advisories } },
                                certification = cert.ifBlank { updated.certification },
                                lastEpisodeId = item.lastEpisodeId,
                                lastEpisodeLabel = item.lastEpisodeLabel,
                                positionMs = item.positionMs,
                                durationMs = item.durationMs,
                            ),
                            cast = cast,
                            episodes = episodes,
                            director = director,
                            writer = writer,
                            runtime = runtime,
                            castMembers = castMembers,
                            trailers = trailers,
                        )
                    } catch (_: Exception) {
                        null
                    }
                }
            }
        }
        // The first is the add-on the title came from. Once it knows the title, one slow add-on does not hold up the page.
        val own = asked.firstOrNull()?.await()
        if (own == null && candidates.firstOrNull()?.baseUrl == item.addonBaseUrl) onSilent()
        if (own != null && (own.item.description.isNotBlank() || own.episodes.isNotEmpty())) {
            if (asked.any { !it.isCompleted }) first(own)
            withTimeoutOrNull(OTHERS_PATIENCE_MS) { asked.joinAll() }
        } else asked.joinAll()
        val results = asked.filter { it.isCompleted }.mapNotNull { it.await() }
        asked.forEach { it.cancel() }

        if (results.isEmpty()) {
            return@coroutineScope FullMeta(item = item, cast = emptyList(), episodes = emptyList())
        }
        // Merge best non-empty fields across ALL meta sources (addon + Cinemeta)
        results.reduce { acc, next ->
            FullMeta(
                item = acc.item.copy(
                    title = if (acc.item.hasName) acc.item.title else next.item.title,
                    posterUrl = acc.item.posterUrl ?: next.item.posterUrl,
                    backgroundUrl = acc.item.backgroundUrl ?: next.item.backgroundUrl,
                    logoUrl = acc.item.logoUrl ?: next.item.logoUrl,
                    description = acc.item.description.ifBlank { next.item.description },
                    year = acc.item.year.ifBlank { next.item.year },
                    rating = acc.item.rating.ifBlank { next.item.rating },
                    runtime = acc.item.runtime.ifBlank { next.item.runtime },
                    country = acc.item.country.ifBlank { next.item.country },
                    language = acc.item.language.ifBlank { next.item.language },
                    status = acc.item.status.ifBlank { next.item.status },
                    awards = acc.item.awards.ifBlank { next.item.awards },
                    advisories = acc.item.advisories.ifEmpty { next.item.advisories },
                    certification = acc.item.certification.ifBlank { next.item.certification },
                    genres = acc.item.genres.ifEmpty { next.item.genres },
                ),
                cast = acc.cast.ifEmpty { next.cast },
                episodes = if (acc.episodes.size >= next.episodes.size) acc.episodes else next.episodes,
                director = acc.director.ifEmpty { next.director },
                writer = acc.writer.ifEmpty { next.writer },
                runtime = acc.runtime.ifBlank { next.runtime },
                castMembers = if (acc.castMembers.any { it.photoUrl != null }) acc.castMembers
                else if (next.castMembers.any { it.photoUrl != null }) next.castMembers
                else acc.castMembers.ifEmpty { next.castMembers },
                trailers = if (acc.trailers.isNotEmpty()) acc.trailers else next.trailers,
            )
        }
    }

    suspend fun fetchCaptions(addon:InstalledAddon,type:String,videoId:String):List<Pair<String,String>> {
        val encoded=URLEncoder.encode(videoId,"UTF-8").replace("+","%20")
        val rows = addonHealth.measure(addon.baseUrl, "Subtitles") {
            getJson(endpoint(addon.baseUrl, "subtitles/${segment(type)}/$encoded.json"), streamClient)
        }
            .optJSONArray("subtitles") ?: return emptyList()
        return (0 until rows.length()).mapNotNull { n ->
            val row=rows.optJSONObject(n) ?: return@mapNotNull null
            val url=row.optString("url")
            if(url.startsWith("https://")) (row.optString("lang","und")+" · "+addon.name) to url else null
        }
    }

    suspend fun fetchStreams(addon: InstalledAddon, type: String, videoId: String): List<StreamSource> {
        val encodedId = URLEncoder.encode(videoId, "UTF-8").replace("+", "%20")
        val url = endpoint(addon.baseUrl, "stream/${segment(type)}/$encodedId.json")
        val streams = addonHealth.measure(addon.baseUrl, "Streams") { getJson(url, streamClient) }.optJSONArray("streams") ?: return emptyList()
        return buildList {
            for (index in 0 until streams.length()) {
                val entry = streams.optJSONObject(index) ?: continue
                val link = entry.optString("url").trim()
                if (!link.startsWith("http://", true) && !link.startsWith("https://", true)) continue
                val request = entry.optJSONObject("behaviorHints")?.optJSONObject("proxyHeaders")?.optJSONObject("request")
                val headers = buildMap<String, String> {
                    request?.keys()?.forEach { key ->
                        val value = request.optString(key)
                        if (key.lowercase() in setOf("user-agent","referer","origin","accept","accept-language") &&
                            value.isNotBlank() && '\r' !in value && '\n' !in value) put(key, value)
                    }
                }
                val tracks = entry.optJSONArray("subtitles")?.let { a -> (0 until a.length()).mapNotNull(a::optJSONObject) }.orEmpty()
                    .filter { it.optString("url").startsWith("https://") }
                add(StreamSource(
                    name = entry.optString("name").ifBlank { addon.name },
                    title = entry.optString("title").ifBlank { entry.optString("description").ifBlank { "Stream ${index + 1}" } },
                    url = link, addonName = addon.name, headers = headers,
                    captions = tracks.filter { !it.isPreviews() }.map { it.optString("lang", "und") to it.optString("url") },
                    previews = previewsOf(entry, tracks),
                ))
            }
        }
    }

    private fun JSONObject.isPreviews() = listOf("kind", "lang", "label").any { optString(it).lowercase() in setOf("thumbnails", "storyboard") }

    /** There is no agreed place for time bar pictures, so this looks in the ones add-ons use. */
    private fun previewsOf(stream: JSONObject, tracks: List<JSONObject>): String? {
        val names = listOf("thumbnails", "previewThumbnails", "storyboard")
        return listOfNotNull(stream, stream.optJSONObject("behaviorHints"))
            .flatMap { place -> names.map { place.optJSONObject(it)?.optString("url") ?: place.optString(it) } }
            .plus(tracks.filter { it.isPreviews() }.map { it.optString("url") })
            .firstOrNull { it.startsWith("https://") || it.startsWith("http://") }
    }

    /** The other place an add-on may have it: a link to IMDb whose name is the rating. */
    private fun JSONObject.linkedRating(): String = optJSONArray("links").let { links ->
        (0 until (links?.length() ?: 0)).mapNotNull { links?.optJSONObject(it) }.firstOrNull { it.optString("category").equals("imdb", true) }
            ?.optString("name")?.trim()?.takeIf { name -> name.toFloatOrNull()?.let { it > 0f && it <= 10f } == true }.orEmpty()
    }

    private val unseen = Regex("[\\p{Cf}&&[^\u200c\u200d]]")
    private val spaces = Regex("\\s+")

    private fun parseMetaSummary(m: JSONObject, addon: InstalledAddon, fallbackType: String, /** What is known already. The facts of a page count without its name too. */ known: CatalogItem? = null): CatalogItem? {
        val id = m.optString("id", "").ifBlank { known?.id.orEmpty() }
        // Line breaks and signs that cannot be seen would leave an empty place where the name belongs.
        val names = listOf("name", "title").filterNot(m::isNull).map { m.optString(it).replace(unseen, "").replace(spaces, " ").trim() } + known?.title.orEmpty()
        val title = names.firstOrNull(::isName) ?: names.firstOrNull { it.isNotBlank() }.orEmpty()
        if (id.isBlank() || title.isBlank()) return null
        val genres = buildList {
            addAll(m.optJSONArray("genres").toStringList())
            if (isEmpty()) addAll(m.optJSONArray("genre").toStringList())
        }
        return CatalogItem(
            id = id,
            type = m.optString("type", fallbackType),
            imdbKey = m.optString("imdb_id", m.optString("imdbId")).takeIf { it.matches(Regex("tt[0-9]+")) } ?: known?.imdbKey,
            title = title,
            // A page that leaves it out does not take away the one from the list.
            posterUrl = m.picture("poster") ?: known?.posterUrl ?: if (id.matches(Regex("tt[0-9]+"))) "https://images.metahub.space/poster/medium/$id/img" else null,
            // Without one it stays empty. A poster has the name printed on it, and the page of a title must know the difference.
            backgroundUrl = m.picture("background"),
            logoUrl = m.picture("logo")
                ?: if (id.startsWith("tt")) "https://images.metahub.space/logo/large/$id/img" else null,
            posterShape = m.optString("posterShape", "poster").lowercase().ifBlank { "poster" },
            description = m.optString("description", ""),
            year = m.optString("releaseInfo", m.optString("year", "")).take(9),
            rating = m.optString("imdbRating", "").takeIf { it != "null" }.orEmpty().ifBlank { m.linkedRating() },
            genres = genres,
            addonName = addon.name,
            addonBaseUrl = addon.baseUrl,
            runtime = m.optString("runtime", "").trim(),
            country = m.optString("country", "").trim(),
            language = m.optString("language", "").trim(),
            status = m.optString("status", "").trim(),
            advisories = advisoryTags(m),
            certification = m.optString("certification", m.optString("rated", "")).trim(),
            awards = m.optString("awards", "").trim(),
        )
    }

    private fun parseResources(arr: JSONArray?): List<String> {
        if (arr == null) return listOf("catalog", "meta", "stream")
        return buildList {
            for (i in 0 until arr.length()) {
                val raw = arr.opt(i)
                when (raw) {
                    is String -> add(raw)
                    is JSONObject -> raw.optString("name").takeIf { it.isNotBlank() }?.let { add(it) }
                }
            }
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
