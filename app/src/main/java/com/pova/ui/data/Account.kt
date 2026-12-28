package com.pova.ui.data

import com.pova.ui.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/** One kind of thing kept in an account, in order: a key, and its facts. Nothing in it is ever null or empty. */
typealias Kept = LinkedHashMap<String, Map<String, String>>

/** Everything an account keeps, by kind: "saved", "watched" and so on. */
typealias KeptAll = Map<String, Kept>

/** Newest first, so something new goes to the top. */
private fun newestFirst(kind: String) = kind.substringBefore('@').let { it == "saved" || it == "progress" || it.startsWith("list:") }

/**
 * What both sides changed since they last agreed on [base]: [theirs], with every change of [mine] on top.
 * Without a [base] nothing is known to be removed, and what both have stays as the account has it.
 */
fun merged(base: KeptAll?, mine: KeptAll, theirs: KeptAll): KeptAll = (theirs.keys + mine.keys).associateWith { kind ->
    val before = base?.get(kind).orEmpty()
    val here = mine[kind].orEmpty()
    val there = theirs[kind].orEmpty()
    fun changedHere(key: String) = if (base == null) key !in there else here[key] != before[key]
    val fresh = here.filterKeys { it !in there && changedHere(it) }
    val stays = there.mapNotNull { (key, value) -> (if (changedHere(key)) here[key] else value)?.let { key to it } }
    val moved = if (newestFirst(kind)) stays.filter { (key, _) -> base != null && changedHere(key) } else emptyList()
    val front = here.keys.mapNotNull { key -> fresh[key]?.let { key to it } ?: moved.firstOrNull { it.first == key } }
    val rest = stays - moved.toSet()
    Kept().apply { putAll(if (newestFirst(kind)) front + rest else rest + front) }
}

/** Tells that the account was written by a pova where every profile has its own library, under "saved@p2" and so on. */
const val PER_PERSON = "per_person"

/** 1.0.0 knows one library, and throws away the others when it writes. They were not deleted by anybody, so they come back from [base]. */
fun KeptAll.withOthersFrom(base: KeptAll?): KeptAll =
    if (base == null || PER_PERSON !in base || PER_PERSON in this) this else base.filterKeys { '@' in it || it == PER_PERSON } + this

/** The same things in the same order. */
fun KeptAll.sameAs(other: KeptAll) = (keys + other.keys).all { this[it].orEmpty().entries.toList() == other[it].orEmpty().entries.toList() }

fun KeptAll.toJson(): String = JSONObject().also { all ->
    forEach { (kind, rows) ->
        if (rows.isNotEmpty()) all.put(kind, JSONArray(rows.map { (key, facts) -> JSONObject().put("k", key).also { row -> if (facts.isNotEmpty()) row.put("v", JSONObject(facts)) } }))
    }
}.toString()

fun keptFrom(json: String): KeptAll {
    val all = JSONObject(json)
    return all.keys().asSequence().associateWith { kind ->
        val rows = all.optJSONArray(kind) ?: JSONArray()
        Kept().apply {
            for (i in 0 until rows.length()) {
                val row = rows.optJSONObject(i) ?: continue
                val facts = row.optJSONObject("v")
                put(row.getString("k"), facts?.keys()?.asSequence()?.associateWith { facts.getString(it) }.orEmpty())
            }
        }
    }
}

/** What an account remembers about a title. An add-on's address can hold somebody's key, so it is left out. */
fun CatalogItem.kept(): Map<String, String> = buildMap {
    fun add(name: String, value: String?) { if (!value.isNullOrBlank()) put(name, value) }
    add("id", id); add("type", type); add("title", title); add("poster", posterUrl); add("back", backgroundUrl); add("logo", logoUrl)
    add("shape", posterShape.takeIf { it != "poster" }); add("year", year); add("rating", rating); add("genres", genres.joinToString("\n")); add("imdb", imdbKey)
    add("episode", lastEpisodeId); add("label", lastEpisodeLabel)
    if (durationMs > 0L) { add("at", positionMs.toString()); add("of", durationMs.toString()) }
}

fun Map<String, String>.toItem(known: CatalogItem?): CatalogItem? {
    val id = get("id") ?: return null
    val title = get("title") ?: return null
    // What only this device knows, such as the add-on, stays.
    val from = known ?: CatalogItem(id = id, type = get("type") ?: "movie", title = title, posterUrl = null, backgroundUrl = null, addonBaseUrl = "", addonName = "", description = "", year = "", rating = "", genres = emptyList())
    return from.copy(
        title = title, posterUrl = get("poster"), backgroundUrl = get("back"), logoUrl = get("logo"), posterShape = get("shape") ?: "poster",
        year = get("year").orEmpty(), rating = get("rating").orEmpty(), genres = get("genres")?.split("\n").orEmpty(), imdbKey = get("imdb"),
        lastEpisodeId = get("episode"), lastEpisodeLabel = get("label"), positionMs = get("at")?.toLongOrNull() ?: 0L, durationMs = get("of")?.toLongOrNull() ?: 0L,
    )
}

/** Why something did not work, in the words of the service, such as EMAIL_EXISTS. */
class AccountError(val code: Int, val reason: String) : IOException("$code $reason") {
    /** The login itself is no longer good, for example after the password was changed. */
    val isLoggedOut get() = reason in setOf("TOKEN_EXPIRED", "USER_DISABLED", "USER_NOT_FOUND", "INVALID_REFRESH_TOKEN")
}

/**
 * Somebody's account at Firebase, over its web addresses: only what the free plan has.
 * Its login lives in [folder], which must not be part of any backup.
 */
class PovaAccount(
    folder: File,
    private val key: String = BuildConfig.FIREBASE_KEY, private val project: String = BuildConfig.FIREBASE_PROJECT,
    private val logins: String = "https://identitytoolkit.googleapis.com/v1", private val tokens: String = "https://securetoken.googleapis.com/v1",
    private val documents: String = "https://firestore.googleapis.com/v1",
) {
    /** Without a Firebase project behind it, nothing of this is shown. */
    val isReady = key.isNotBlank() && project.isNotBlank()
    private val file = File(folder, "account.json")
    private var own = runCatching { JSONObject(file.readText()) }.getOrDefault(JSONObject())
    private var access = ""
    private var accessUntil = 0L
    private val syncing = Mutex()

    val email: String? get() = own.optString("email").takeIf { isLoggedIn }
    val isLoggedIn get() = own.optString("refresh").isNotEmpty()
    /** Logged in with Google, so there is no password to ask for. */
    val isGoogle get() = own.optBoolean("google")
    val lastSync get() = own.optLong("synced")

    private fun remember(change: JSONObject.() -> Unit) {
        own = JSONObject(own.toString()).apply(change)
        val next = File(file.path + ".new")
        next.writeText(own.toString())
        next.renameTo(file)
    }

    fun logOut() {
        own = JSONObject()
        access = ""
        file.delete()
    }

    suspend fun signUp(email: String, password: String) = enter("accounts:signUp", email, password)
    suspend fun logIn(email: String, password: String) = enter("accounts:signInWithPassword", email, password)

    private suspend fun enter(path: String, email: String, password: String) {
        accept(send("POST", "$logins/$path?key=$key", JSONObject().put("email", email.trim()).put("password", password).put("returnSecureToken", true)), email.trim(), isGoogle = false)
    }

    /** Makes the account when there is none yet. */
    suspend fun logInWithGoogle(google: GoogleLogin) {
        val proof = "id_token=" + java.net.URLEncoder.encode(google.token, "UTF-8") + "&providerId=google.com"
        val answer = send("POST", "$logins/accounts:signInWithIdp?key=$key", JSONObject().put("postBody", proof).put("requestUri", "http://localhost").put("returnIdpCredential", true).put("returnSecureToken", true))
        if (answer.optString("idToken").isEmpty()) throw AccountError(400, answer.optString("errorMessage", "GOOGLE_FAILED"))
        accept(answer, google.email, isGoogle = true)
    }

    private fun accept(answer: JSONObject, email: String, isGoogle: Boolean) {
        accept(answer.getString("idToken"), answer.optLong("expiresIn", 3600L))
        remember {
            // Somebody else's account: nothing agreed on before counts any more.
            if (optString("uid") != answer.getString("localId")) { remove("base"); remove("synced") }
            put("uid", answer.getString("localId")).put("email", answer.optString("email", email)).put("refresh", answer.getString("refreshToken")).put("google", isGoogle)
        }
    }

    suspend fun sendPasswordEmail(email: String, language: String) {
        try {
            send("POST", "$logins/accounts:sendOobCode?key=$key", JSONObject().put("requestType", "PASSWORD_RESET").put("email", email.trim()), language = language)
        } catch (e: AccountError) {
            // Who has an account is nobody else's business.
            if (e.reason != "EMAIL_NOT_FOUND") throw e
        }
    }

    /** Removes everything online. The password is needed again, so a borrowed phone cannot do it. */
    suspend fun delete(password: String) = syncing.withLock { logIn(own.getString("email"), password); deleteAll() }

    /** The same, for who logs in with Google: they choose their account again. */
    suspend fun delete(google: GoogleLogin) = syncing.withLock {
        // Another account must not be made, and certainly not be deleted.
        if (!google.email.equals(email, ignoreCase = true)) throw AccountError(400, "OTHER_ACCOUNT")
        logInWithGoogle(google)
        deleteAll()
    }

    private suspend fun deleteAll() {
        try { send("DELETE", document, null, token()) } catch (e: AccountError) { if (e.code != 404) throw e }
        send("POST", "$logins/accounts:delete?key=$key", JSONObject().put("idToken", token()))
        logOut()
    }

    private fun accept(token: String, seconds: Long) {
        access = token
        accessUntil = System.currentTimeMillis() + (seconds - 120L) * 1_000L
    }

    private suspend fun token(): String {
        if (access.isEmpty() || System.currentTimeMillis() > accessUntil) {
            val answer = send("POST", "$tokens/token?key=$key", FormBody.Builder().add("grant_type", "refresh_token").add("refresh_token", own.optString("refresh")).build(), null, null)
            accept(answer.getString("id_token"), answer.optString("expires_in", "3600").toLongOrNull() ?: 3600L)
            remember { put("refresh", answer.getString("refresh_token")) }
        }
        return access
    }

    private val document get() = "$documents/projects/$project/databases/(default)/documents/users/${own.getString("uid")}"

    /**
     * Brings [read] and the account together. [apply] gets the result, and must put it into the app without a pause.
     * It reads one document, and writes it only when something changed.
     */
    suspend fun sync(read: () -> KeptAll, apply: (KeptAll) -> Unit) = syncing.withLock {
        repeat(TRIES) { attempt ->
            val mine = read()
            val found = try { send("GET", document, null, token()) } catch (e: AccountError) { if (e.code == 404) null else throw e }
            val text = found?.optJSONObject("fields")?.optJSONObject("data")?.optString("stringValue").orEmpty()
            val theirs = if (text.isEmpty()) emptyMap() else keptFrom(text)
            val base = own.optString("base").takeIf { it.isNotEmpty() }?.let(::keptFrom)
            // An account that was emptied elsewhere starts again from what is here.
            val both = merged(base.takeIf { text.isNotEmpty() }, mine, if (text.isEmpty()) theirs else theirs.withOthersFrom(base))
            val next = both.toJson()
            if (!both.sameAs(theirs)) {
                if (next.toByteArray().size > MOST) throw AccountError(413, "TOO_MUCH")
                val only = found?.getString("updateTime")?.let { "currentDocument.updateTime=" + java.net.URLEncoder.encode(it, "UTF-8") } ?: "currentDocument.exists=false"
                try {
                    send("PATCH", "$document?$only", JSONObject().put("fields", JSONObject().put("data", JSONObject().put("stringValue", next))), token())
                } catch (e: AccountError) {
                    // Another device was faster: read again.
                    if (attempt < TRIES - 1 && (e.code == 409 || e.code == 412 || e.reason.contains("base version") || e.reason.contains("exists"))) return@repeat
                    throw e
                }
            }
            // Something may have changed here while this was under way.
            apply(merged(mine, read(), both))
            withContext(Dispatchers.IO) { remember { put("base", next).put("synced", System.currentTimeMillis()) } }
            return@withLock
        }
    }

    private suspend fun send(method: String, url: String, body: JSONObject?, token: String? = null, language: String? = null) =
        send(method, url, body?.toString()?.toRequestBody("application/json".toMediaType()), token, language)

    private suspend fun send(method: String, url: String, body: RequestBody?, token: String?, language: String?): JSONObject = runInterruptible(Dispatchers.IO) {
        val request = Request.Builder().url(url).method(method, body).apply {
            token?.let { header("Authorization", "Bearer $it") }
            language?.let { header("X-Firebase-Locale", it) }
        }.build()
        http.newCall(request).execute().use {
            val text = it.body?.string().orEmpty()
            if (!it.isSuccessful) {
                val why = runCatching { JSONObject(text).getJSONObject("error").getString("message") }.getOrDefault("")
                // "WEAK_PASSWORD : Password should be…"
                throw AccountError(it.code, why.substringBefore(" : ").trim())
            }
            if (text.isBlank()) JSONObject() else JSONObject(text)
        }
    }

    companion object {
        private const val TRIES = 3
        /** Firestore takes one megabyte. */
        private const val MOST = 950_000
        private val http by lazy { OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS).build() }
    }
}
