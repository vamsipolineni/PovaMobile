@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.pova.ui.player

import com.pova.ui.components.accentFill
import androidx.compose.material3.Button

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.IconButton
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.foundation.border
import com.pova.ui.components.Icon
import androidx.compose.material3.Slider
import com.pova.ui.components.Text
import androidx.compose.material3.Text as NameText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import com.pova.ui.data.label
import com.pova.ui.components.OptPill
import com.pova.ui.components.PovaInfinityLoader
import com.pova.ui.components.LocalGlassBackdrop
import com.pova.ui.components.RealPosterImage
import com.pova.ui.components.glass
import com.pova.ui.model.PlayerSession
import com.pova.ui.model.PovaAppState
import com.pova.ui.screens.PlayerOption
import com.pova.ui.screens.SourceList
import com.pova.ui.screens.prepareOrbitCaption
import com.pova.ui.theme.LocalPovaColors
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.mediarouter.media.MediaRouter
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private fun formatTimeMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) String.format("%d:%02d:%02d", h, m, s) else String.format("%02d:%02d", m, s)
}

/** Shows the player while something plays. Changing source swaps the player but keeps the window set up. */
@Composable
fun PovaPlayerHost(state: PovaAppState) {
    val session = state.activePlayer ?: return
    PlayerWindow()
    // Video cannot be captured, so the player's glass is the plain tinted kind.
    androidx.compose.runtime.CompositionLocalProvider(LocalGlassBackdrop provides null) {
        // A film shows its picture and logo until it starts. Another source for the same film goes on where it was, so then it does not.
        val started = remember { arrayOf("") }
        val film = session.item.id + "|" + session.videoId
        key(session) { PlayerScreen(session, state, isStart = started[0] != film) { started[0] = film } }
    }
}

/** Landscape and hidden system bars, put back when the player closes. */
@Composable
private fun PlayerWindow() {
    val activity = LocalActivity.current
    DisposableEffect(activity) {
        val window = activity?.window
        val brightness = window?.attributes?.screenBrightness ?: -1f
        val orientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        val bars = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        val behavior = bars?.systemBarsBehavior
        bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars?.hide(WindowInsetsCompat.Type.systemBars())
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose {
            window?.let { win -> win.attributes = win.attributes.apply { screenBrightness = brightness } }
            behavior?.let { bars.systemBarsBehavior = it }
            bars?.show(WindowInsetsCompat.Type.systemBars())
            activity?.requestedOrientation = orientation
        }
    }
}

@Composable
private fun PlayerScreen(session: PlayerSession, state: PovaAppState, isStart: Boolean, onStarted: () -> Unit) {
    val channel = state.live.channelOf(session)
    // Channels of an add-on play here too, without a list to step through. Some of what add-ons call television has an end: that keeps its time bar.
    var isRecording by remember { mutableStateOf(false) }
    val onAir by remember { androidx.compose.runtime.derivedStateOf { channel != null || (session.item.isLive && !isRecording) } }
    val context = LocalContext.current
    val activity = LocalActivity.current
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVolume = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    val c = LocalPovaColors.current

    var showControls by remember { mutableStateOf(true) }
    var isLocked by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var slowSource by remember { mutableStateOf(false) }
    var renderedFrame by remember { mutableStateOf(false) }
    LaunchedEffect(isBuffering) {
        slowSource=false
        if(isBuffering) {
            delay(8000)
            slowSource=true
        }
    }
    var isMuted by remember { mutableStateOf(false) }
    var currentPosMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPosMs by remember { mutableLongStateOf(0L) }
    var speedIdx by remember { mutableIntStateOf(state.defaultSpeedIdx.coerceIn(0, 4)) }
    val speeds = remember { listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 0.5f, 1.75f) }
    var panel by remember { mutableStateOf("") }
    var sleepMinutes by remember { mutableIntStateOf(0) }
    var showTimeLeft by remember { mutableStateOf(true) }
    var resizeModeIdx by remember { mutableIntStateOf(state.defaultResizeMode.coerceIn(0, 2)) }
    val resizeModes = remember {
        listOf(
            AspectRatioFrameLayout.RESIZE_MODE_FIT to "Fit",
            AspectRatioFrameLayout.RESIZE_MODE_FILL to "Fill",
            AspectRatioFrameLayout.RESIZE_MODE_ZOOM to "Zoom",
        )
    }
    var audioTracks by remember { mutableStateOf<List<Triple<String, Tracks.Group, Int>>>(emptyList()) }
    var subtitleTracks by remember { mutableStateOf<List<Triple<String, Tracks.Group, Int>>>(emptyList()) }
    var selectedAudio by remember { mutableStateOf<Pair<Tracks.Group,Int>?>(null) }
    var selectedSub by remember { mutableStateOf<Pair<Tracks.Group,Int>?>(null) }
    var playerViewRef by remember { mutableStateOf<PlayerView?>(null) }
    var gestureHudText by remember { mutableStateOf<String?>(null) }
    var gestureHudProgress by remember { mutableFloatStateOf(0f) }
    var seekBadge by remember { mutableStateOf<String?>(null) }
    var brightness by remember {
        mutableFloatStateOf(
            activity?.window?.attributes?.screenBrightness?.takeIf { it in 0f..1f } ?: 0.55f,
        )
    }
    var volumeFrac by remember {
        mutableFloatStateOf(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume.toFloat())
    }
    var interactionTick by remember { mutableIntStateOf(0) }

    val series = session.item.type.lowercase() in listOf("series","show")
    val episodes = state.detailsMeta?.takeIf {
        it.item.id==session.item.id || state.selectedDetails?.id==session.item.id
    }?.episodes.orEmpty()
    val currentEp = episodes.firstOrNull { it.id==session.videoId }
    val following = remember(episodes, session.videoId) { com.pova.ui.data.nextEpisode(episodes, session.videoId) }
    var introSkipped by remember { mutableStateOf(false) }
    var nextCancelled by remember { mutableStateOf(false) }
    var ended by remember { mutableStateOf(false) }
    val orbit = LocalPovaColors.current.accent
    var captionColor by remember { mutableIntStateOf(0) }
    var captionBold by remember { mutableStateOf(true) }
    var captionBottom by remember { mutableIntStateOf(8) }
    var soundMode by remember { mutableStateOf("Original") }
    var captionError by remember { mutableStateOf<String?>(null) }
    val engineScope = rememberCoroutineScope()
    val engine = remember {
        PlayerEngine(context, engineScope, session, state.hardwareDecoding, state.autoSwitchesLeft) { state.playNextSource(it) }
    }
    val exoPlayer = engine.player
    val errorMsg = engine.error
    val cast = remember {
        CastControl(
            context, session,
            localPosition = { exoPlayer.currentPosition },
            onStarted = { exoPlayer.pause() },
            onEnded = { position -> exoPlayer.seekTo(position) },
        )
    }
    remember(engine) {
        exoPlayer.apply {
            setPlaybackSpeed(speeds[state.defaultSpeedIdx.coerceIn(0, speeds.lastIndex)])
            if (state.preferredAudioLang != "auto") {
                trackSelectionParameters = trackSelectionParameters.buildUpon()
                    .setPreferredAudioLanguage(state.preferredAudioLang).build()
            }
            addListener(object : Player.Listener {
                override fun onRenderedFirstFrame() { renderedFrame = true; onStarted() }

                override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
                    if (timeline.isEmpty) return
                    val window = timeline.getWindow(currentMediaItemIndex, androidx.media3.common.Timeline.Window())
                    if (!window.isPlaceholder) isRecording = !window.isLive && window.durationMs != C.TIME_UNSET
                }

                override fun onIsPlayingChanged(playing: Boolean) {
                    isPlaying = playing
                    // Sound without a picture never draws a first frame.
                    if (playing && !currentTracks.isTypeSelected(C.TRACK_TYPE_VIDEO)) { renderedFrame = true; onStarted() }
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    isBuffering = playbackState == Player.STATE_BUFFERING
                    ended = playbackState == Player.STATE_ENDED && !onAir
                    // A channel has no end: the server only closed the connection.
                    if (playbackState == Player.STATE_ENDED && onAir) engineScope.launch {
                        delay(1_500)
                        seekToDefaultPosition()
                        prepare()
                    }
                }

                override fun onTracksChanged(tracks: Tracks) {
                    selectedAudio=null
                    selectedSub=null
                    val aList = mutableListOf<Triple<String, Tracks.Group, Int>>()
                    val sList = mutableListOf<Triple<String, Tracks.Group, Int>>()
                    for (group in tracks.groups) {
                        for (i in 0 until group.length) {
                            val fmt = group.getTrackFormat(i)
                            val lang=fmt.language?.takeUnless { it=="und" || it.isBlank() }
                                ?.let { java.util.Locale.forLanguageTag(it).displayName }
                                ?.takeIf { it.isNotBlank() } ?: "Unknown language"
                            val lbl=if(group.type==C.TRACK_TYPE_TEXT) {
                                val tags=buildList {
                                    if(fmt.label=="Imported") add("Imported")
                                    if(fmt.selectionFlags and C.SELECTION_FLAG_FORCED != 0) add("Forced")
                                    if(fmt.roleFlags and C.ROLE_FLAG_CAPTION != 0 ||
                                        fmt.roleFlags and C.ROLE_FLAG_DESCRIBES_MUSIC_AND_SOUND != 0 ||
                                        fmt.label?.contains("SDH",true)==true) add("SDH")
                                    if(fmt.roleFlags and C.ROLE_FLAG_COMMENTARY != 0) add("Commentary")
                                    if(fmt.selectionFlags and C.SELECTION_FLAG_DEFAULT != 0) add("Default")
                                }
                                val base=lang+" · "+tags.ifEmpty { listOf("Standard") }.joinToString(" · ")
                                val variant=1+sList.count { it.first==base || it.first.startsWith("$base · Track ") }
                                if(variant==1) base else "$base · Track $variant"
                            } else {
                                val codec=fmt.sampleMimeType?.substringAfter("/")?.uppercase().orEmpty()
                                listOf(lang,codec).filter { it.isNotBlank() }.joinToString(" · ")
                            }
                            if (group.type == C.TRACK_TYPE_AUDIO) {
                                val ch = if (fmt.channelCount > 0) " · ${fmt.channelCount}ch" else ""
                                val full = "$lbl$ch"
                                aList.add(Triple(full, group, i))
                                if (group.isTrackSelected(i)) selectedAudio = group to i
                            } else if (group.type == C.TRACK_TYPE_TEXT) {
                                sList.add(Triple(lbl, group, i))
                                if (group.isTrackSelected(i)) selectedSub = group to i
                            }
                        }
                    }
                    audioTracks = aList
                    subtitleTracks = sList
                }
            })
        }
    }

    val onlineTracks=remember { androidx.compose.runtime.mutableStateListOf<Pair<String,String>>().apply {addAll(session.stream.captions)} }
    var fetching by remember { mutableStateOf(false) }
    val foundSubtitles = remember { androidx.compose.runtime.mutableStateListOf<com.pova.ui.data.FoundSubtitle>() }
    var pickedSubtitle by remember { mutableStateOf<Long?>(null) }
    val captionScope=rememberCoroutineScope()
    var captionInput by remember { mutableStateOf<String?>(null) }
    var subtitleShift by remember { mutableIntStateOf(0) }
    fun shiftSubtitles(byMs: Int?) {
        val timing = engine.subtitleTiming
        if (byMs == null) timing.reset() else timing.move(byMs)
        subtitleShift = timing.shiftMs
        interactionTick++
    }
    var captionJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    fun attachCaption(input:String, found: Long? = null) {
        captionJob?.cancel()
        captionJob=captionScope.launch {
            captionError=null
            try {
                val path=prepareOrbitCaption(context,input)
                val external=MediaItem.SubtitleConfiguration.Builder(android.net.Uri.fromFile(path))
                    .setMimeType(if(path.extension=="vtt") "text/vtt" else "application/x-subrip")
                    .setSelectionFlags(C.SELECTION_FLAG_DEFAULT).setLanguage("und").setLabel("Imported").build()
                val item=exoPlayer.currentMediaItem?.buildUpon()?.setSubtitleConfigurations(listOf(external))?.build() ?: return@launch
                exoPlayer.trackSelectionParameters=exoPlayer.trackSelectionParameters.buildUpon()
                    .clearOverridesOfType(C.TRACK_TYPE_TEXT).setTrackTypeDisabled(C.TRACK_TYPE_TEXT,false)
                    .setPreferredTextLanguage("und").build()
                exoPlayer.setMediaItem(item,exoPlayer.currentPosition)
                exoPlayer.prepare()
                captionInput=input
                pickedSubtitle=found
            } catch(e:kotlinx.coroutines.CancellationException){throw e}
            catch(e:Exception){captionError="Could not load subtitles. Use UTF-8 VTT or SRT."}
        }
    }
    val picker=androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ){ uri -> if(uri!=null) attachCaption(uri.toString()) }
    val seekPictures = rememberSeekPictures(session.stream)
    var audioSession by remember { mutableIntStateOf(0) }
    DisposableEffect(exoPlayer) {
        val listener=object:Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId:Int){audioSession=audioSessionId}
        }
        exoPlayer.addListener(listener)
        audioSession=exoPlayer.audioSessionId
        onDispose { exoPlayer.removeListener(listener) }
    }
    DisposableEffect(audioSession,soundMode) {
        var effect:android.media.audiofx.Equalizer?=null
        if(audioSession>0 && soundMode!="Original") {
            runCatching {
                val eq=android.media.audiofx.Equalizer(0,audioSession)
                effect=eq
                for(b in 0 until eq.numberOfBands.toInt()){
                    val hz=eq.getCenterFreq(b.toShort())/1000
                    val gain=if(soundMode=="Dialogue") {
                        if(hz in 500..4000) 250 else -150
                    } else if(hz<200 || hz>5000) 200 else 0
                    eq.setBandLevel(b.toShort(),gain.toShort())
                }
                eq.enabled=true
            }.onFailure { soundMode="Original";state.toastMessage="Sound enhancement unavailable on this device" }
        }
        onDispose { effect?.release() }
    }

    // Time really spent playing, for the yearly summary
    val watchedMs = remember { longArrayOf(0L) }
    fun saveWatchTime() {
        val genres = session.item.genres.ifEmpty { state.detailsMeta?.item?.takeIf { it.id == session.item.id }?.genres.orEmpty() }
        if (watchedMs[0] > 0L && !session.item.isLive) state.addWatchTime(session.item, genres, watchedMs[0])
        watchedMs[0] = 0L
    }

    // The position, for the bar and for Continue Watching. While only the film shows, a look now and then is enough:
    // every new position composes the player again, and every save the lists behind it.
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    fun savePlace() {
        if (!session.item.isLive && durationMs > 0L && currentPosMs > 1000L) state.updateContinueWatching(session.item, session.videoId, session.episodeLabel, currentPosMs, durationMs)
    }
    LaunchedEffect(exoPlayer) {
        var lastLook = android.os.SystemClock.elapsedRealtime()
        var lastSave = lastLook
        var savedPos = 0L
        while (true) {
            if (showControls || cast.isCasting || showsNextUp(currentPosMs, durationMs)) delay(500)
            else kotlinx.coroutines.withTimeoutOrNull(2_000) { androidx.compose.runtime.snapshotFlow { showControls }.first { it } }
            // Off the screen there is nothing to follow, unless a television plays on.
            if (!cast.isCasting) lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.STARTED) }
            val active: Player = cast.player?.takeIf { cast.isCasting } ?: exoPlayer
            val look = android.os.SystemClock.elapsedRealtime()
            // A long gap means the phone slept, not that anyone watched.
            if (active.isPlaying) watchedMs[0] += (look - lastLook).coerceAtMost(3_000L)
            lastLook = look
            if (watchedMs[0] >= 30_000L) saveWatchTime()
            if (cast.isCasting) cast.rememberPosition(active.currentPosition)
            if (!isScrubbing) currentPosMs = active.currentPosition.coerceAtLeast(0L)
            if (active.duration > 0L) durationMs = active.duration
            if (look - lastSave >= 15_000L && currentPosMs != savedPos) {
                lastSave = look
                savedPos = currentPosMs
                savePlace()
            }
        }
    }

    // Apply live subtitle styling whenever settings change
    LaunchedEffect(playerViewRef, state.subtitleSizeLevel, state.subtitleBgMode, state.subtitleEdgeMode,captionColor,captionBottom,captionBold) {
        playerViewRef?.subtitleView?.let { sv ->
            val fracSizes = floatArrayOf(0.042f, 0.055f, 0.068f, 0.082f)
            val bgColors = intArrayOf(android.graphics.Color.TRANSPARENT, 0x99000000.toInt(), android.graphics.Color.BLACK)
            val edgeTypes = intArrayOf(
                CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW,
                CaptionStyleCompat.EDGE_TYPE_NONE,
            )
            sv.setBottomPaddingFraction(captionBottom/100f)
            sv.setApplyEmbeddedStyles(false)
            sv.setApplyEmbeddedFontSizes(false)
            sv.setFractionalTextSize(fracSizes[state.subtitleSizeLevel.coerceIn(0, 3)])
            sv.setStyle(
                CaptionStyleCompat(
                    listOf(android.graphics.Color.WHITE,android.graphics.Color.YELLOW,android.graphics.Color.CYAN)[captionColor],
                    bgColors[state.subtitleBgMode.coerceIn(0, 2)],
                    android.graphics.Color.TRANSPARENT,
                    edgeTypes[state.subtitleEdgeMode.coerceIn(0, 2)],
                    android.graphics.Color.BLACK,
                    if(captionBold) android.graphics.Typeface.DEFAULT_BOLD else android.graphics.Typeface.DEFAULT,
                ),
            )
        }
    }

    LaunchedEffect(sleepMinutes) {
        if (sleepMinutes > 0) {
            delay(sleepMinutes * 60_000L)
            exoPlayer.pause()
            sleepMinutes = 0
            showControls = true
        }
    }
    // Auto-hide controls after 3.5s during playback
    LaunchedEffect(showControls, isPlaying, interactionTick, isLocked, panel) {
        if (showControls && isPlaying && !isLocked && panel.isEmpty()) {
            delay(3500)
            showControls = false
        }
    }

    LaunchedEffect(gestureHudText) {
        if (gestureHudText != null) {
            delay(900)
            gestureHudText = null
        }
    }

    LaunchedEffect(seekBadge) {
        if (seekBadge != null) {
            delay(700)
            seekBadge = null
        }
    }

    // As add-ons number episodes; a list that was not loaded still leaves the number in the video's name.
    val spot = com.pova.ui.data.episodeSpot(session.videoId) ?: currentEp?.let { com.pova.ui.data.EpisodeSpot(it.season, it.episode) }
    // The add-on knows best. Only without its times the lists are asked, once, while the film is already running.
    val ownIntro = currentEp?.takeIf { it.introEndMs > 0L }?.let { com.pova.ui.data.IntroSpot(it.introStartMs, it.introEndMs) }
    var foundIntro by remember { mutableStateOf<com.pova.ui.data.IntroSpot?>(null) }
    LaunchedEffect(durationMs > 0L, state.moreIntros && state.skipIntroEnabled) {
        foundIntro = null
        if (durationMs > 0L && ownIntro == null && state.moreIntros && state.skipIntroEnabled && !state.isOffline) foundIntro = state.intros.find(session.item, session.videoId, spot, durationMs)
    }
    val intro = ownIntro ?: foundIntro
    LaunchedEffect(durationMs > 0L) {
        if (durationMs > 0L && !session.item.isLive) state.sync.onPlaying(session.item, session.videoId, spot, currentPosMs * 100f / durationMs, playing = true)
    }
    val finalSpot by androidx.compose.runtime.rememberUpdatedState(spot)
    DisposableEffect(engine) {
        engine.start()
        if (cast.isCasting) exoPlayer.pause()
        onDispose {
            val pos = if (cast.isCasting) currentPosMs else exoPlayer.currentPosition
            if (!session.item.isLive && durationMs > 0L && pos > 1000L) {
                state.updateContinueWatching(session.item, session.videoId, session.episodeLabel, pos, durationMs)
            }
            saveWatchTime()
            if (durationMs > 0L && !session.item.isLive) {
                val percent = if (ended) 100f else pos * 100f / durationMs
                state.sync.onPlaying(session.item, session.videoId, finalSpot, percent, playing = false)
                if (percent >= 96f) state.finishedEpisode(session, context.applicationContext)
            }
            state.stopAutoPick()
            cast.release()
            engine.release()
        }
    }
    // Leaving the app pauses; picture-in-picture does not count as leaving.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        exoPlayer.pause()
        if (!cast.isCasting) currentPosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
        savePlace()
    }

    // A remote: the picture takes the keys while nothing is shown, otherwise the buttons do.
    val isTv = com.pova.ui.components.LocalIsTv.current
    val pictureFocus = remember { FocusRequester() }
    val playFocus = remember { FocusRequester() }
    val panelFocus = remember { FocusRequester() }
    fun togglePlay() {
        if (isPlaying) exoPlayer.pause() else {
            if (exoPlayer.playbackState == Player.STATE_ENDED) exoPlayer.seekTo(0)
            // After a pause a channel goes on with what is on now.
            if (onAir) exoPlayer.seekToDefaultPosition()
            exoPlayer.play()
        }
        interactionTick++
    }
    fun jump(byMs: Long) {
        if (channel != null) { state.live.step(channel, if (byMs < 0) -1 else 1); return }
        if (onAir) return
        val target = (exoPlayer.currentPosition + byMs).coerceIn(0L, durationMs.coerceAtLeast(1L))
        exoPlayer.seekTo(target)
        currentPosMs = target
        seekBadge = if (byMs < 0) "« 10s" else "10s »"
        interactionTick++
    }
    var offerFocused by remember { mutableStateOf(false) }
    val onRemote: (android.view.KeyEvent) -> Boolean = onRemote@{ key ->
        val down = key.action == android.view.KeyEvent.ACTION_DOWN
        val action: (() -> Unit)? = when (key.keyCode) {
            android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, android.view.KeyEvent.KEYCODE_SPACE -> if (panel.isEmpty()) ({ togglePlay() }) else null
            android.view.KeyEvent.KEYCODE_CHANNEL_UP, android.view.KeyEvent.KEYCODE_MEDIA_NEXT -> if (channel != null) ({ state.live.step(channel, 1) }) else null
            android.view.KeyEvent.KEYCODE_CHANNEL_DOWN, android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS -> if (channel != null) ({ state.live.step(channel, -1) }) else null
            android.view.KeyEvent.KEYCODE_MEDIA_PLAY -> ({ exoPlayer.play() })
            android.view.KeyEvent.KEYCODE_MEDIA_PAUSE -> ({ exoPlayer.pause() })
            android.view.KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> ({ jump(10_000L) })
            android.view.KeyEvent.KEYCODE_MEDIA_REWIND -> ({ jump(-10_000L) })
            android.view.KeyEvent.KEYCODE_DPAD_LEFT, android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> if (showControls || offerFocused) null
                else ({ jump(if (key.keyCode == android.view.KeyEvent.KEYCODE_DPAD_LEFT) -10_000L else 10_000L) })
            android.view.KeyEvent.KEYCODE_DPAD_CENTER, android.view.KeyEvent.KEYCODE_ENTER -> if (showControls || offerFocused) null
                else ({ togglePlay(); showControls = true })
            android.view.KeyEvent.KEYCODE_DPAD_UP, android.view.KeyEvent.KEYCODE_DPAD_DOWN -> if (showControls) null else ({ showControls = true })
            else -> null
        }
        if (action == null) {
            if (down) interactionTick++
            return@onRemote false
        }
        if (down) action()
        true
    }
    if (isTv) LaunchedEffect(showControls, panel, isBuffering, errorMsg) {
        delay(120)
        runCatching {
            when {
                !showControls && !offerFocused -> pictureFocus.requestFocus()
                panel.isNotEmpty() -> panelFocus.requestFocus()
                showControls && !isBuffering && errorMsg == null -> playFocus.requestFocus()
            }
        }
    }
    androidx.activity.compose.BackHandler(enabled = isTv && showControls && isPlaying && panel.isEmpty()) { showControls = false }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .then(if (isTv) Modifier.onPreviewKeyEvent { onRemote(it.nativeKeyEvent) }.focusRequester(pictureFocus).focusable() else Modifier),
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    setKeepContentOnPlayerReset(true)
                    resizeMode = resizeModes[resizeModeIdx].first
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    playerViewRef = this
                }
            },
            update = { view ->
                view.resizeMode = resizeModes[resizeModeIdx].first
                playerViewRef = view
                view.keepScreenOn = isPlaying
            },
            modifier = Modifier.fillMaxSize(),
        )

        // Touch gesture layer: single-tap controls toggle, double-tap -10s/+10s seek, vertical left=brightness / right=volume
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(isLocked) {
                    detectTapGestures(
                        onTap = {
                            if (panel.isNotEmpty()) {
                                panel = ""
                            } else {
                                showControls = !showControls
                                interactionTick++
                            }
                        },
                        onDoubleTap = { offset ->
                            if (isLocked || onAir) return@detectTapGestures
                            val isLeft = offset.x < size.width / 2f
                            val delta = if (isLeft) -10_000L else 10_000L
                            val target = (exoPlayer.currentPosition + delta).coerceIn(0L, durationMs.coerceAtLeast(1L))
                            exoPlayer.seekTo(target)
                            state.tap()
                            currentPosMs = target
                            seekBadge = if (isLeft) "« 10s" else "10s »"
                            interactionTick++
                        },
                    )
                }
                .pointerInput(isLocked) {
                    if (isLocked) return@pointerInput
                    detectVerticalDragGestures { change, dragAmount ->
                        change.consume()
                        val isLeftSide = change.position.x < size.width / 2f
                        val delta = -dragAmount / size.height.toFloat() * 1.4f
                        if (isLeftSide) {
                            brightness = (brightness + delta).coerceIn(0.05f, 1f)
                            activity?.window?.let { win ->
                                val lp = win.attributes
                                lp.screenBrightness = brightness
                                win.attributes = lp
                            }
                            gestureHudProgress = brightness
                            gestureHudText = "☀ ${(brightness * 100).toInt()}%"
                        } else {
                            volumeFrac = (volumeFrac + delta).coerceIn(0f, 1f)
                            val volInt = (volumeFrac * maxVolume).toInt().coerceIn(0, maxVolume)
                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, volInt, 0)
                            isMuted = volInt == 0
                            gestureHudProgress = volumeFrac
                            gestureHudText = if (volInt == 0) "Muted" else "🔊 ${(volumeFrac * 100).toInt()}%"
                        }
                    }
                },
        )

        val starting = isStart && !renderedFrame && errorMsg == null && !cast.isCasting
        AnimatedVisibility(starting, enter = androidx.compose.animation.EnterTransition.None, exit = fadeOut(androidx.compose.animation.core.tween(450)), modifier = Modifier.fillMaxSize()) {
            StartScreen(session, channel, if (series) session.episodeLabel else null, if (engine.isRecovering) "Reconnecting…" else session.stream.addonName)
        }
        if ((isBuffering || engine.isRecovering) && errorMsg == null && !cast.isCasting) {
            Column(
                if (starting) Modifier.align(Alignment.BottomCenter).padding(bottom = 26.dp) else Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (!starting) PovaInfinityLoader(width=42.dp,height=20.dp)
                if (!starting && engine.isRecovering) Text("Reconnecting…",color=orbit,fontSize=12.sp)
                if(slowSource && panel.isEmpty() && !isLocked && channel != null) {
                    com.pova.ui.components.PovaButton("Slow connection · Other channels") { panel="Channels"; showControls=true }
                } else if(slowSource && panel.isEmpty() && !isLocked) {
                    com.pova.ui.components.PovaButton("Slow connection · Switch source") {
                        if(state.streamTargetVideoId!=session.videoId)
                            state.openStreamPicker(session.item,session.videoId,session.episodeLabel,true)
                        panel="Sources"
                        showControls=true
                    }
                }
            }
        }

        // Brightness / Volume vertical drag HUD
        AnimatedVisibility(
            visible = gestureHudText != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center),
        ) {
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(gestureHudText.orEmpty(), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Box(Modifier.width(120.dp).height(4.dp).clip(CircleShape).background(Color.White.copy(0.22f))) {
                    Box(Modifier.fillMaxWidth(gestureHudProgress).height(4.dp).background(c.accent))
                }
            }
        }

        // Double-tap seek feedback pill
        AnimatedVisibility(
            visible = seekBadge != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center),
        ) {
            Box(
                modifier = Modifier.clip(CircleShape).background(Color.Black.copy(0.72f)).padding(horizontal = 20.dp, vertical = 10.dp),
            ) {
                Text(seekBadge.orEmpty(), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }

        androidx.activity.compose.BackHandler(enabled=panel.isNotEmpty() || isLocked) {
            if (panel.isNotEmpty()) panel="" else isLocked=false
            showControls=true
            interactionTick++
        }
        LaunchedEffect(errorMsg) { if (errorMsg != null) { isLocked = false; showControls = true } }
        AnimatedVisibility(visible=showControls && !isLocked && (errorMsg == null || panel.isNotEmpty()),enter=fadeIn(),exit=fadeOut(),modifier=Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().background(if (starting && panel.isEmpty()) Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent)) else Brush.verticalGradient(0f to Color.Black.copy(.84f),.36f to Color.Transparent,.55f to Color.Transparent,1f to Color.Black.copy(.94f)))
                .padding(horizontal=18.dp)) {
                if(panel.isEmpty()){
                    val http=session.stream.url?.startsWith("http")==true
                    Row(Modifier.fillMaxWidth().align(Alignment.TopCenter).padding(top=12.dp),Arrangement.spacedBy(9.dp),Alignment.CenterVertically){
                        if(!isTv) PlayerRound(PlayerButton("Back",Icons.AutoMirrored.Rounded.ArrowBack){state.activePlayer=null},below=true)
                        if (channel != null && !starting) ChannelHead(state.live, channel, Modifier.weight(1f)) else Spacer(Modifier.weight(1f))
                        if(http && !isTv && !starting) PlayerRound(PlayerButton("Cast to TV",Icons.Rounded.Cast){panel="Cast";interactionTick++},below=true)
                        if(!isTv && !starting && context.packageManager.hasSystemFeature("android.software.picture_in_picture"))
                            PlayerRound(PlayerButton("Picture in picture",Icons.Rounded.PictureInPictureAlt){showControls=false;runCatching { activity?.enterPictureInPictureMode(android.app.PictureInPictureParams.Builder().build()) }},below=true)
                        if(!isTv && !starting) PlayerRound(PlayerButton("Lock",Icons.Rounded.Lock){isLocked=true;showControls=false},below=true)
                    }
                    if(errorMsg==null && !isBuffering) PlayerCentre(isPlaying,playFocus,Modifier.align(Alignment.Center),channels=channel!=null,steps=channel!=null || !onAir,onStep={ step ->
                        if (channel != null) { state.tap(); state.live.step(channel, if (step < 0) -1 else 1); return@PlayerCentre }
                        exoPlayer.seekTo((exoPlayer.currentPosition+step).coerceIn(0,durationMs.coerceAtLeast(0)))
                        state.tap()
                        interactionTick++
                    }){togglePlay()}
                }
                if (channel != null) {
                    if (!starting || panel.isNotEmpty()) ChannelFoot(
                        state.live, channel, showTitle = panel.isEmpty(), Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp),
                        buttons = listOf(
                            PlayerButton("Subtitles", Icons.Rounded.Subtitles, panel == "Subtitles") { panel = if (panel == "Subtitles") "" else "Subtitles"; interactionTick++ },
                            PlayerButton("Audio", Icons.Rounded.GraphicEq, panel == "Audio") { panel = if (panel == "Audio") "" else "Audio"; interactionTick++ },
                            PlayerButton(resizeModes[resizeModeIdx].second, Icons.Rounded.AspectRatio) { resizeModeIdx = (resizeModeIdx + 1) % 3; interactionTick++ },
                            PlayerButton("More", Icons.Rounded.MoreHoriz, panel == "More") { panel = if (panel == "More") "" else "More"; interactionTick++ },
                        ),
                        listOpen = panel == "Channels",
                    ) { panel = if (panel == "Channels") "" else "Channels"; interactionTick++ }
                } else if (!starting || panel.isNotEmpty()) Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val facts = run {
                        val resolution = exoPlayer.videoFormat?.height?.takeIf { it > 0 }?.let { "${it}p" }
                        val finish = if (durationMs > 0 && !onAir) {
                            val end = System.currentTimeMillis() + ((durationMs - currentPosMs).coerceAtLeast(0) / speeds[speedIdx]).toLong()
                            "Ends " + android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(end))
                        } else null
                        listOfNotNull(session.episodeLabel.takeIf { series }, resolution, session.stream.addonName, finish).joinToString(" · ")
                    }
                    fun toggle(name: String) {
                        panel = if (panel == name) "" else name
                        interactionTick++
                    }
                    PlayerTitleRow(
                        session.item.title, facts, showTitle = panel.isEmpty(),
                        buttons = buildList {
                            if (series && following != null) add(PlayerButton("Next episode", Icons.Rounded.SkipNext) {
                                state.openStreamPicker(session.item, following.id, following.label, true)
                                panel = "Sources"
                                interactionTick++
                            })
                            if (series) add(PlayerButton("Episodes", Icons.Rounded.VideoLibrary, panel == "Episodes") { toggle("Episodes") })
                            add(PlayerButton("Subtitles", Icons.Rounded.Subtitles, panel == "Subtitles") { toggle("Subtitles") })
                            add(PlayerButton("Audio", Icons.Rounded.GraphicEq, panel == "Audio") { toggle("Audio") })
                            if (!onAir) add(PlayerButton("Speed", Icons.Rounded.Speed, panel == "Speed", "${speeds[speedIdx]}×".takeIf { speeds[speedIdx] != 1f }) { toggle("Speed") })
                            add(PlayerButton("Sources", Icons.Rounded.HighQuality, panel == "Sources") {
                                if (state.streamTargetVideoId != session.videoId) state.openStreamPicker(session.item, session.videoId, session.episodeLabel, true)
                                toggle("Sources")
                            })
                            add(PlayerButton(resizeModes[resizeModeIdx].second, Icons.Rounded.AspectRatio) {
                                resizeModeIdx = (resizeModeIdx + 1) % 3
                                interactionTick++
                            })
                            add(PlayerButton("More", Icons.Rounded.MoreHoriz, panel == "More") { toggle("More") })
                        },
                        modifier = if (onAir) Modifier.padding(bottom = 8.dp) else Modifier, onAir = onAir,
                    )
                    if (panel.isEmpty() && !onAir) Row(
                        modifier = Modifier.fillMaxWidth().height(34.dp).padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val pos = if (isScrubbing) scrubPosMs else currentPosMs
                        val frac = if (durationMs > 0) (pos.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
                        Text(
                            formatTimeMs(pos),
                            modifier = Modifier.width(50.dp),
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(30.dp)
                                .then(
                                    if (!isTv) Modifier else Modifier.onKeyEvent {
                                        val key = it.nativeKeyEvent
                                        val step = when (key.keyCode) {
                                            android.view.KeyEvent.KEYCODE_DPAD_LEFT -> -10_000L
                                            android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> 10_000L
                                            else -> 0L
                                        }
                                        // Holding the key goes faster the longer it is held.
                                        if (step != 0L && key.action == android.view.KeyEvent.ACTION_DOWN) jump(step * (1 + key.repeatCount / 8))
                                        step != 0L
                                    }.clickable { togglePlay() },
                                )
                                .pointerInput(durationMs) {
                                    if (durationMs <= 0L) return@pointerInput
                                    detectTapGestures { offset ->
                                        val p = (offset.x / size.width).coerceIn(0f, 1f)
                                        val targetMs = (p * durationMs).toLong()
                                        exoPlayer.seekTo(targetMs)
                                        currentPosMs = targetMs
                                        interactionTick++
                                    }
                                }
                                .pointerInput(durationMs) {
                                    if (durationMs <= 0L) return@pointerInput
                                    detectHorizontalDragGestures(
                                        onDragStart = { offset ->
                                            isScrubbing = true
                                            val p = (offset.x / size.width).coerceIn(0f, 1f)
                                            scrubPosMs = (p * durationMs).toLong()
                                            interactionTick++
                                        },
                                        onHorizontalDrag = { change, _ ->
                                            change.consume()
                                            val p = (change.position.x / size.width).coerceIn(0f, 1f)
                                            scrubPosMs = (p * durationMs).toLong()
                                            interactionTick++
                                        },
                                        onDragEnd = {
                                            exoPlayer.seekTo(scrubPosMs)
                                            currentPosMs = scrubPosMs
                                            isScrubbing = false
                                            interactionTick++
                                        },
                                        onDragCancel = {
                                            isScrubbing = false
                                        },
                                    )
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            var barWidth by remember { mutableIntStateOf(0) }
                            seekPictures.takeIf { isScrubbing }?.at(pos)?.let { picture ->
                                SeekPreview(
                                    picture, formatTimeMs(pos),
                                    Modifier.align(Alignment.TopStart).wrapContentSize(Alignment.TopStart, unbounded = true).offset {
                                        val width = 168.dp.roundToPx()
                                        IntOffset((frac * barWidth - width / 2f).toInt().coerceIn(0, (barWidth - width).coerceAtLeast(0)), -104.dp.roundToPx())
                                    },
                                )
                            }
                            Canvas(Modifier.fillMaxWidth().height(20.dp).onSizeChanged { barWidth = it.width }) {
                                val trackH = 4.dp.toPx()
                                val topY = (size.height - trackH) / 2f
                                val corner = CornerRadius(trackH / 2f, trackH / 2f)
                                drawRoundRect(
                                    color = Color.White.copy(alpha = 0.22f),
                                    topLeft = Offset(0f, topY),
                                    size = Size(size.width, trackH),
                                    cornerRadius = corner,
                                )
                                if (intro != null && intro.endMs in 1L..durationMs) {
                                    val startX = (intro.startMs.toFloat() / durationMs).coerceIn(0f, 1f) * size.width
                                    val endX = (intro.endMs.toFloat() / durationMs).coerceIn(0f, 1f) * size.width
                                    if (endX > startX) {
                                        drawRoundRect(
                                            color = Color(0xFFFFCD91).copy(alpha = 0.78f),
                                            topLeft = Offset(startX, topY),
                                            size = Size((endX - startX).coerceAtLeast(trackH), trackH),
                                            cornerRadius = corner,
                                        )
                                    }
                                }
                                val activeW = (frac * size.width).coerceIn(0f, size.width)
                                if (activeW > 0f) {
                                    drawRoundRect(
                                        brush = Brush.horizontalGradient(
                                            listOf(c.accent.copy(alpha = 0.85f), c.accent),
                                        ),
                                        topLeft = Offset(0f, topY),
                                        size = Size(activeW, trackH),
                                        cornerRadius = corner,
                                    )
                                }
                                val thumbR = if (isScrubbing) 8.5.dp.toPx() else 6.5.dp.toPx()
                                val thumbCenter = Offset(activeW.coerceIn(thumbR, (size.width - thumbR).coerceAtLeast(thumbR)), size.height / 2f)
                                drawCircle(
                                    color = c.accent.copy(alpha = if (isScrubbing) 0.50f else 0.28f),
                                    radius = thumbR + 5.dp.toPx(),
                                    center = thumbCenter,
                                )
                                drawCircle(
                                    color = Color.White,
                                    radius = thumbR,
                                    center = thumbCenter,
                                )
                            }
                        }
                        Text(
                            if (showTimeLeft) formatTimeMs((durationMs - pos).coerceAtLeast(0)) + " left" else formatTimeMs(durationMs),
                            modifier = Modifier.widthIn(min = 50.dp).clickable { showTimeLeft = !showTimeLeft },
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.End,
                            maxLines = 1,
                        )
                    }
                }
                if(panel.isNotEmpty()) {
                    val split=panel=="Episodes"
                    val shape=RoundedCornerShape(22.dp)
                    Row(Modifier.focusRequester(panelFocus).focusGroup().align(if(split)Alignment.Center else Alignment.CenterEnd).padding(top=10.dp,bottom=64.dp)
                        .fillMaxWidth(if(split).78f else .44f).fillMaxHeight().glass(shape)
                        .clickable(interactionSource=remember{androidx.compose.foundation.interaction.MutableInteractionSource()},indication=null){}.padding(14.dp)){
                        if(split) Box(Modifier.weight(.7f).fillMaxHeight().clip(RoundedCornerShape(14.dp))){
                            RealPosterImage(session.item.backgroundUrl?:session.item.posterUrl,session.item.title,Modifier.fillMaxSize())
                            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent,Color.Black.copy(.85f)))))
                            NameText(session.item.title,Modifier.align(Alignment.BottomStart).padding(12.dp),color=Color.White,fontWeight=FontWeight.Bold,maxLines=2)
                        }
                        Column(Modifier.weight(1f).padding(start=if(split)12.dp else 0.dp)){
                            Row(verticalAlignment=Alignment.CenterVertically){
                                Text(
                                    panel,
                                    Modifier.weight(1f),
                                    color = Color.White,
                                    fontFamily = com.pova.ui.theme.PovaDisplayFont,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 19.sp,
                                )
                                if(panel=="Sources")IconButton(onClick={state.retrySources(true)}){Icon(Icons.Rounded.Refresh,"Refresh",tint=Color.White)}
                                IconButton(onClick={panel="";interactionTick++}){Icon(Icons.Rounded.Close,"Close",tint=Color.White)}
                            }
                            when(panel){
                                "Episodes" -> {

                                    if(episodes.isEmpty()) Text(if(state.isLoadingDetails) "Loading episodes…" else "Episode list unavailable",color=Color.LightGray)
                                    else {
                                        val seasons=episodes.map{it.season}.distinct()
                                        var season by remember(episodes){mutableIntStateOf(episodes.find{it.id==session.videoId}?.season?:seasons.first())}
                                        LazyRow(horizontalArrangement=Arrangement.spacedBy(6.dp)){items(seasons){n->OptPill("S$n",season==n){season=n}}}
                                        val seasonItems=episodes.filter { it.season==season }
                                        val episodeScroll=androidx.compose.foundation.lazy.rememberLazyListState()
                                        LaunchedEffect(season,session.videoId){
                                            episodeScroll.scrollToItem(seasonItems.indexOfFirst { it.id==session.videoId }.coerceAtLeast(0))
                                        }
                                        LazyColumn(state=episodeScroll) {items(seasonItems){ep->
                                            PlayerOption("E${ep.episode}  ·  ${ep.title}",ep.id==session.videoId){
                                                state.openStreamPicker(session.item,ep.id,"S${ep.season} E${ep.episode} · ${ep.title}",true)
                                                panel="Sources"
                                            }
                                        }}
                                    }
                                }
                                "Channels" -> channel?.let { ChannelList(state.live, it) }
                                "Sources" -> {
                                    Text(state.streamTargetLabel,color=Color.LightGray,fontSize=11.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                                    SourceList(state,orbit,true,Modifier.weight(1f)){source->
                                        if(source!=session.stream || state.streamTargetVideoId!=session.videoId)
                                            state.playSource(source,if(state.streamTargetVideoId==session.videoId)exoPlayer.currentPosition else 0L)
                                        panel=""
                                    }
                                }
                                else -> Column(Modifier.verticalScroll(rememberScrollState())){
                                    when(panel){
                                        "Stream info" -> {
                                            val video=exoPlayer.videoFormat
                                            val audio=exoPlayer.audioFormat
                                            NameText(session.stream.addonName,color=orbit)
                                            Text(video?.let { "${it.width} × ${it.height} · ${it.sampleMimeType.orEmpty()}" } ?: "Video unavailable",color=Color.White)
                                            Text(audio?.let { "${it.sampleMimeType.orEmpty()} · ${it.channelCount} channels" } ?: "Audio unavailable",color=Color.White)
                                            PlayerOption("Back"){panel="More"}
                                        }
                                        "Cast" -> {
                                            CastDevices(cast, session.stream.headers.isNotEmpty(), remember { MediaRouter.getInstance(context) })
                                            PlayerOption("Mirror the whole screen instead"){
                                                runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_CAST_SETTINGS)) }
                                                    .onFailure { state.toastMessage="Cast settings unavailable" }
                                            }
                                        }
                                        "Speed" -> speeds.sorted().forEach { rate ->
                                            PlayerOption("$rate×",speeds[speedIdx]==rate){
                                                speedIdx=speeds.indexOf(rate)
                                                exoPlayer.setPlaybackSpeed(rate)
                                            }
                                        }
                                        "Audio" -> {
                                            PlayerOption("Sound · $soundMode"){
                                                soundMode=when(soundMode){"Original"->"Dialogue";"Dialogue"->"Cinema";else->"Original"}
                                            }
                                            if(audioTracks.isEmpty())Text("No audio tracks available",color=Color.LightGray)
                                            audioTracks.forEach{(label,g,i)-> PlayerOption(label,selectedAudio==(g to i)){
                                                exoPlayer.trackSelectionParameters=exoPlayer.trackSelectionParameters.buildUpon()
                                                    .setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup,i)).build()
                                                selectedAudio=g to i
                                            }}
                                        }
                                        "Subtitles" -> {
                                            PlayerOption("Off",selectedSub==null){
                                                exoPlayer.trackSelectionParameters=exoPlayer.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT,true).build()
                                                selectedSub=null
                                            }
                                            subtitleTracks.forEach{(label,g,i)-> PlayerOption(label,selectedSub==(g to i)){
                                                exoPlayer.trackSelectionParameters=exoPlayer.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT,false)
                                                    .setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup,i)).build()
                                                selectedSub=g to i
                                            }}
                                            PlayerOption("Import VTT / SRT"){picker.launch(arrayOf("*/*"))}
                                            PlayerOption(if(fetching) "Searching…" else "Find subtitles"){
                                                if(!fetching) captionScope.launch {
                                                    fetching=true
                                                    captionError=null
                                                    var problem: String? = null
                                                    try {
                                                        if (state.subtitles.isReady) try {
                                                            val some = state.subtitles.find(session.item, spot)
                                                            foundSubtitles.clear()
                                                            foundSubtitles.addAll(some)
                                                        } catch (e: com.pova.ui.data.SubtitleProblem) { problem = e.message }
                                                        val providers=state.installedAddons.filter { it.enabled && it.supportsResource("subtitles") }
                                                        for(provider in providers){
                                                            val results=try {
                                                                com.pova.ui.data.AddonRepository.fetchCaptions(provider,session.item.type,session.videoId)
                                                            } catch(e:kotlinx.coroutines.CancellationException){throw e}
                                                            catch(e:Exception){emptyList()}
                                                            results.forEach { candidate -> if(onlineTracks.none { it.second==candidate.second }) onlineTracks.add(candidate) }
                                                        }
                                                        captionError = problem ?: when {
                                                            onlineTracks.isNotEmpty() || foundSubtitles.isNotEmpty() -> null
                                                            state.subtitles.isReady -> "No subtitles found in your languages."
                                                            else -> "No subtitles found. Add an OpenSubtitles key in Settings, under Sources, to find more."
                                                        }
                                                    } finally {fetching=false}
                                                }
                                            }
                                            foundSubtitles.forEach { one ->
                                                val about = listOfNotNull(com.pova.ui.data.OpenSubtitles.names[one.language], one.release.ifEmpty { null }, if (one.forDeaf) "With sound notes" else null)
                                                PlayerOption(about.joinToString(" · "), pickedSubtitle == one.file) {
                                                    if (!fetching && pickedSubtitle != one.file) captionScope.launch {
                                                        fetching = true
                                                        captionError = null
                                                        try { attachCaption(state.subtitles.linkOf(one), one.file) }
                                                        catch (e: com.pova.ui.data.SubtitleProblem) { captionError = e.message }
                                                        finally { fetching = false }
                                                    }
                                                }
                                            }
                                            onlineTracks.forEachIndexed { n,(lang,url) ->
                                                PlayerOption("Online · $lang · ${n+1}",captionInput==url){attachCaption(url)}
                                            }
                                            captionError?.let { Text(it,color=Color.White) }
                                            SubtitleTimingRow(subtitleShift, ::shiftSubtitles)
                                            PlayerOption("Colour · "+listOf("White","Yellow","Cyan")[captionColor]){captionColor=(captionColor+1)%3}
                                            PlayerOption("Bold",captionBold){captionBold=!captionBold}
                                            PlayerOption("Position · $captionBottom%"){captionBottom=if(captionBottom>=32) 8 else captionBottom+8}
                                            PlayerOption("Edge · "+listOf("Outline","Shadow","None")[state.subtitleEdgeMode.coerceIn(0,2)]){
                                                state.subtitleEdgeMode=(state.subtitleEdgeMode+1)%3;state.persistPrefs()
                                            }

                                            PlayerOption("Size  ·  "+listOf("S","M","L","XL")[state.subtitleSizeLevel.coerceIn(0,3)]){
                                                state.subtitleSizeLevel=(state.subtitleSizeLevel+1)%4;state.persistPrefs()
                                            }
                                            PlayerOption("Background  ·  "+listOf("Off","Box","Solid")[state.subtitleBgMode.coerceIn(0,2)]){
                                                state.subtitleBgMode=(state.subtitleBgMode+1)%3;state.persistPrefs()
                                            }
                                        }
                                        "More" -> {
                                            PlayerOption("Stream information"){panel="Stream info"}
                                            if(!isTv && session.stream.url?.startsWith("http")==true) PlayerOption("Cast to TV"){panel="Cast"}
                                            if(session.stream.url?.startsWith("http")==true) PlayerOption("Open in another player"){
                                                val uri=android.net.Uri.parse(session.stream.url.orEmpty())
                                                if(uri.scheme in listOf("http","https")){
                                                    val intent=android.content.Intent(android.content.Intent.ACTION_VIEW).setDataAndType(uri,"video/*")
                                                    runCatching { context.startActivity(android.content.Intent.createChooser(intent,"Open stream with"));exoPlayer.pause() }
                                                        .onFailure { state.toastMessage="No compatible player" }
                                                }
                                            }

                                            if (!onAir) PlayerOption("Speed  ·  ${speeds[speedIdx]}×"){speedIdx=(speedIdx+1)%speeds.size;exoPlayer.setPlaybackSpeed(speeds[speedIdx])}
                                            PlayerOption(if(isMuted)"Sound on" else "Mute"){isMuted=!isMuted;exoPlayer.volume=if(isMuted)0f else 1f}
                                            PlayerOption("Aspect ratio  ·  ${resizeModes[resizeModeIdx].second}"){resizeModeIdx=(resizeModeIdx+1)%3}
                                            Text("Brightness",color=Color.White,modifier=Modifier.padding(start=12.dp))
                                            Slider(brightness,{brightness=it;activity?.window?.let { w-> w.attributes=w.attributes.apply{screenBrightness=brightness} }},valueRange=.05f..1f,colors=androidx.compose.material3.SliderDefaults.colors(thumbColor=orbit,activeTrackColor=orbit,inactiveTrackColor=Color.White.copy(.20f)))
                                            PlayerOption("Sleep timer  ·  "+if(sleepMinutes==0)"Off" else "$sleepMinutes min"){
                                                sleepMinutes=when(sleepMinutes){0->15;15->30;30->60;else->0}
                                            }
                                            if(!isTv && context.packageManager.hasSystemFeature("android.software.picture_in_picture"))
                                                PlayerOption("Picture in picture"){panel="";showControls=false;runCatching { activity?.enterPictureInPictureMode(android.app.PictureInPictureParams.Builder().build()) }}
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        val skip = if (state.skipIntroEnabled && panel.isEmpty() && !isLocked && errorMsg == null && !cast.isCasting) {
            introSkip(currentPosMs, durationMs, intro?.startMs ?: 0L, intro?.endMs ?: 0L, series, introSkipped)
        } else null
        // An exact skip shows by itself; a guessed one only comes with the controls.
        SkipIntroButton(skip?.takeIf { it.exact || showControls }, Modifier.align(Alignment.BottomEnd).padding(end = 24.dp, bottom = if (showControls) 104.dp else 24.dp)) {
            exoPlayer.seekTo(it.toMs)
            currentPosMs = it.toMs
            introSkipped = true
            state.tap()
            interactionTick++
        }

        val nextUp = following?.takeIf {
            state.autoPlayNext && !nextCancelled && !isLocked && panel.isEmpty() && errorMsg == null && !cast.isCasting &&
                (ended || state.isAutoPicking || showsNextUp(currentPosMs, durationMs))
        }
        fun playNext(episode: com.pova.ui.data.EpisodeItem) = state.playAutomatically(session.item, episode.id, episode.label, 0L) {
            state.toastMessage = "No source found for the next episode"
            nextCancelled = true
            showControls = true
            panel = "Sources"
        }
        LaunchedEffect(nextUp?.id) {
            // Looking early means the next episode is ready when this one ends.
            if (nextUp != null && state.streamTargetVideoId != nextUp.id) state.openStreamPicker(session.item, nextUp.id, nextUp.label, true)
        }
        LaunchedEffect(ended, nextUp?.id) { if (ended && nextUp != null && !state.isAutoPicking) playNext(nextUp) }
        val leftMs = (durationMs - currentPosMs).coerceAtLeast(0L)
        NextEpisodeCard(
            nextUp, session.item.backgroundUrl ?: session.item.posterUrl,
            secondsLeft = ((leftMs / speeds[speedIdx]) / 1000f).toInt().takeIf { !ended && !state.isAutoPicking },
            progress = 1f - leftMs.toFloat() / nextUpWindow(durationMs).coerceAtLeast(1L),
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 24.dp, bottom = if (showControls) 104.dp else 24.dp),
            onFocused = { offerFocused = it },
            onPlay = { nextUp?.let(::playNext) },
            onCancel = { nextCancelled = true; state.stopAutoPick() },
        )

        // Locked state unlock pill
        if (isLocked && showControls) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 24.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(0.75f))
                    .clickable {
                        isLocked = false
                        showControls = true
                        interactionTick++
                    }
                    .padding(horizontal = 20.dp, vertical = 10.dp),
            ) {
                Text("Unlock Screen", color = c.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }

        if (cast.isCasting) CastingOverlay(cast, session, currentPosMs, durationMs)

        // The buttons of the player are gone here (see above): nothing plays that they could do something to.
        if (errorMsg != null && panel.isEmpty() && !cast.isCasting) PlayerProblem(
            if (session.item.isLive) "This channel does not play" else "This does not play", errorMsg,
            other = if (channel != null) "Other channels" else "Choose another source",
            head = { modifier -> if (channel != null) ChannelHead(state.live, channel, modifier) else PlayerHeadName(session.item.title, modifier) },
            onBack = { state.activePlayer = null }, onRetry = { engine.retry() },
        ) { showControls = true; panel = if (channel != null) "Channels" else "Sources" }
    }
}

/** Moves subtitles earlier or later until they match what is said. */
@Composable
private fun SubtitleTimingRow(shiftMs: Int, onShift: (Int?) -> Unit) {
    val c = LocalPovaColors.current
    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Timing", Modifier.weight(1f), color = Color.White, fontSize = 13.sp)
            Text(SubtitleTiming.label(shiftMs), color = c.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(-1_000 to "− 1", -100 to "− 0.1", 100 to "+ 0.1", 1_000 to "+ 1").forEach { (step, label) ->
                Box(
                    Modifier.weight(1f).clip(CircleShape).background(Color.White.copy(alpha = 0.10f)).clickable { onShift(step) }.padding(vertical = 8.dp),
                    Alignment.Center,
                ) { Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
            }
        }
        Text(
            when {
                shiftMs == 0 -> "− if they come too late, + if they come too early"
                shiftMs < 0 -> "Shown earlier. Tap here to undo"
                else -> "Shown later. Tap here to undo"
            },
            Modifier.clickable(enabled = shiftMs != 0) { onShift(null) }, color = Color.LightGray, fontSize = 11.sp,
        )
    }
}

/** The phone as a remote while the TV plays. */
@Composable
private fun CastingOverlay(cast: CastControl, session: PlayerSession, positionMs: Long, durationMs: Long) {
    val c = LocalPovaColors.current
    val player = cast.player ?: return
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        RealPosterImage(session.item.backgroundUrl ?: session.item.posterUrl, session.item.title, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f)).pointerInput(Unit) { detectTapGestures { } })
        Column(
            Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Playing on ${cast.deviceName}", color = c.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            NameText(session.item.title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text("${formatTimeMs(positionMs)} / ${formatTimeMs(durationMs)}", color = Color.LightGray, fontSize = 13.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OptPill("−10s", false) { player.seekTo((player.currentPosition - 10_000).coerceAtLeast(0)) }
                OptPill("Play / Pause", true) { if (player.isPlaying) player.pause() else player.play() }
                OptPill("+10s", false) { player.seekTo(player.currentPosition + 10_000) }
                OptPill("Stop casting", false) { cast.stop() }
            }
        }
    }
}
