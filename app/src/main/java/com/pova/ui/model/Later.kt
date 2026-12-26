package com.pova.ui.model

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.pova.ui.data.Work
import kotlinx.coroutines.withContext

/** Something that takes long to work out. It is done beside the drawing, and the last answer is kept for when the page comes back. */
class Later<T>(start: T) {
    var value by mutableStateOf(start)
        private set
    private var from: List<Any?>? = null

    @Composable
    fun of(vararg from: Any?, work: () -> T): T {
        LaunchedEffect(*from) { find(from.toList(), work) }
        return value
    }

    /** Works it out before the page that shows it is open. */
    suspend fun prepare(vararg from: Any?, work: () -> T) = find(from.toList(), work)

    private suspend fun find(now: List<Any?>, work: () -> T) {
        if (now == from) return
        value = withContext(Work.heavy) { work() }
        from = now
    }
}
