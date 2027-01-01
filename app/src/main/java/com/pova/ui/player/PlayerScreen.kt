@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.pova.ui.player

import com.pova.ui.theme.PovaSpace
import com.pova.ui.screens.LiveBadge
import com.pova.ui.components.RatingGold
import com.pova.ui.components.pictureCard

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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Refresh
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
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
import com.pova.ui.screens.SourceList
import com.pova.ui.screens.prepareOrbitCaption
import com.pova.ui.theme.LocalPovaColors
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.key
import androidx.compose.foundation.focusGroup
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.mediarouter.media.MediaRouter
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

internal fun formatTimeMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    val locale = java.util.Locale.getDefault(java.util.Locale.Category.FORMAT)
    return if (h > 0L) String.format(locale, "%d:%02d:%02d", h, m, s) else String.format(locale, "%02d:%02d", m, s)
}

/** Shows the player while something plays. Changing source swaps the player but keeps the window set up. */
@Composable
fun PovaPlayerHost(state: PovaAppState, shown: String = "") {
    val session = state.activePlayer ?: return
    PlayerWindow()
    // Video cannot be captured, so the player's glass is the plain tinted kind.
    androidx.compose.runtime.CompositionLocalProvider(LocalGlassBackdrop provides null) {
        // [shown] is a film that is on already. A film shows its picture and logo until it starts. Another source for the same film goes on where it was, so then it does not.
        val started = remember { arrayOf(shown) }
        val film = session.item.id + "|" + session.videoId
        val stopAtEnd = remember(film) { mutableStateOf(false) }
        key(session) { PlayerScreen(session, state, stopAtEnd, isStart = started[0] != film) { started[0] = film } }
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
private fun PlayerScreen(session: PlayerSession, state: PovaAppState, stopAtEnd: androidx.compose.runtime.MutableState<Boolean>, isStart: Boolean, onStarted: () -> Unit) {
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
    val speeds = playbackSpeeds
    var panel by remember { mutableStateOf("") }
    var sleepMinutes by remember { mutableIntStateOf(0) }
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
    val taps = remember { SeekTaps() }
    /** Where a swipe on a channel leads when the finger lets go now. */
    var channelTurn by remember { mutableIntStateOf(0) }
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
    val importedFont = com.pova.ui.screens.captionTypeface(state.activeProfile.id)
    var captionFont by remember(importedFont) { mutableIntStateOf(if (importedFont == null) 0 else 3) }
    var bufferedMs by remember { mutableLongStateOf(0L) }
    var videoTracks by remember { mutableStateOf<List<Triple<Int, Tracks.Group, Int>>>(emptyList()) }
    var pickedHeight by remember { mutableStateOf<Int?>(null) }
    var openLanguage by remember { mutableStateOf("") }
    var captionBold by remember { mutableStateOf(true) }
    var captionBottom by remember { mutableIntStateOf(8) }
    var soundMode by remember { mutableStateOf("Original") }
    var captionError by remember { mutableStateOf<String?>(null) }
    val choices = remember(state.activeProfile.id, session.item.id) {
        SeriesChoices(state.storage, if (channel == null) seriesKey(state.activeProfile.id,session.item) else null)
    }
    var speedIdx by remember(choices) { mutableIntStateOf(choices.speed ?: state.defaultSpeedIdx.coerceIn(0, speeds.lastIndex)) }
    var resizeModeIdx by remember(choices) { mutableIntStateOf(choices.picture ?: state.defaultResizeMode.coerceIn(0, 2)) }
    fun fitPicture(index: Int?) { choices.picture(index); resizeModeIdx = index ?: state.defaultResizeMode.coerceIn(0, 2); interactionTick++ }
    val engineScope = rememberCoroutineScope()
    val engine = remember {
        PlayerEngine(context, engineScope, session, state.hardwareDecoding, state.autoSwitchesLeft, state.playback.startOf(session),
            onFailure = { state.playback.failedSources.record(session.stream.url, it) },
            onPlaying = { state.playback.failedSources.playing(session.stream.url) },
        ) { state.playNextSource(it) }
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
        engine.subtitleTiming.set(choices.delay, choices.drift)
        exoPlayer.apply {
            if (choices.text?.origin == "off") trackSelectionParameters = trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT,true).build()
            setPlaybackSpeed(speeds[speedIdx])
            if (state.preferredAudioLang != "auto") {
                trackSelectionParameters = trackSelectionParameters.buildUpon()
                    .setPreferredAudioLanguage(state.preferredAudioLang).build()
            }
            addListener(object : Player.Listener {
                override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
                if (!cast.isCasting) currentPosMs = newPosition.positionMs.coerceAtLeast(0L)
            }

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
                        if (engine.isResting) return@launch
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
                                val codec=formatName(fmt.sampleMimeType)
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
                    selectedAudio?.let { (g,i) ->
                        if (choices.pendingAudio == g.choice(i)) {
                            choices.save("audio",choices.pendingAudio)
                            choices.pendingAudio = null
                        }
                    }
                    selectedSub?.let { (g,i) ->
                        if (choices.pendingText == g.choice(i)) {
                            choices.save("text",choices.pendingText)
                            choices.pendingText = null
                        }
                    }
                    audioTracks = aList
                    videoTracks = tracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }.flatMap { g -> (0 until g.length).filter(g::isTrackSupported).map { Triple(g.getTrackFormat(it).height, g, it) } }
                        .filter { it.first > 0 }.sortedByDescending { it.first }.distinctBy { it.first }
                    subtitleTracks = sList
                }
            })
        }
    }

    LaunchedEffect(audioTracks, subtitleTracks) {
        fun restore(type: Int, wanted: TrackChoice?, all: List<Triple<String, Tracks.Group, Int>>) {
            if (wanted?.origin != "embedded") return
            val (_,g,i) = wanted.match(all.filter { it.second.isTrackSupported(it.third) }) { it.second.choice(it.third) } ?: return
            if (g.isTrackSelected(i)) return
            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(type,false).setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup,i)).build()
        }
        if (!choices.manualAudio) restore(C.TRACK_TYPE_AUDIO,choices.audio,audioTracks)
        if (!choices.manualText) restore(C.TRACK_TYPE_TEXT,choices.text,subtitleTracks)
    }
    val onlineTracks=remember { androidx.compose.runtime.mutableStateListOf<Pair<String,String>>().apply {addAll(session.stream.captions)} }
    var fetching by remember { mutableStateOf(false) }
    val foundSubtitles = remember { androidx.compose.runtime.mutableStateListOf<com.pova.ui.data.FoundSubtitle>() }
    var external by remember { mutableStateOf<ExternalCaptions?>(null) }
    var captionView by remember { mutableStateOf<androidx.media3.ui.SubtitleView?>(null) }
    val pickedSubtitle = external?.fileId
    val origins = remember { androidx.compose.runtime.mutableStateMapOf<String, String>() }
    val captionScope=rememberCoroutineScope()
    val captionInput = external?.input
    var subtitleShift by remember { mutableIntStateOf(choices.delay) }
    var subtitleDrift by remember { mutableStateOf(choices.drift) }
    var syncPoints by remember { mutableStateOf<Pair<Pair<Long, Int>?, Pair<Long, Int>?>>(null to null) }
    fun keepTiming() {
        val timing = engine.subtitleTiming
        subtitleShift = timing.shiftMs
        subtitleDrift = timing.drift
        choices.delay(subtitleShift, subtitleDrift)
        interactionTick++
    }
    fun shiftSubtitles(byMs: Int?) {
        val timing = engine.subtitleTiming
        if (byMs == null) { timing.reset(); syncPoints = null to null } else timing.move(byMs)
        keepTiming()
    }
    /** The subtitles are right here. With two such places they are right everywhere between and after them. */
    fun setSyncPoint(second: Boolean) {
        val here = exoPlayer.currentPosition.let { it to engine.subtitleTiming.at(it) }
        syncPoints = if (second) syncPoints.first to here else here to syncPoints.second
        val (a, b) = syncPoints
        if (a != null && b != null) state.toastMessage = if (engine.subtitleTiming.fit(a, b)) "Subtitles follow both points now" else "Choose two points further apart"
        keepTiming()
    }
    var captionJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val encodings = listOf("UTF-8", "Windows-1252", "Windows-1251", "Shift_JIS", "GB18030", "Windows-1256")
    var encoding by remember { mutableIntStateOf(0) }
    val requests = remember { CaptionRequests() }
    fun cancelImport() {
        requests.invalidate()
        captionJob?.cancel()
        captionError = null
    }
    fun attachCaption(input: String = "", found: Long? = null, label: String = "Imported",
                      preference: TrackChoice? = null, automatic: Boolean = false,
                      resolve: suspend () -> String = { input }) {
        cancelImport()
        if (!automatic) choices.manualText = true
        choices.pendingText = null
        val request = requests.current
        captionJob = captionScope.launch {
            captionError = "Loading subtitles…"
            try {
                val url = resolve()
                val path = com.pova.ui.screens.retryCaption(url.startsWith("https://")) {
                    prepareOrbitCaption(context, url, encodings[encoding])
                }
                val track = parseExternal(path, url, found, label)
                coroutineContext.ensureActive()
                if (request != requests.current) return@launch
                exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
                    .clearOverridesOfType(C.TRACK_TYPE_TEXT).setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
                selectedSub = null
                external = track
                if (!automatic) choices.save("text", preference)
                captionError = null
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: com.pova.ui.data.SubtitleProblem) { if (request == requests.current) captionError = e.message }
            catch (_: java.io.IOException) { if (request == requests.current) captionError = "Could not read the subtitle file. Check the link or try another track." }
            catch (_: Exception) { if (request == requests.current) captionError = "No readable subtitles. Choose a UTF-8 ASS, VTT or SRT file." }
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
            if (!cast.isCasting && !isPlaying && !isBuffering) {
                // Seek and resume events wake a paused player without a continuous half-second poll.
                val position = currentPosMs
                kotlinx.coroutines.withTimeoutOrNull(2_000) {
                    androidx.compose.runtime.snapshotFlow { isPlaying || isBuffering || cast.isCasting || currentPosMs != position }.first { it }
                }
                lastLook = android.os.SystemClock.elapsedRealtime()
            } else if (showControls || cast.isCasting || showsNextUp(currentPosMs, durationMs)) delay(500)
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
            currentPosMs = active.currentPosition.coerceAtLeast(0L)
            if (active.duration > 0L) durationMs = active.duration
            bufferedMs = active.bufferedPosition
            if (look - lastSave >= 15_000L && currentPosMs != savedPos) {
                lastSave = look
                savedPos = currentPosMs
                savePlace()
            }
        }
    }

    var preview by remember { mutableStateOf<androidx.media3.ui.SubtitleView?>(null) }
    // Apply live subtitle styling whenever settings change
    LaunchedEffect(preview, playerViewRef, captionView, state.subtitleSizeLevel, state.subtitleBgMode, state.subtitleEdgeMode,captionColor,captionBottom,captionBold,captionFont) {
        listOfNotNull(playerViewRef?.subtitleView, captionView, preview).forEach { sv ->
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
            if (sv === preview) sv.setFixedTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 300f * fracSizes[state.subtitleSizeLevel.coerceIn(0, 3)])
            else sv.setFractionalTextSize(fracSizes[state.subtitleSizeLevel.coerceIn(0, 3)])
            sv.setStyle(
                CaptionStyleCompat(
                    listOf(android.graphics.Color.WHITE,android.graphics.Color.YELLOW,android.graphics.Color.CYAN)[captionColor],
                    bgColors[state.subtitleBgMode.coerceIn(0, 2)],
                    android.graphics.Color.TRANSPARENT,
                    edgeTypes[state.subtitleEdgeMode.coerceIn(0, 2)],
                    android.graphics.Color.BLACK,
                    android.graphics.Typeface.create(listOf(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.SERIF, android.graphics.Typeface.MONOSPACE, importedFont ?: android.graphics.Typeface.DEFAULT)[captionFont], if (captionBold) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL),
                ),
            )
        }
    }

    val endLabel = endTimerLabel(session.item.type, onAir || channel != null || session.item.isLive, cast.isCasting)
    LaunchedEffect(ended, endLabel, stopAtEnd.value) {
        if (endLabel == null) stopAtEnd.value = false
        if (ended && stopAtEnd.value) {
            nextCancelled = true
            state.stopAutoPick()
            exoPlayer.pause()
            showControls = true
            stopAtEnd.value = false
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
            if (!session.item.isLive && pos > 0L) state.playback.leaveAt(session, pos)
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
    val resting = remember { arrayOfNulls<kotlinx.coroutines.Job>(1) }
    // Leaving the app pauses; picture-in-picture does not count as leaving.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        exoPlayer.pause()
        if (!cast.isCasting) currentPosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
        savePlace()
        resting[0]?.cancel()
        // A short look at another app costs a film nothing. A channel goes on loading while it is paused, so it stops at once.
        if (!cast.isCasting) resting[0] = engineScope.launch {
            delay(if (onAir) 2_000L else 60_000L)
            engine.rest()
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        resting[0]?.cancel()
        engine.wake(toLive = onAir)
    }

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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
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

        if (external != null) {
            AndroidView(factory = { ctx -> androidx.media3.ui.SubtitleView(ctx).also { captionView = it } },
                modifier = Modifier.fillMaxSize())
            DisposableEffect(captionView, external, subtitleShift, subtitleDrift, exoPlayer) {
                val stop = captionView?.let { external?.bind(exoPlayer, it, engine.subtitleTiming) }
                onDispose { stop?.invoke() }
            }
            DisposableEffect(Unit) { onDispose { captionView = null } }
        }

        val prefs = state.settings
        val canHold = com.pova.ui.model.holdAllowed(prefs.holdSpeed, isLocked, onAir, cast.isCasting)
        var seekStart by remember { mutableLongStateOf(0L) }
        var seekPreview by remember { mutableStateOf<Long?>(null) }
        var holding by remember { mutableStateOf(false) }
        if (holding && canHold) {
            DisposableEffect(exoPlayer) {
                val oldSpeed = exoPlayer.playbackParameters
                exoPlayer.setPlaybackSpeed(2f)
                onDispose { exoPlayer.playbackParameters = oldSpeed }
            }
            Text("▶▶  2×", Modifier.align(Alignment.TopCenter).padding(top = 18.dp)
                .background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(24.dp))
                .padding(horizontal = 18.dp, vertical = 8.dp), color = Color.White)
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(isLocked, onAir, canHold, prefs.tapSeconds) {
                    detectTapGestures(
                        onLongPress = if (canHold) ({ _ -> if (exoPlayer.isPlaying) holding = true }) else null,
                        onPress = {
                            try { tryAwaitRelease() } finally { holding = false }
                        },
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
                            val seconds = prefs.tapSeconds
                            val delta = seconds * if (isLeft) -1000L else 1000L
                            if (durationMs <= 0L) return@detectTapGestures
                            val from = exoPlayer.currentPosition
                            val target = (from + delta).coerceIn(0L, durationMs)
                            val moved = taps.add(target - from, android.os.SystemClock.elapsedRealtime())
                            exoPlayer.seekTo(target)
                            state.tap()
                            currentPosMs = target
                            seekBadge = if (isLeft) "−${moved}s" else "+${moved}s"
                            interactionTick++
                        },
                    )
                }
                .pointerInput(isLocked, onAir, cast.isCasting, exoPlayer) {
                    if (isLocked) return@pointerInput
                    var axis: SwipeAxis? = null
                    var isLeftSide = false
                    var origin = 0L
                    var dx = 0f
                    var dy = 0f
                    try {
                        // Compose waits for touch slop. Pick one axis for the rest of this drag.
                        detectDragGestures(
                            onDragStart = { at ->
                                axis = null
                                dx = 0f
                                dy = 0f
                                isLeftSide = at.x < size.width / 2f
                                origin = exoPlayer.currentPosition
                                seekStart = origin
                            },
                            onDragCancel = { seekPreview = null; channelTurn = 0 },
                            onDragEnd = {
                                val turn = channelTurn
                                channelTurn = 0
                                if (turn != 0 && channel != null) { state.tap(); state.live.step(channel, turn) }
                                seekPreview?.let { target ->
                                    if (!onAir && !cast.isCasting && exoPlayer.isCurrentMediaItemSeekable) {
                                        exoPlayer.seekTo(target)
                                        currentPosMs = target
                                        interactionTick++
                                    }
                                }
                                seekPreview = null
                            },
                        ) { change, amount ->
                            dx += amount.x
                            dy += amount.y
                            if (axis == null) axis = swipeAxis(dx, dy)
                            if (axis == null || holding) return@detectDragGestures
                            change.consume()
                            if (axis == SwipeAxis.HORIZONTAL) {
                                if (channel != null) channelTurn = if (cast.isCasting) 0 else channelSwipe(dx, size.width)
                                else if (!onAir && !cast.isCasting && durationMs > 0 && exoPlayer.isCurrentMediaItemSeekable) {
                                    seekPreview = swipeTarget(origin, dx, size.width, durationMs)
                                }
                                return@detectDragGestures
                            }
                            if (if (isLeftSide) !prefs.brightnessSwipe else !prefs.volumeSwipe) return@detectDragGestures
                            val delta = -amount.y / size.height.coerceAtLeast(1).toFloat() * 1.4f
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
                    } finally { seekPreview = null; channelTurn = 0 }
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

        // The menus that led to the one on show, so that the way back goes through them.
        val trail = remember { androidx.compose.runtime.mutableStateListOf<String>() }
        val lastPanel = remember { arrayOf("") }
        LaunchedEffect(panel) { if (panel.isEmpty()) trail.clear() }
        fun go(name: String) {
            if (panel.isEmpty() || name.isEmpty()) trail.clear() else trail.add(panel)
            panel = name
            interactionTick++
        }
        fun launchExternal() {
            val url = session.stream.url ?: return
            val intent = android.content.Intent(android.content.Intent.ACTION_VIEW)
                .setDataAndType(android.net.Uri.parse(url), "video/*")
            runCatching {
                context.startActivity(android.content.Intent.createChooser(intent, "Open stream with"))
                exoPlayer.pause()
            }.onFailure { state.toastMessage = "No compatible player" }
        }
        fun goBack() { panel = trail.removeLastOrNull().orEmpty(); interactionTick++ }
        androidx.activity.compose.BackHandler(enabled=panel.isNotEmpty() || isLocked) {
            if (panel.isNotEmpty()) goBack() else isLocked=false
            showControls=true
            interactionTick++
        }
        LaunchedEffect(errorMsg) { if (errorMsg != null) { isLocked = false; showControls = true } }
        fun originOf(url: String) = origins[url] ?: session.stream.addonName.ifBlank { "Stream" }
        fun onlineChoice(lang: String, url: String) = TrackChoice("addon:" + originOf(url).substringBefore('/').take(80),lang)
        fun openChoice(one: com.pova.ui.data.FoundSubtitle) = TrackChoice("opensubs",one.language,if (one.forDeaf) 1 else 0)
        fun restoreOnline() {
            val saved = choices.text ?: return
            if (choices.manualText || external != null || captionJob?.isActive == true) return
            saved.match(onlineTracks) { onlineChoice(it.first,it.second) }?.let {
                attachCaption(it.second,label=it.first,automatic=true)
            }
            saved.match(foundSubtitles,::openChoice)?.let { one ->
                attachCaption(found=one.file,label=one.language,automatic=true) { state.subtitles.linkOf(one) }
            }
        }
        LaunchedEffect(Unit) {
            val saved = choices.text ?: return@LaunchedEffect
            if (choices.manualText || state.isOffline || session.item.isLive) return@LaunchedEffect
            restoreOnline()
            if (external != null || captionJob?.isActive == true) return@LaunchedEffect
            // Only request the previously selected service for this exact episode.
            if (saved.origin == "opensubs" && state.subtitles.isReady && spot != null) {
                try {
                    val results = state.subtitles.find(session.item,spot)
                    if (!choices.manualText && !fetching && foundSubtitles.isEmpty()) foundSubtitles.addAll(results)
                } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (_: Exception) { return@LaunchedEffect }
            } else if (saved.origin.startsWith("addon:") && session.videoId != session.item.id) {
                val source = state.installedAddons.singleOrNull { it.enabled && it.supportsResource("subtitles") &&
                    it.name == saved.origin.removePrefix("addon:") } ?: return@LaunchedEffect
                val results = try {
                    com.pova.ui.data.AddonRepository.fetchCaptions(source,session.item.type,session.videoId)
                } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (_: Exception) { return@LaunchedEffect }
                if (choices.manualText || fetching) return@LaunchedEffect
                for ((language,url) in results) if (onlineTracks.none { it.second == url }) {
                    origins[url] = source.name
                    onlineTracks.add(language.substringBefore(" · ") to url)
                }
            }
            restoreOnline()
        }
        fun findSubtitles() {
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
                            results.forEach { candidate ->
                                if (onlineTracks.none { it.second == candidate.second }) {
                                    origins[candidate.second] = provider.name
                                    onlineTracks.add(candidate.first.substringBefore(" · ") to candidate.second)
                                }
                            }
                        }
                        restoreOnline()
                        if (captionJob?.isActive != true && captionError == null) captionError = problem ?: when {
                            onlineTracks.isNotEmpty() || foundSubtitles.isNotEmpty() -> null
                            state.subtitles.isReady -> "No subtitles found in your languages."
                            else -> "No subtitles found. Add an OpenSubtitles key in Settings, under Add-ons, to find more."
                        }
                    } finally {fetching=false}
                }
        }
        fun off() {
            choices.manualText = true
            choices.pendingText = null
            choices.save("text",TrackChoice("off"))
            cancelImport()
            external = null
            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
            selectedSub = null
        }
        fun read(g: Tracks.Group, i: Int) {
            choices.manualText = true
            choices.pendingText = g.choice(i)
            if (selectedSub == (g to i)) choices.save("text",choices.pendingText)
            cancelImport()
            external = null
            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, i)).build()
            // onTracksChanged confirms the active embedded track.
        }
        fun language(label: String) = label.substringBefore(" · ")
        @Composable
        fun AudioList() {
            if (audioTracks.isEmpty()) PanelRow("Original", true) {}
            audioTracks.forEach { (label, g, i) ->
                PanelRow(label, selectedAudio == (g to i)) {
                    choices.manualAudio = true
                    choices.pendingAudio = g.choice(i)
                    if (selectedAudio == (g to i)) choices.save("audio",choices.pendingAudio)
                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon().setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, i)).build()
                    // onTracksChanged confirms the active audio track.
                }
            }
        }
        @Composable
        fun SubtitleList() {
            PanelRow("Off", selectedSub == null && external == null) { off() }
            if (external?.input?.startsWith("content:") == true) PanelRow("Local file", true) { cancelImport() }
            // One line for each language; where it has several, they open on a page of their own.
            subtitleTracks.groupBy { language(it.first) }.forEach { (name, all) ->
                PanelRow("Embedded · $name", all.any { selectedSub == (it.second to it.third) }, "${all.size}".takeIf { all.size > 1 }) {
                    if (all.size == 1) read(all[0].second, all[0].third) else { openLanguage = name; go("Language") }
                }
            }
            foundSubtitles.forEach { one ->
                val about = listOfNotNull(com.pova.ui.data.OpenSubtitles.names[one.language], one.release.ifEmpty { null }, if (one.forDeaf) "With sound notes" else null)
                PanelRow("OpenSubtitles · " + about.joinToString(" · "), pickedSubtitle == one.file) {
                    if (pickedSubtitle == one.file) cancelImport() else attachCaption(found = one.file, preference = openChoice(one), label = about.firstOrNull() ?: "Imported") {
                        state.subtitles.linkOf(one)
                    }
                }
            }
            onlineTracks.forEachIndexed { n, (lang, url) ->
                val origin = origins[url] ?: session.stream.addonName.ifBlank { "Stream" }
                PanelRow("$origin · $lang · ${n + 1}", captionInput == url && pickedSubtitle == null) {
                    if (captionInput == url && pickedSubtitle == null) cancelImport() else attachCaption(url, label = lang, preference = onlineChoice(lang,url))
                }
            }
            captionError?.let { Text(it, Modifier.padding(horizontal = 12.dp, vertical = 6.dp), color = Color.White, fontSize = 13.sp) }
            PanelRow(if (fetching) "Searching…" else "Find subtitles") { findSubtitles() }
            PanelRow("Upload subtitles") { picker.launch(arrayOf("*/*")) }
            if (choices.enabled) PanelRow("Reset for this series") {
                cancelImport()
                choices.reset()
                external = null
                engine.subtitleTiming.reset()
                subtitleShift = 0
                subtitleDrift = 0.0
                syncPoints = null to null
                exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
                    .clearOverridesOfType(C.TRACK_TYPE_AUDIO).clearOverridesOfType(C.TRACK_TYPE_TEXT)
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT,false).build()
                state.toastMessage = "Series preferences reset"
            }
        }
        AnimatedVisibility(visible=showControls && !isLocked && (errorMsg == null || panel.isNotEmpty()),enter=fadeIn(),exit=fadeOut(),modifier=Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().background(if (starting && panel.isEmpty()) Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent)) else PlayerShade)
                .padding(horizontal=18.dp)) {
                // The start screen shows the name itself.
                if (channel != null) Row(Modifier.fillMaxWidth().align(Alignment.TopCenter).padding(top = 12.dp), Arrangement.spacedBy(PovaSpace.small), Alignment.CenterVertically) {
                    PlayerRound(PlayerButton("Back", Icons.AutoMirrored.Rounded.ArrowBack) { state.activePlayer = null }, below = true, bare = true)
                    if (!starting) ChannelHead(state.live, channel, Modifier.weight(1f))
                } else PlayerTop(
                    if (starting) "" else session.item.title,
                    if (starting) "" else if (series) currentEp?.let { "S${it.season} · E${it.episode}" } ?: session.episodeLabel else session.item.year,
                    Modifier.align(Alignment.TopCenter).padding(top = 12.dp),
                    onFacts = { go("Episodes") }.takeIf { series && !starting },
                    onBack = { state.activePlayer = null },
                )
                if (errorMsg == null && !isBuffering) PlayerCentre(isPlaying, Modifier.align(Alignment.Center), channels = channel != null, steps = channel != null || !onAir, onStep = { step ->
                    if (channel != null) { state.tap(); state.live.step(channel, if (step < 0) -1 else 1); return@PlayerCentre }
                    exoPlayer.seekTo((exoPlayer.currentPosition + step).coerceIn(0, durationMs.coerceAtLeast(0)))
                    state.tap()
                    interactionTick++
                }) { togglePlay() }
                if (!starting) Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp)) {
                    if (channel != null) ChannelNow(state.live, channel, Modifier.padding(horizontal = 9.dp))
                    else if (onAir) Box(Modifier.padding(horizontal = 9.dp, vertical = 8.dp)) { LiveBadge() }
                    else PlayerTimeBar(
                        currentPosMs, durationMs, bufferedMs, intro?.let { it.startMs..it.endMs }, { seekPictures.at(it) },
                        onStep = ::jump, onPlay = ::togglePlay, onTouch = { interactionTick++ }, modifier = Modifier.padding(horizontal = 9.dp),
                    ) {
                        exoPlayer.seekTo(it)
                        currentPosMs = it
                        interactionTick++
                    }
                    fun toggle(name: String) { val open = panel == name; panel = ""; go(if (open) "" else name) }
                    PlayerFoot(
                        PlayerButton(if (isMuted) "Sound on" else "Mute", if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp) { isMuted = !isMuted; exoPlayer.volume = if (isMuted) 0f else 1f; interactionTick++ },
                        listOfNotNull(
                            channel?.let { PlayerButton("Channels", Icons.AutoMirrored.Rounded.List, panel == "Channels") { toggle("Channels") } },
                            following?.let { next -> PlayerButton("Next episode", Icons.Rounded.SkipNext) { state.openStreamPicker(session.item, next.id, next.label, true); toggle("Sources") } },
                            PlayerButton("Audio & subtitles", Icons.Outlined.Subtitles, panel == "Audio & subtitles") { toggle("Audio & subtitles") },
                            PlayerButton("Settings", Icons.Outlined.Settings, panel == "Settings") { toggle("Settings") },
                        ),
                        buildList {
                            if (channel != null) {
                                val saved = state.live.isFavourite(channel)
                                add(PlayerButton("Favourite", if (saved) Icons.Rounded.Star else Icons.Rounded.StarBorder, tint = RatingGold.takeIf { saved }) { state.live.toggleFavourite(channel); interactionTick++ })
                            }
                            add(PlayerButton("Lock", Icons.Outlined.LockOpen) { panel = ""; isLocked = true; showControls = false })
                            if (context.packageManager.hasSystemFeature("android.software.picture_in_picture")) add(PlayerButton("Picture in picture", Icons.Outlined.PictureInPictureAlt) {
                                panel = ""; showControls = false
                                runCatching { val hint = android.graphics.Rect()
                                    val surface = playerViewRef?.videoSurfaceView ?: playerViewRef
                                    val params = android.app.PictureInPictureParams.Builder()
                                    if (surface?.getGlobalVisibleRect(hint) == true && !hint.isEmpty) {
                                        params.setSourceRectHint(hint)
                                        if (hint.width().toFloat() / hint.height() in 0.42f..2.38f)
                                            params.setAspectRatio(android.util.Rational(hint.width(), hint.height()))
                                    }
                                    activity?.enterPictureInPictureMode(params.build()) }
                            })
                            if (session.stream.url?.startsWith("http") == true) add(PlayerButton("Cast to TV", Icons.Rounded.Cast) { toggle("Cast to TV") })
                            add(PlayerButton(resizeModes[resizeModeIdx].second, listOf(Icons.Rounded.Fullscreen, Icons.Rounded.FitScreen, Icons.Rounded.FullscreenExit)[resizeModeIdx]) { fitPicture((resizeModeIdx + 1) % 3) })
                        },
                    )
                }
            }
        }
        if (panel.isNotEmpty()) lastPanel[0] = panel
        AnimatedVisibility(showControls && !isLocked && panel.isNotEmpty(), Modifier.align(Alignment.CenterEnd).fillMaxWidth(0.47f).fillMaxHeight().padding(top = 10.dp, bottom = 10.dp, end = 10.dp), fadeIn(), fadeOut()) {
            // While it fades away it still shows what it showed.
            val page = panel.ifEmpty { lastPanel[0] }
            PlayerPanel(
                if (page == "Language") openLanguage else if (page == "Sources") "Source" else page, Modifier.focusGroup(),
                onBack = { goBack() }.takeIf { trail.isNotEmpty() }, onClose = { go("") }, scrolls = page != "Sources" && page != "Episodes" && page != "Channels",
                action = PlayerButton("Refresh", Icons.Rounded.Refresh) { state.retrySources(true); interactionTick++ }.takeIf { page == "Sources" },
                foot = if (page != "Audio & subtitles") null else ({
                    Row(Modifier.pictureCard(RoundedCornerShape(20.dp))) {
                        PanelLink("Style", modifier = Modifier.weight(1f)) { go("Subtitle style") }
                        PanelLink("Timing", modifier = Modifier.weight(1f)) { go("Subtitle timing") }
                    }
                }),
            ) {
                when (page) {
                    "Audio & subtitles" -> { PanelHead("Audio"); PanelCard { AudioList() }; PanelHead("Subtitles"); PanelCard { SubtitleList() } }
                    "Channels" -> channel?.let { ChannelList(state.live, it) }
                    "Audio" -> PanelCard { AudioList() }
                    "Subtitles" -> PanelCard { SubtitleList() }
                    "Language" -> PanelCard { subtitleTracks.filter { language(it.first) == openLanguage }.forEach { (label, g, i) -> PanelRow(label.substringAfter(" · "), selectedSub == (g to i)) { read(g, i) } } }
                    "File encoding" -> PanelCard {
                        encodings.forEachIndexed { i, name ->
                            PanelRow(name, i == encoding) {
                                encoding = i
                                external?.let { attachCaption(it.input, it.fileId, it.label, automatic = true) }
                                goBack()
                            }
                        }
                    }
                    "Subtitle timing" -> {
                        // With a drift it is another one a little later.
                        PanelTiming(if (subtitleDrift == 0.0) subtitleShift else engine.subtitleTiming.at(currentPosMs), onShift = { shiftSubtitles(it) })
                        Spacer(Modifier.height(10.dp))
                        SyncPoints(syncPoints.first, syncPoints.second) { setSyncPoint(it) }
                    }
                    "Subtitle style" -> PanelCard {
                        AndroidView(factory = { ctx -> androidx.media3.ui.SubtitleView(ctx).also {
                            preview = it
                            it.setCues(listOf(androidx.media3.common.text.Cue.Builder().setText("A quiet night by the sea.").build()))
                        } }, modifier = Modifier.fillMaxWidth().height(86.dp).background(Color.DarkGray))
                        DisposableEffect(Unit) { onDispose { preview = null } }
                        PanelLink("File encoding", Icons.Outlined.Subtitles, encodings[encoding]) { go("File encoding") }
                        PanelChoice("Font", listOfNotNull("Default", "Serif", "Mono", importedFont?.let { "Imported" }), captionFont) { captionFont = it }
                        PanelSlider("Text size", listOf("75%", "100%", "125%", "150%")[state.subtitleSizeLevel.coerceIn(0, 3)], state.subtitleSizeLevel.toFloat(), 0f..3f, 2) { state.subtitleSizeLevel = Math.round(it); state.persistPrefs() }
                        PanelSlider("Position", if (captionBottom == 8) "Default" else "$captionBottom%", captionBottom.toFloat(), 8f..32f, 2) { captionBottom = Math.round(it) }
                        PanelColours("Colour", listOf("White" to Color.White, "Yellow" to Color(0xFFFFE45C), "Cyan" to Color(0xFF5CE1F2)), captionColor) { captionColor = it }
                        PanelSwitch("Bold", captionBold) { captionBold = it }
                        PanelChoice("Background", listOf("Off", "Box", "Solid"), state.subtitleBgMode.coerceIn(0, 2)) { state.subtitleBgMode = it; state.persistPrefs() }
                        PanelChoice("Edge", listOf("Outline", "Shadow", "None"), state.subtitleEdgeMode.coerceIn(0, 2)) { state.subtitleEdgeMode = it; state.persistPrefs() }
                    }
                    "Settings" -> {
                        val height = exoPlayer.videoFormat?.height ?: 0
                        Column(Modifier.padding(bottom = 10.dp), Arrangement.spacedBy(8.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                PanelTile("Quality", if (videoTracks.size > 1 && pickedHeight == null) "Auto" else if (height > 0) "${height}p" else "Auto", Icons.Rounded.HighQuality, Modifier.weight(1f), videoTracks.size > 1) { go("Quality") }
                                if (channel == null) PanelTile("Source", session.stream.addonName, Icons.Outlined.Dns, Modifier.weight(1f)) {
                                    if (state.streamTargetVideoId != session.videoId) state.openStreamPicker(session.item, session.videoId, session.episodeLabel, true)
                                    go("Sources")
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                val reads = external?.label ?: subtitleTracks.firstOrNull { selectedSub == (it.second to it.third) }?.let { language(it.first) } ?: "Off"
                                val hears = audioTracks.firstOrNull { selectedAudio == (it.second to it.third) }?.let { language(it.first) } ?: "Original"
                                PanelTile("Subtitles", reads, Icons.Outlined.Subtitles, Modifier.weight(1f)) { go("Subtitles") }
                                PanelTile("Audio", hears, Icons.Rounded.MusicNote, Modifier.weight(1f), audioTracks.size > 1) { go("Audio") }
                            }
                        }
                        PanelCard {
                        if (series) PanelLink("Episodes", Icons.Outlined.VideoLibrary, currentEp?.let { "S${it.season} · E${it.episode}" }) { go("Episodes") }
                        if (!onAir) PanelLink("Speed", Icons.Rounded.Speed, speeds[speedIdx].let { if (it == 1f) "Normal" else it.toString().removeSuffix(".0") + "×" }) { go("Speed") }
                        PanelLink("Sleep timer", Icons.Outlined.Bedtime, if (stopAtEnd.value) endLabel ?: "Off" else if (sleepMinutes == 0) "Off" else "$sleepMinutes min") { go("Sleep timer") }
                        PanelLink("Subtitle style", Icons.Rounded.FormatSize) { go("Subtitle style") }
                        PanelLink("More options", Icons.Rounded.MoreHoriz) { go("More options") }
                        }
                    }
                    "Quality" -> {
                        fun pick(track: Triple<Int, Tracks.Group, Int>?) {
                            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon().clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                                .apply { track?.let { setOverrideForType(TrackSelectionOverride(it.second.mediaTrackGroup, it.third)) } }.build()
                            pickedHeight = track?.first
                        }
                        PanelCard {
                        PanelRow("Auto", pickedHeight == null) { pick(null) }
                        videoTracks.forEach { PanelRow("${it.first}p", pickedHeight == it.first) { pick(it) } }
                        }
                    }
                    "Speed" -> PanelCard { speeds.sorted().forEach { rate -> PanelRow(if (rate == 1f) "Normal" else rate.toString().removeSuffix(".0") + "×", speeds[speedIdx] == rate) { speedIdx = speeds.indexOf(rate); choices.speed(speedIdx); exoPlayer.setPlaybackSpeed(rate) } }
                        if (choices.enabled) PanelRow("Use default speed", choices.speed == null) {
                            choices.speed(null)
                            speedIdx = state.defaultSpeedIdx.coerceIn(0, speeds.lastIndex)
                            exoPlayer.setPlaybackSpeed(speeds[speedIdx])
                        }
                    }
                    "Sleep timer" -> PanelCard {
                        listOf(0, 15, 30, 60).forEach { m ->
                            PanelRow(if (m == 0) "Off" else "$m min", !stopAtEnd.value && m == sleepMinutes) {
                                stopAtEnd.value = false
                                sleepMinutes = m
                            }
                        }
                        if (endLabel != null && !ended) PanelRow(endLabel,stopAtEnd.value) {
                            sleepMinutes = 0
                            stopAtEnd.value = true
                            state.stopAutoPick()
                        }
                    }
                    "Cast to TV" -> PanelCard {
                        CastDevices(cast, session.stream.headers.isNotEmpty(), remember { MediaRouter.getInstance(context) })
                        PanelRow("Mirror the whole screen instead") {
                            runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_CAST_SETTINGS)) }.onFailure { state.toastMessage = "Cast settings unavailable" }
                        }
                    }
                    "More options" -> PanelCard {
                        val sounds = listOf("Original", "Dialogue", "Cinema")
                        PanelChoice("Sound", sounds, sounds.indexOf(soundMode)) { soundMode = sounds[it] }
                        PanelSlider("Brightness", "${(brightness * 100).toInt()}%", brightness, .05f..1f) { brightness = it; activity?.window?.let { w -> w.attributes = w.attributes.apply { screenBrightness = brightness } } }
                        PanelChoice("Picture size", resizeModes.map { it.second }, resizeModeIdx) { fitPicture(it) }
                        if (choices.enabled) PanelRow("Use default picture size", choices.picture == null) { fitPicture(null) }
                        PanelLink("Stream information", Icons.Outlined.Info) { go("Stream information") }
                        if (session.stream.url?.startsWith("http") == true) PanelLink("Open in another player", Icons.AutoMirrored.Outlined.OpenInNew) {
                            if (needsHeaderWarning(session.stream.headers)) go("External player") else launchExternal()
                        }
                    }
                    "External player" -> PanelCard {
                        NameText("This stream needs extra information that another player may not receive. Playback could fail.",
                            Modifier.padding(14.dp),color=Color.White,fontSize=14.sp)
                        PanelRow("Stay in Pova") { goBack() }
                        PanelRow("Open anyway") { goBack(); launchExternal() }
                    }
                    "Stream information" -> StreamInformation(exoPlayer, session.stream)
                    "Sources" -> {
                        if (state.streamTargetLabel.isNotBlank()) Text(state.streamTargetLabel, Modifier.padding(start = 8.dp), color = Color.LightGray, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        SourceList(state, orbit, true, Modifier.weight(1f)) { source ->
                        if (source != session.stream || state.streamTargetVideoId != session.videoId) {
                            state.playSource(source, if (state.streamTargetVideoId == session.videoId) exoPlayer.currentPosition else 0L)
                        } else if (state.playback.failedSources[source.url] != null) engine.retry()
                        panel = ""
                    }
                    }
                    "Episodes" -> if (episodes.isEmpty()) Text(if (state.isLoadingDetails) "Loading episodes…" else "Episode list unavailable", Modifier.padding(12.dp), color = Color.LightGray) else {
                        val seasons = episodes.map { it.season }.distinct()
                        var season by remember(episodes) { mutableIntStateOf(currentEp?.season ?: seasons.first()) }
                        if (seasons.size > 1) LazyRow(Modifier.padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) { items(seasons) { n -> OptPill("S$n", season == n) { season = n } } }
                        val shown = episodes.filter { it.season == season }
                        val list = androidx.compose.foundation.lazy.rememberLazyListState()
                        LaunchedEffect(season, session.videoId) { list.scrollToItem(shown.indexOfFirst { it.id == session.videoId }.coerceAtLeast(0)) }
                        LazyColumn(state = list) { items(shown) { ep ->
                            PlayerEpisode(ep, ep.id == session.videoId, session.item.backgroundUrl ?: session.item.posterUrl) {
                                state.openStreamPicker(session.item, ep.id, "S${ep.season} E${ep.episode} · ${ep.title}", true)
                                go("Sources")
                            }
                        } }
                    }
                }
            }
        }

        val advisory = remember(session.item, state.detailsMeta?.item, state.details.selectedDetails, state.details.extras.facts, channel != null) {
            val item = session.item
            val full = state.detailsMeta?.item?.takeIf { it.id == item.id && it.type == item.type }
            val facts = state.details.extras.facts.takeIf {
                state.details.selectedDetails?.let { it.id == item.id && it.type == item.type } == true
            }
            advisoryLines(item.certification.ifBlank { full?.certification.orEmpty().ifBlank { facts?.age.orEmpty() } },
                facts?.advisories.orEmpty().ifEmpty { item.advisories.ifEmpty { full?.advisories.orEmpty() } }, item.isLive || channel != null)
        }
        val firstStart = remember { isStart }
        var remaining by remember { mutableLongStateOf(5_000L) }
        val visibleAdvisory = firstStart && renderedFrame && advisory.isNotEmpty() && !showControls &&
            errorMsg == null && !cast.isCasting && panel.isEmpty() && remaining > 0
        LaunchedEffect(visibleAdvisory) {
            if (!visibleAdvisory) return@LaunchedEffect
            val start = android.os.SystemClock.elapsedRealtime()
            try { delay(remaining); remaining = 0L }
            finally { remaining = (remaining - (android.os.SystemClock.elapsedRealtime() - start)).coerceAtLeast(0L) }
        }
        if (!showControls) AnimatedVisibility(visibleAdvisory,
            modifier = Modifier.align(Alignment.TopStart).windowInsetsPadding(WindowInsets.safeDrawing).padding(start = 24.dp, top = 24.dp),
            enter = fadeIn(), exit = fadeOut()) {
            ContentAdvisory(advisory)
        }
        if (channelTurn != 0 && channel != null) remember(channel, channelTurn) { state.live.beside(channel, channelTurn) }?.let { ChannelTurn(it, channelTurn, Modifier.align(Alignment.Center)) }
        seekPreview?.let { SeekPreview(seekLabel(seekStart, it), Modifier.align(Alignment.Center)) }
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
            state.autoPlayNext && !stopAtEnd.value && !nextCancelled && !isLocked && panel.isEmpty() && errorMsg == null && !cast.isCasting &&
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

internal fun endTimerLabel(type: String, live: Boolean, remote: Boolean): String? = when {
    live || remote -> null
    type.lowercase() in setOf("series","anime","show") -> "End of episode"
    else -> "End of movie"
}

internal fun needsHeaderWarning(headers: Map<String,String>) = headers.isNotEmpty()

internal class SeekTaps {
    private var time = 0L
    private var total = 0L
    fun add(delta: Long, now: Long): Long {
        if (now - time >= 700 || (delta < 0) != (total < 0)) total = 0
        time = now
        total += delta
        return kotlin.math.abs(total) / 1000
    }
}
