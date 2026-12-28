package com.pova.ui.components

import androidx.lifecycle.Lifecycle
import kotlinx.coroutines.flow.first

/** Waits while the app is not on the screen, so that nothing is asked or drawn for nobody. Picture-in-picture counts as seen. */
internal suspend fun Lifecycle.untilSeen() {
    currentStateFlow.first { it.isAtLeast(Lifecycle.State.STARTED) }
}
