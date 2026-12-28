package com.pova.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.SpeechRecognizer
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.pova.ui.components.GlassSheet
import com.pova.ui.components.SerifName
import com.pova.ui.components.Text
import com.pova.ui.components.accentFill
import com.pova.ui.components.pane
import com.pova.ui.theme.PovaSpace
import com.pova.ui.theme.PovaTextSize
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.pova.ui.components.Icon
import com.pova.ui.data.Lang
import com.pova.ui.theme.LocalPovaColors

/**
 * The speech window of the phone, for when pova may not use the microphone itself: it needs no permission.
 * It listens in the language of the phone, because titles are often said in another language than pova's.
 */
internal class Spoken(private val prompt: String) : ActivityResultContract<Unit, String?>() {
    override fun createIntent(context: Context, input: Unit): Intent = listening().putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)
    override fun parseResult(resultCode: Int, intent: Intent?): String? = heard(intent?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS))

    companion object {
        fun listening(): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)

        /** The best guess comes first. Some phones end a sentence with a full stop, which no title is found with. */
        fun heard(guesses: List<String>?): String? = guesses.orEmpty().firstOrNull { it.isNotBlank() }?.trim()?.trimEnd('.', '।', '?')?.trim()?.ifEmpty { null }

        fun isPossible(context: Context) = listening().resolveActivity(context.packageManager) != null
    }
}

/** What the voice sheet shows. */
internal class VoiceState {
    var words by mutableStateOf("")
    /** How loud somebody speaks, from 0 to 1. */
    var level by mutableFloatStateOf(0f)
    var problem by mutableStateOf<String?>(null)
}

/** Listens with the speech recognition of the phone, but without its window. Only from the main thread. */
internal class Ears(context: Context, private val state: VoiceState, private val onHeard: (String) -> Unit) : RecognitionListener {
    private val recognizer = SpeechRecognizer.createSpeechRecognizer(context).also { it.setRecognitionListener(this) }

    fun listen() {
        state.words = ""
        state.level = 0f
        state.problem = null
        recognizer.cancel()
        recognizer.startListening(Spoken.listening().putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true))
    }

    fun close() = recognizer.destroy()

    private fun words(results: Bundle?) = Spoken.heard(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION))
    override fun onPartialResults(partialResults: Bundle?) { words(partialResults)?.let { state.words = it } }
    override fun onResults(results: Bundle?) {
        state.level = 0f
        // Some phones send the last words only along the way.
        val heard = words(results) ?: Spoken.heard(listOf(state.words))
        if (heard == null) state.problem = NOTHING_HEARD else { state.words = heard; onHeard(heard) }
    }
    override fun onError(error: Int) {
        state.level = 0f
        state.problem = when (error) {
            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER -> "No connection to understand speech."
            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> NOTHING_HEARD
            else -> "The microphone did not work."
        }
    }
    override fun onRmsChanged(rmsdB: Float) { state.level = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f) }
    override fun onReadyForSpeech(params: Bundle?) = Unit
    override fun onBeginningOfSpeech() = Unit
    override fun onBufferReceived(buffer: ByteArray?) = Unit
    override fun onEndOfSpeech() { state.level = 0f }
    override fun onEvent(eventType: Int, params: Bundle?) = Unit

    companion object { const val NOTHING_HEARD = "Nothing was heard." }
}

/** The microphone in the search field. Phones without speech recognition do not get one. */
@Composable
internal fun SpeakButton(onFailed: () -> Unit, onHeard: (String) -> Unit) {
    val context = LocalContext.current
    val ownWindow = remember { SpeechRecognizer.isRecognitionAvailable(context) }
    val phoneWindow = remember { Spoken.isPossible(context) }
    if (!ownWindow && !phoneWindow) return
    var isListening by remember { mutableStateOf(false) }
    val prompt = Lang.t("Say the name of a film or series")
    val phone = rememberLauncherForActivityResult(remember(prompt) { Spoken(prompt) }) { words -> words?.let(onHeard) }
    // The window of the phone needs no permission, so without one there is still a way to speak.
    fun askPhone() {
        if (!phoneWindow) return onFailed()
        try { phone.launch(Unit) } catch (_: ActivityNotFoundException) { onFailed() } catch (_: SecurityException) { onFailed() }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed -> if (allowed) isListening = true else askPhone() }
    Box(
        Modifier.size(48.dp).clip(CircleShape).clickable {
            when {
                !ownWindow -> askPhone()
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED -> isListening = true
                else -> permission.launch(Manifest.permission.RECORD_AUDIO)
            }
        },
        Alignment.Center,
    ) { Icon(Icons.Rounded.Mic, "Search by voice", tint = LocalPovaColors.current.accent, modifier = Modifier.size(22.dp)) }
    if (isListening) {
        val state = remember { VoiceState() }
        val heard by rememberUpdatedState(onHeard)
        val ears = remember { Ears(context, state) { isListening = false; heard(it) } }
        DisposableEffect(ears) { ears.listen(); onDispose { ears.close() } }
        // Nothing listens while pova is not on the screen.
        LifecycleEventEffect(Lifecycle.Event.ON_STOP) { isListening = false }
        VoiceSheet(state, onAgain = ears::listen) { isListening = false }
    }
}

/** pova's own listening sheet: rings that follow the voice, and the words as they are understood. */
@Composable
internal fun VoiceSheet(state: VoiceState, onAgain: () -> Unit, onDismiss: () -> Unit) = GlassSheet(onDismiss, "Search by voice") {
    val c = LocalPovaColors.current
    val problem = state.problem
    val level by animateFloatAsState(if (problem == null) state.level else 0f, tween(120), label = "voice")
    Column(
        Modifier.fillMaxWidth().padding(start = PovaSpace.page, end = PovaSpace.page, top = PovaSpace.small, bottom = 28.dp),
        Arrangement.spacedBy(PovaSpace.medium), Alignment.CenterHorizontally,
    ) {
        Text(if (problem == null) "Listening…" else problem, color = if (problem == null) c.accent else Color.White, fontSize = PovaTextSize.strong, fontWeight = FontWeight.Bold)
        Box(Modifier.heightIn(min = 76.dp).fillMaxWidth(), Alignment.Center) {
            if (state.words.isNotEmpty()) SerifName(state.words, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, size = 30.sp, lines = 2, align = TextAlign.Center)
            else Text(
                if (problem == null) "Say the name of a film or series" else "Tap the microphone to try again", color = Color.White.copy(alpha = 0.62f),
                fontSize = PovaTextSize.large, textAlign = TextAlign.Center,
            )
        }
        Box(
            Modifier.size(176.dp).drawBehind {
                if (problem != null) return@drawBehind
                val least = 44.dp.toPx()
                val room = size.minDimension / 2 - least
                for (ring in 3 downTo 1) drawCircle(c.accent.copy(alpha = 0.26f - ring * 0.06f), least + room * (ring / 3f) * (0.35f + 0.65f * level))
            },
            Alignment.Center,
        ) {
            Box(
                Modifier.size(88.dp).clip(CircleShape).then(if (problem == null) Modifier.accentFill() else Modifier.pane(CircleShape)).clickable(enabled = problem != null, onClick = onAgain),
                Alignment.Center,
            ) { Icon(Icons.Rounded.Mic, if (problem == null) null else "Try again", tint = if (problem == null) c.onAccent else c.accent, modifier = Modifier.size(38.dp)) }
        }
        Box(Modifier.clip(CircleShape).pane(CircleShape).clickable(onClick = onDismiss).padding(horizontal = 30.dp, vertical = PovaSpace.medium), Alignment.Center) {
            Text("Cancel", color = Color.White, fontSize = PovaTextSize.strong, fontWeight = FontWeight.Bold)
        }
    }
}
