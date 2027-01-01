package com.pova.ui.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.pova.ui.BuildConfig
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder

/** One subtitle file at OpenSubtitles. */
data class FoundSubtitle(val file: Long, val language: String, val release: String, val downloads: Int, val forDeaf: Boolean)

/** Why there is no subtitle, in words for the player. */
class SubtitleProblem(override val message: String) : IOException(message)

/**
 * Subtitles from OpenSubtitles.com, with the person's own free key. Searching needs only the key. Every file that is
 * fetched counts for the day, so nothing is fetched before somebody picks it, and never twice.
 */
class OpenSubtitles(private val storage: PovaStorage, private val home: String = "https://api.opensubtitles.com/api/v1") {
    var key by mutableStateOf(storage.getString(KEY, "")); private set
    var isOn by mutableStateOf(storage.getBool(ON, true)); private set
    /** The name of the account; empty without one. */
    var account by mutableStateOf(storage.getString(NAME, "")); private set
    var languages by mutableStateOf(storage.getString(LANGUAGES, "").split(',').filter { it in names }.toSet().ifEmpty { usual() }); private set
    val isReady get() = isOn && key.isNotBlank()

    private val links = mutableMapOf<Long, String>()

    fun saveKey(new: String) {
        key = new.trim()
        storage.saveString(KEY, key)
        switch(key.isNotEmpty())
        if (key.isEmpty()) logOut()
    }
    fun switch(on: Boolean) { isOn = on; storage.saveBool(ON, on) }
    fun pick(language: String, on: Boolean) {
        val next = if (on) languages + language else languages - language
        if (next.isEmpty()) return
        languages = next
        storage.saveString(LANGUAGES, next.joinToString(","))
    }
    fun logOut() {
        account = ""
        listOf(NAME, PASSWORD, TOKEN, HOST).forEach { storage.saveString(it, "") }
    }

    /** A backup was read. */
    fun reload() {
        key = storage.getString(KEY, "")
        isOn = storage.getBool(ON, true)
        languages = storage.getString(LANGUAGES, "").split(',').filter { it in names }.toSet().ifEmpty { usual() }
    }

    suspend fun logIn(name: String, password: String) = online {
        enter(name.trim(), password)
        storage.saveString(NAME, name.trim())
        storage.saveString(PASSWORD, password)
        account = name.trim()
    }

    /** The best few for each chosen language, in the order of the languages. */
    suspend fun find(item: CatalogItem, spot: EpisodeSpot?): List<FoundSubtitle> = online {
        val isEpisode = spot != null
        if (!isEpisode && item.isSeries) return@online emptyList()
        val imdb = item.imdbId?.removePrefix("tt")?.trimStart('0')?.ifEmpty { null }
        val ask = sortedMapOf("languages" to languages.sorted().joinToString(","))
        if (spot != null) { ask["season_number"] = "${spot.season}"; ask["episode_number"] = "${spot.episode}" }
        when {
            imdb != null -> ask[if (isEpisode) "parent_imdb_id" else "imdb_id"] = imdb
            else -> {
                ask["query"] = item.title.lowercase()
                ask["type"] = if (isEpisode) "episode" else "movie"
                if (!isEpisode) item.year.take(4).toIntOrNull()?.let { ask["year"] = "$it" }
            }
        }
        // The service sends everything back that is not in the order of the alphabet.
        val answer = send("subtitles?" + ask.entries.joinToString("&") { (name, value) -> "$name=" + URLEncoder.encode(value, "UTF-8").replace("%2C", ",") })
        if (answer.code == 401 || answer.code == 403) throw SubtitleProblem("OpenSubtitles refused the key. Check it in Settings, under Add-ons.")
        val rows = answer.data().optJSONArray("data").objects().mapNotNull { row ->
            val about = row.optJSONObject("attributes") ?: return@mapNotNull null
            val file = about.optJSONArray("files").objects().singleOrNull()?.optLong("file_id")?.takeIf { it > 0 } ?: return@mapNotNull null
            if (about.optBoolean("machine_translated") || about.optBoolean("ai_translated")) return@mapNotNull null
            // Asked for by name, others with a similar name come too.
            if (imdb == null) {
                val feature = about.optJSONObject("feature_details") ?: return@mapNotNull null
                if (foldedName(feature.optString(if (isEpisode) "parent_title" else "title")) != foldedName(item.title)) return@mapNotNull null
            }
            FoundSubtitle(file, about.optString("language").lowercase(), about.optString("release").trim(), about.optInt("download_count"), about.optBoolean("hearing_impaired"))
        }
        val order = languages.toList()
        rows.distinctBy { it.file }.filter { it.language in languages }.groupBy { it.language }.toList().sortedBy { order.indexOf(it.first) }
            .flatMap { (_, some) -> some.sortedByDescending { it.downloads }.take(EACH) }
    }

    /** The address of the chosen file. It works for a few hours. */
    suspend fun linkOf(found: FoundSubtitle): String = links[found.file] ?: online {
        val wish = JSONObject().put("file_id", found.file).put("sub_format", "srt")
        if (account.isNotEmpty() && storage.getString(TOKEN, "").isEmpty()) again()
        var answer = send("download", wish, storage.getString(TOKEN, ""))
        if (answer.code == 401 && account.isNotEmpty()) {
            again()
            answer = send("download", wish, storage.getString(TOKEN, ""))
        }
        val told = runCatching { JSONObject(answer.body) }.getOrDefault(JSONObject())
        val link = told.optString("link")
        if (answer.code in 200..299 && link.startsWith("https://")) return@online link
        val isUsedUp = answer.code == 407 || told.has("remaining") && told.optInt("remaining") <= 0
        throw SubtitleProblem(
            when {
                isUsedUp && account.isEmpty() -> "No more subtitles today without an account. Add yours in Settings, under Add-ons."
                isUsedUp -> "You have used all your OpenSubtitles downloads for today."
                account.isEmpty() && answer.code in listOf(401, 403, 406) -> "OpenSubtitles wants an account for this. Add yours in Settings, under Add-ons."
                answer.code == 401 || answer.code == 403 -> "OpenSubtitles refused the key. Check it in Settings, under Add-ons."
                else -> BUSY
            },
        )
    }.also { links[found.file] = it }

    private fun again() = enter(account, storage.getString(PASSWORD, ""))

    private fun enter(name: String, password: String) {
        val answer = send("login", JSONObject().put("username", name).put("password", password), isLogin = true)
        if (answer.code == 401 || answer.code == 400) throw SubtitleProblem("The name or the password is not right.")
        if (answer.code == 403) throw SubtitleProblem("OpenSubtitles refused the key. Check it in Settings, under Add-ons.")
        val told = answer.data()
        val token = told.optString("token")
        if (token.isEmpty()) throw SubtitleProblem(BUSY)
        storage.saveString(TOKEN, token)
        // Paying members are sent to a server of their own.
        storage.saveString(HOST, told.optString("base_url").takeIf { it.matches(Regex("[a-z0-9-]+\\.opensubtitles\\.com")) }.orEmpty())
    }

    private class Answer(val code: Int, val body: String) {
        fun data(): JSONObject = if (code in 200..299) runCatching { JSONObject(body) }.getOrNull() ?: throw SubtitleProblem(BUSY) else throw SubtitleProblem(BUSY)
    }

    private fun send(path: String, body: JSONObject? = null, token: String = "", isLogin: Boolean = false): Answer {
        val host = if (token.isEmpty() || isLogin) "" else storage.getString(HOST, "")
        val base = if (host.isEmpty()) home else "https://$host/api/v1"
        val request = Request.Builder().url("$base/$path").header("Api-Key", key).header("User-Agent", AGENT).header("Accept", "application/json")
            .apply { if (token.isNotEmpty()) header("Authorization", "Bearer $token") }
            .apply { if (body != null) post(body.toString().toRequestBody("application/json".toMediaType())) }.build()
        return client.newCall(request).execute().use { Answer(it.code, it.body?.string().orEmpty()) }
    }

    private suspend fun <T> online(work: suspend () -> T): T = withContext(Dispatchers.IO) {
        try { work() } catch (e: CancellationException) { throw e } catch (e: SubtitleProblem) { throw e } catch (_: Exception) { throw SubtitleProblem(BUSY) }
    }

    /** The language of pova, the one of the phone, and English. */
    private fun usual() = listOf(Lang.current.code, java.util.Locale.getDefault().language, "en").filter { it in names }.toSet()

    companion object {
        const val AGENT = "pova v" + BuildConfig.VERSION_NAME
        private const val BUSY = "OpenSubtitles does not answer. Try again later."
        private const val EACH = 5
        private const val KEY = "opensubtitles_key"
        private const val NAME = "opensubtitles_name"
        private const val PASSWORD = "opensubtitles_password"
        private const val TOKEN = "opensubtitles_token"
        private const val HOST = "opensubtitles_host"
        private const val ON = "opensubtitles_on"
        private const val LANGUAGES = "opensubtitles_languages"
        /** Never written into a backup. */
        val secrets = setOf(KEY, NAME, PASSWORD, TOKEN, HOST)
        private val client by lazy { OkHttpClient.Builder().connectTimeout(8, TimeUnit.SECONDS).callTimeout(15, TimeUnit.SECONDS).build() }

        /** What can be chosen, by the short name OpenSubtitles uses. */
        val names = linkedMapOf(
            "en" to "English", "hi" to "Hindi", "te" to "Telugu", "ta" to "Tamil", "ml" to "Malayalam", "bn" to "Bengali", "ur" to "Urdu",
            "ar" to "Arabic", "zh-cn" to "Chinese", "fr" to "French", "de" to "German", "id" to "Indonesian", "it" to "Italian", "ja" to "Japanese",
            "ko" to "Korean", "pt-br" to "Portuguese", "ru" to "Russian", "es" to "Spanish", "tr" to "Turkish",
        )
    }
}
