package com.pova.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.pova.ui.data.CatalogItem
import kotlinx.coroutines.delay
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

/** Counts how often a connection came back. What failed without one is asked for again. */
object Connection {
    var round by mutableIntStateOf(0)
        private set
    fun cameBack() { round++ }
}

/** One picture on the screen. A stumble is not the last word: it is asked for again while it is seen, less and less often, and when a connection comes back. */
internal class PictureTry {
    /** Another number is another request. */
    var number by mutableIntStateOf(0)
        private set
    var failed by mutableStateOf(false)
        private set
    var arrived by mutableStateOf(false)
        private set
    /** The name stands in from the first failure on, so that it does not blink with every try. */
    var everFailed by mutableStateOf(false)
        private set
    /** The server says that there is no such picture. */
    var gone by mutableStateOf(false)
        private set
    /** It was asked often enough, until a connection comes back. */
    var gaveUp by mutableStateOf(false)
        private set
    private var pauses = PAUSES.iterator()
    private var round = Connection.round

    fun onSuccess() { arrived = true }
    fun onError(why: Throwable) {
        gone = (why as? coil3.network.HttpException)?.response?.code in listOf(403, 404, 410)
        everFailed = true
        failed = true
    }

    suspend fun askAgain(now: Int) {
        val isBack = now != round
        if (isBack) { round = now; pauses = PAUSES.iterator(); gaveUp = false }
        if (!failed || gone) return
        if (!isBack) {
            if (!pauses.hasNext()) { gaveUp = true; return }
            delay(pauses.next())
        }
        failed = false
        number++
    }

    private companion object { val PAUSES = listOf(2_000L, 8_000L, 25_000L) }
}

@Composable
internal fun rememberPictureTry(url: String?): PictureTry {
    val one = remember(url) { PictureTry() }
    if (one.failed) LaunchedEffect(one, one.number, Connection.round) { one.askAgain(Connection.round) }
    return one
}

/** A poster found by the number of the title, for when the one of the add-on is missing or gone. */
internal val CatalogItem.sparePoster: String?
    get() = (imdbKey?.takeIf { it.matches(NUMBER) } ?: id.takeIf { it.matches(NUMBER) })?.let { "https://images.metahub.space/poster/medium/$it/img" }
private val NUMBER = Regex("tt[0-9]+")

/** Picture servers stumble as well. A quick no is asked twice more before anybody sees it. */
internal class PatientPictures(private val pauses: List<Long> = listOf(300L, 900L)) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        for (pause in pauses) {
            val from = System.nanoTime()
            try {
                val answer = chain.proceed(chain.request())
                if (answer.code != 429 && answer.code < 500) return answer
                answer.close()
            } catch (e: IOException) {
                // One that was slow already has used up its patience.
                if (chain.call().isCanceled() || System.nanoTime() - from > 4_000_000_000L) throw e
            }
            Thread.sleep(pause)
            if (chain.call().isCanceled()) throw IOException("Canceled")
        }
        return chain.proceed(chain.request())
    }
}
