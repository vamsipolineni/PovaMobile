package com.pova.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.pova.ui.MainActivity
import com.pova.ui.components.GlassQuestion
import com.pova.ui.model.PovaAppState
import kotlinx.coroutines.launch

/** Closes pova and opens it anew. */
private fun startAgain(context: Context) {
    context.startActivity(Intent.makeRestartActivityTask(android.content.ComponentName(context, MainActivity::class.java)))
    Runtime.getRuntime().exit(0)
}

/** After TMDB was added or switched on. Whoever ignores it keeps TMDB; it then arrives as pages load. */
@Composable
internal fun RestartQuestion(state: PovaAppState, restart: (Context) -> Unit = ::startAgain) {
    if (!state.shell.asksRestart) return
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    GlassQuestion(
        "Restart pova?", "TMDB is on. Restart to load its pictures, ratings and details everywhere. If you ignore this, they appear little by little.", "Restart",
        onConfirm = {
            scope.launch {
                // The key was saved a moment ago, and must not be lost.
                state.storage.settle()
                restart(context)
            }
        },
        onDismiss = { state.shell.asksRestart = false }, risky = false, dismiss = "Ignore",
    )
}
