package com.pova.ui.data

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.CacheControl
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Where long calculations run, so that they never hold up drawing. Tests run them in place. */
object Work {
    @Volatile var heavy: CoroutineDispatcher = Dispatchers.Default
}

/**
 * TMDB and MDBList. Their answers stay on the phone for a while: that saves battery and data, keeps under the daily
 * limits, and a page that was open before is there at once.
 */
object Online {
    const val HOUR = 3_600
    const val DAY = 24 * HOUR

    private class Keep(val seconds: Int)
    @Volatile private var folder: File? = null

    fun start(context: Context) {
        folder = File(context.cacheDir, "answers")
    }

    private val client by lazy {
        OkHttpClient.Builder()
            .dns(TmdbDns.shared)
            .cache(folder?.let { Cache(it, 24L * 1024 * 1024) })
            .dispatcher(Dispatcher().apply { maxRequests = 12; maxRequestsPerHost = 8 })
            .connectTimeout(6, TimeUnit.SECONDS).callTimeout(12, TimeUnit.SECONDS)
            .addNetworkInterceptor { chain ->
                val answer = chain.proceed(chain.request())
                val keep = chain.request().tag(Keep::class.java)
                if (keep == null || !answer.isSuccessful) answer else answer.newBuilder()
                    .removeHeader("Pragma").removeHeader("Vary").removeHeader("Expires").removeHeader("Age")
                    .header("Cache-Control", "max-age=${keep.seconds}").build()
            }
            .build()
    }

    /** Work for lists and rows, as in `withContext(Online.InBackground)`. It has its own few connections, so an open page never waits behind it. */
    object InBackground : AbstractCoroutineContextElement(Lane), CoroutineContext.Element
    private object Lane : CoroutineContext.Key<InBackground>

    private val background by lazy { client.newBuilder().dispatcher(Dispatcher().apply { maxRequests = 4; maxRequestsPerHost = 2 }).build() }

    /** The parts of a page ask the same things at the same moment. The second one waits, and finds the answer on the phone. */
    private val turns = List(64) { Mutex() }

    fun clear() { client.cache?.evictAll() }

    /** Only reuse external IDs already resolved on this device. Never contact a server. */
    internal suspend fun cachedImdb(url: String): String? = try {
        val request = Request.Builder().url(url).cacheControl(CacheControl.FORCE_CACHE).build()
        read(request, background)?.let { JSONObject(it).optString("imdb_id") }
    } catch (_: IOException) {
        null
    } catch (_: org.json.JSONException) {
        null
    }

    /** Null when there is no usable answer. Leaving the page stops the request. */
    suspend fun text(url: String, bearer: String? = null, keep: Int = DAY): String? = withContext(Dispatchers.IO) {
        val isBackground = currentCoroutineContext()[Lane] != null
        val http = if (isBackground) background else client
        suspend fun ask() = try {
            val request = Request.Builder().url(url).header("Accept", "application/json").tag(Keep::class.java, Keep(keep))
                .apply { bearer?.let { header("Authorization", "Bearer $it") } }.build()
            try {
                try {
                    read(request, http, isLast = false)
                } catch (e: Stumbled) {
                    // Too busy for a moment. Asked once more, and after that an old answer has to do.
                    kotlinx.coroutines.delay(600)
                    read(request, http, isLast = false)
                }
            } catch (e: IOException) {
                // Without a connection an old answer is better than none.
                read(request.newBuilder().cacheControl(CacheControl.FORCE_CACHE).build(), http)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
        // Never behind the same question from the other lane.
        if (isBackground || folder == null) ask() else turns[Math.floorMod(url.hashCode(), turns.size)].withLock { ask() }
    }

    private val direct by lazy { client.newBuilder().cache(null).followRedirects(false).build() }
    internal suspend fun omdb(request: Request) = read(request, direct)

    private class Stumbled : IOException("The server is busy")
    private suspend fun read(request: Request, http: OkHttpClient, isLast: Boolean = true): String? = http.newCall(request).answer().use {
        if (!isLast && (it.code == 429 || it.code >= 500)) throw Stumbled()
        if (it.isSuccessful) it.body?.string() else null
    }

    suspend fun json(url: String, bearer: String? = null, keep: Int = DAY): JSONObject? =
        text(url, bearer, keep)?.let { raw -> withContext(Dispatchers.IO) { runCatching { JSONObject(raw).withoutGaps() }.getOrNull() } }

    private suspend fun Call.answer(): Response = suspendCancellableCoroutine { waiting ->
        waiting.invokeOnCancellation { cancel() }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) { if (waiting.isActive) waiting.resumeWithException(e) }
            override fun onResponse(call: Call, response: Response) { if (waiting.isActive) waiting.resume(response) else response.close() }
        })
    }
}

internal fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull(::optJSONObject)
