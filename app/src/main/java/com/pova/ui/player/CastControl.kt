@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.pova.ui.player

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import com.pova.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.cast.CastPlayer
import androidx.media3.cast.SessionAvailabilityListener
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.mediarouter.media.MediaRouteSelector
import androidx.mediarouter.media.MediaRouter
import com.google.android.gms.cast.CastMediaControlIntent
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastOptions
import com.google.android.gms.cast.framework.OptionsProvider
import com.google.android.gms.cast.framework.SessionProvider
import com.pova.ui.model.PlayerSession
import com.pova.ui.screens.PlayerOption

/** Named in the manifest: Google's ready-made receiver plays the stream. */
class PovaCastOptions : OptionsProvider {
    override fun getCastOptions(context: Context): CastOptions = CastOptions.Builder()
        .setReceiverApplicationId(CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID)
        .setStopReceiverApplicationWhenEndingSession(true)
        .build()
    override fun getAdditionalSessionProviders(context: Context): List<SessionProvider>? = null
}

/** Hands one stream to a Chromecast and back. [player] is null on phones without Google Play services. */
class CastControl(
    context: Context,
    private val session: PlayerSession,
    private val localPosition: () -> Long,
    private val onStarted: () -> Unit,
    private val onEnded: (positionMs: Long) -> Unit,
) {
    private val castContext = if (com.pova.ui.BuildConfig.IS_TV) null else runCatching { CastContext.getSharedInstance(context) }.getOrNull()
    val player: CastPlayer? = castContext?.let { CastPlayer(it) }
    var isCasting by mutableStateOf(false)
        private set
    private var lastPosition = 0L

    val deviceName: String
        get() = castContext?.sessionManager?.currentCastSession?.castDevice?.friendlyName ?: "your TV"

    init {
        player?.setSessionAvailabilityListener(object : SessionAvailabilityListener {
            override fun onCastSessionAvailable() = begin()
            override fun onCastSessionUnavailable() = finish()
        })
        if (player?.isCastSessionAvailable == true) begin()
    }

    private fun begin() {
        val cast = player ?: return
        val url = session.stream.url?.takeIf { it.startsWith("http") } ?: return // A downloaded file is out of the TV's reach.
        val item: MediaItem = session.mediaItem().buildUpon().setMimeType(streamMimeType(url) ?: MimeTypes.VIDEO_MP4).build()
        lastPosition = localPosition()
        isCasting = true
        onStarted()
        cast.setMediaItem(item, lastPosition)
        cast.prepare()
        cast.playWhenReady = true
    }

    private fun finish() {
        if (!isCasting) return
        isCasting = false
        onEnded(lastPosition)
    }

    fun rememberPosition(positionMs: Long) {
        if (positionMs > 0L) lastPosition = positionMs
    }

    fun stop() {
        castContext?.sessionManager?.endCurrentSession(true)
    }

    fun release() {
        player?.setSessionAvailabilityListener(null)
        if (isCasting) stop()
        player?.release()
    }
}

/** The devices on this network. It searches only while it is on screen. */
@Composable
internal fun CastDevices(cast: CastControl, hasHeaders: Boolean, router: MediaRouter) {
    val selector = remember {
        MediaRouteSelector.Builder()
            .addControlCategory(CastMediaControlIntent.categoryForCast(CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID))
            .build()
    }
    val routes = remember { mutableStateListOf<MediaRouter.RouteInfo>() }
    DisposableEffect(router) {
        fun refresh() {
            routes.clear()
            routes.addAll(router.routes.filter { it.isEnabled && !it.isDefault && it.matchesSelector(selector) })
        }
        val callback = object : MediaRouter.Callback() {
            override fun onRouteAdded(router: MediaRouter, route: MediaRouter.RouteInfo) = refresh()
            override fun onRouteRemoved(router: MediaRouter, route: MediaRouter.RouteInfo) = refresh()
            override fun onRouteChanged(router: MediaRouter, route: MediaRouter.RouteInfo) = refresh()
        }
        router.addCallback(selector, callback, MediaRouter.CALLBACK_FLAG_REQUEST_DISCOVERY)
        refresh()
        onDispose { router.removeCallback(callback) }
    }
    Column {
        when {
            cast.player == null -> CastNote("Casting needs Google Play services on this phone.")
            routes.isEmpty() -> CastNote("Looking for devices on this Wi-Fi…")
        }
        if (hasHeaders) CastNote("This source needs special access, so it may not play on a TV. Try another source if it fails.")
        routes.forEach { route -> PlayerOption(route.name, route.isSelected) { route.select() } }
    }
}

@Composable
private fun CastNote(text: String) =
    Text(text, color = Color.LightGray, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
