package com.pova.ui.player

import androidx.compose.runtime.mutableStateMapOf
import androidx.media3.common.PlaybackException
import androidx.media3.datasource.HttpDataSource
import java.net.SocketTimeoutException

/** Never persisted, probed or logged. Shared by the picker and the active player. */
internal class FailedSources {
    private val failed = mutableStateMapOf<String, String>()
    operator fun get(url: String?) = url?.let { failed[it] }
    fun playing(url: String?) { if (url != null) failed.remove(url) }
    fun record(url: String?, error: PlaybackException) {
        if (url.isNullOrEmpty() || error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) return
        val causes = generateSequence(error.cause) { it.cause }.take(12).toList()
        val code = causes.filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()?.responseCode
        if (failed.size >= 200 && url !in failed) failed.remove(failed.keys.first())
        failed[url] = when {
            code != null -> "Failed · $code"
            causes.any { it is SocketTimeoutException } ||
                error.errorCode == PlaybackException.ERROR_CODE_TIMEOUT ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> "Timed out"
            else -> "Playback failed"
        }
    }
}
