@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.pova.ui.player

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import com.pova.ui.data.StreamSource
import com.pova.ui.model.PlayerSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The container a stream's address suggests, or null when only the server can tell. */
fun streamMimeType(url: String): String? {
    val path = url.substringBefore('?').substringBefore('#').lowercase()
    return when {
        path.endsWith(".m3u8") -> MimeTypes.APPLICATION_M3U8
        path.endsWith(".mpd") -> MimeTypes.APPLICATION_MPD
        path.endsWith(".mkv") -> MimeTypes.APPLICATION_MATROSKA
        path.endsWith(".webm") -> MimeTypes.APPLICATION_WEBM
        path.endsWith(".mp4") || path.endsWith(".m4v") -> MimeTypes.APPLICATION_MP4
        path.endsWith(".ts") -> MimeTypes.VIDEO_MP2T
        else -> null
    }
}

fun failureKind(error: PlaybackException): FailureKind {
    val http = generateSequence(error.cause) { it.cause }.filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()
    return when {
        error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW -> FailureKind.LIVE_EDGE
        // Too busy or broken for the moment is worth another try; refused or missing is not.
        http != null -> if (http.responseCode >= 500 || http.responseCode in setOf(408, 429)) FailureKind.NETWORK else FailureKind.SOURCE
        error.errorCode in setOf(
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
            PlaybackException.ERROR_CODE_TIMEOUT,
        ) -> FailureKind.NETWORK
        error.errorCode in 4000..4999 -> FailureKind.DECODER
        else -> FailureKind.SOURCE
    }
}

/** What went wrong, for people. What the player itself says is "Source error". */
internal fun problemWords(kind: FailureKind, isChannel: Boolean): String = when {
    kind == FailureKind.DECODER -> "This device can't play this kind of video."
    kind != FailureKind.SOURCE -> "The server does not answer. Check your connection."
    isChannel -> "It may be off the air, or not available where you are."
    else -> "This source does not work any more. Another one may."
}

fun PlayerSession.mediaItem(): MediaItem = MediaItem.Builder()
    .setUri(stream.url.orEmpty())
    .setMimeType(streamMimeType(stream.url.orEmpty())?.takeIf { it == MimeTypes.APPLICATION_M3U8 || it == MimeTypes.APPLICATION_MPD })
    .setMediaMetadata(
        MediaMetadata.Builder()
            .setTitle(item.title)
            .setSubtitle(episodeLabel.takeIf { it != item.title })
            .setArtworkUri((item.posterUrl ?: item.backgroundUrl)?.let(Uri::parse))
            .build(),
    )
    .build()

/**
 * How much of a film may wait in memory. By itself the player takes up to 144 MB, whatever the phone gives an app, and a film
 * in 4K fills that. Together with the pictures of Home that was more than many phones have, and the app closed.
 */
internal fun bufferBytes(context: Context): Int {
    val megabytes = context.getSystemService(android.app.ActivityManager::class.java)?.memoryClass ?: 128
    return (megabytes / 4).coerceIn(24, 128) * 1024 * 1024
}

/** One source being played: the player itself, its media session, and recovery when the stream fails. */
class PlayerEngine(
    private val context: Context,
    private val scope: CoroutineScope,
    private val session: PlayerSession,
    preferHardware: Boolean,
    switchesLeft: Int,
    startAt: Long = session.item.positionMs,
    private val onFailure: (PlaybackException) -> Unit = {},
    private val onPlaying: () -> Unit = {},
    private val onSwitchSource: (positionMs: Long) -> Boolean,
) {
    private val policy = RecoveryPolicy(switchesLeft)
    val subtitleTiming = SubtitleTiming()
    @Volatile private var softwareFirst = !preferHardware
    private var recovery: Job? = null
    private var media: MediaSession? = null

    var error by mutableStateOf<String?>(null)
        private set
    var isRecovering by mutableStateOf(false)
        private set

    val player: ExoPlayer = ExoPlayer.Builder(context, renderers(context))
        .setMediaSourceFactory(DefaultMediaSourceFactory(dataSource(context, session.stream)))
        .setLoadControl(DefaultLoadControl.Builder().setBufferDurationsMs(30_000, 60_000, 2_500, 7_500).setTargetBufferBytes(bufferBytes(context)).build())
        .setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
            /* handleAudioFocus = */ true,
        )
        .setHandleAudioBecomingNoisy(true)
        .setWakeMode(C.WAKE_MODE_NETWORK)
        .build()

    init {
        player.setMediaItem(session.mediaItem())
        if (startAt > 0L && !session.item.isLive) player.seekTo(startAt)
        player.addListener(object : Player.Listener {
            override fun onPlayerError(e: PlaybackException) { onFailure(e); recover(e) }
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) { onPlaying(); policy.onProgress() }
            }
        })
    }

    fun start() {
        // Headset buttons, Bluetooth controls and the system all talk to this session.
        media = MediaSession.Builder(context, player).setId("pova-player").build()
        player.prepare()
        player.playWhenReady = true
    }

    /** True while [rest] holds the player still. */
    var isResting = false
        private set

    /** Lets go of the decoder and the connection. A paused channel would go on loading for as long as the app exists. The place and the chosen tracks stay. */
    fun rest() {
        if (isResting || error != null) return
        recovery?.cancel()
        isRecovering = false
        isResting = true
        player.stop()
    }

    /** Ready again after [rest]. A channel goes on with what is on now. */
    fun wake(toLive: Boolean) {
        if (!isResting) return
        isResting = false
        if (toLive) player.seekToDefaultPosition()
        player.prepare()
    }

    fun release() {
        recovery?.cancel()
        media?.release()
        player.release()
    }

    private var triedAsPlaylist = false

    private fun recover(e: PlaybackException) {
        recovery?.cancel()
        isRecovering = true
        // Channels often have addresses that do not say what they are. What is no video file is mostly an HLS playlist.
        if (e.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED && session.item.isLive && !triedAsPlaylist) {
            triedAsPlaylist = true
            player.setMediaItem(session.mediaItem().buildUpon().setMimeType(MimeTypes.APPLICATION_M3U8).build())
            resumeHere()
            return
        }
        when (val step = policy.next(failureKind(e))) {
            is RecoveryStep.Retry -> recovery = scope.launch {
                delay(step.delayMs)
                resumeHere()
            }
            RecoveryStep.JumpToLive -> {
                player.seekToDefaultPosition()
                resumeHere()
            }
            RecoveryStep.UseSoftwareDecoder -> {
                softwareFirst = true
                resumeHere()
            }
            RecoveryStep.SwitchSource -> if (!onSwitchSource(player.currentPosition)) fail(e)
            RecoveryStep.GiveUp -> fail(e)
        }
    }

    private fun resumeHere() {
        isRecovering = false
        player.prepare()
    }

    private fun fail(e: PlaybackException) {
        isRecovering = false
        error = problemWords(failureKind(e), session.item.isLive)
    }

    /** Once more from where it stopped, because somebody asked for it. */
    fun retry() {
        error = null
        if (session.item.isLive) player.seekToDefaultPosition()
        resumeHere()
        player.playWhenReady = true
    }

    private fun renderers(context: Context) = PovaRenderers(context, subtitleTiming)
        // The bundled FFmpeg decoders step in for audio the phone cannot decode.
        .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
        .setEnableDecoderFallback(true)
        .setMediaCodecSelector { mime, secure, tunneling ->
            val found = MediaCodecSelector.DEFAULT.getDecoderInfos(mime, secure, tunneling)
            if (softwareFirst) found.sortedByDescending { it.softwareOnly } else found
        }

    private fun dataSource(context: Context, stream: StreamSource) = DefaultDataSource.Factory(
        context,
        DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true).setDefaultRequestProperties(stream.headers),
    )
}
