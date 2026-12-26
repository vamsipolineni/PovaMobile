package com.pova.ui.screens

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
 * Speaking instead of typing. The phone's own speech window listens and hands back the words,
 * so pova never hears anything and needs no permission for the microphone.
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

/** The microphone in the search field. Phones without speech recognition do not get one. */
@Composable
internal fun SpeakButton(onFailed: () -> Unit, onHeard: (String) -> Unit) {
    val context = LocalContext.current
    if (!remember { Spoken.isPossible(context) }) return
    val prompt = Lang.t("Say the name of a film or series")
    val listen = rememberLauncherForActivityResult(remember(prompt) { Spoken(prompt) }) { words -> words?.let(onHeard) }
    Box(
        Modifier.size(48.dp).clip(CircleShape).clickable {
            try { listen.launch(Unit) } catch (_: ActivityNotFoundException) { onFailed() } catch (_: SecurityException) { onFailed() }
        },
        Alignment.Center,
    ) { Icon(Icons.Rounded.Mic, "Search by voice", tint = LocalPovaColors.current.accent, modifier = Modifier.size(22.dp)) }
}
