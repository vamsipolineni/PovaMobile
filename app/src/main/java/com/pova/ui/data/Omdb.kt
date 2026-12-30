package com.pova.ui.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.IOException

internal data class OmdbFacts(
    val imdb: String?, val tomatoes: String?, val metascore: String?, val awards: String?, val age: String?,
) {
    fun fill(item: CatalogItem, tmdbAge: String): CatalogItem = item.copy(
        awards = item.awards.takeIf(::present) ?: awards.orEmpty(),
        certification = if (present(item.certification) || present(tmdbAge)) item.certification else age.orEmpty(),
    )

    fun scores(primary: MdbListRatings?, hasRating: Boolean): MdbListRatings {
        val current = primary ?: MdbListRatings()
        return current.copy(
            imdb = current.imdb ?: imdb.takeUnless { hasRating },
            tomatoes = current.tomatoes ?: tomatoes,
            metacritic = current.metacritic ?: metascore,
        )
    }
}

private fun present(value: String) = value.isNotBlank() && !value.equals("N/A", true) && !value.equals("null", true)

internal object Omdb {
    const val KEY = "omdb_api_key"
    const val WEEK = 7L * 24 * 60 * 60 * 1000
    private val locks = List(16) { Mutex() }

    fun request(key: String, id: String, endpoint: String = "https://www.omdbapi.com/"): Request =
        Request.Builder().url(endpoint.toHttpUrl().newBuilder().addQueryParameter("apikey", key.trim())
            .addQueryParameter("i", id).build()).build()

    fun parse(json: JSONObject, id: String): OmdbFacts? {
        if (!json.optBoolean("Response") || json.optString("imdbID") != id) return null
        fun field(name: String) = json.optString(name).trim().takeIf(::present)
        val rt = json.optJSONArray("Ratings").objects().firstOrNull { it.optString("Source") == "Rotten Tomatoes" }
            ?.optString("Value")?.takeIf { it.endsWith("%") && it.dropLast(1).toIntOrNull() in 0..100 }
        return OmdbFacts(field("imdbRating")?.takeIf { (it.toDoubleOrNull() ?: -1.0) in 0.0..10.0 },
            rt, field("Metascore")?.takeIf { it.toIntOrNull() in 0..100 }, field("Awards"), field("Rated"))
    }

    /** One cache file per IMDb ID. Neither request URLs nor keys are written to disk. */
    suspend fun lookup(cache: File, key: String, id: String, online: Boolean,
        fetch: suspend () -> String? = { Online.omdb(request(key, id)) }): OmdbFacts? = withContext(Dispatchers.IO) {
        if (key.isBlank() || !id.matches(Regex("tt[0-9]{1,16}"))) return@withContext null
        locks[Math.floorMod(id.hashCode(), locks.size)].withLock {
            val file = File(cache, "omdb/$id.json")
            if (file.isFile && System.currentTimeMillis() - file.lastModified() in 0 until WEEK) {
                runCatching { parse(JSONObject(file.readText()), id) }.getOrNull()?.let { return@withLock it }
            }
            if (!online) return@withLock null
            val raw = try { fetch() } catch (_: IOException) { null } ?: return@withLock null
            val json = runCatching { JSONObject(raw) }.getOrNull() ?: return@withLock null
            val result = parse(json, id) ?: return@withLock null
            runCatching {
                file.parentFile?.mkdirs()
                val saved = JSONObject()
                for (name in listOf("Response", "imdbID", "Ratings", "imdbRating", "Metascore", "Awards", "Rated")) {
                    saved.put(name, json.opt(name))
                }
                file.writeText(saved.toString())
            }
            result
        }
    }
}
