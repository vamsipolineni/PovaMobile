package com.pova.ui.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.pova.ui.data.InstalledAddon
import com.pova.ui.data.PovaStorage

/** What every feature shares: the message line, the connection, and the installed add-ons. */
class AppSession(storage: PovaStorage) {
    var toastMessage by mutableStateOf<String?>(null)
    var isOffline by mutableStateOf(false)
    /** Moments worth a light vibration. The activity performs it, if it is switched on. */
    val taps = kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    fun tap() { taps.tryEmit(Unit) }
    /** Which titles turned out to be shows or films. */
    val kinds = com.pova.ui.data.Kinds(storage)
    /** Logos and pictures of titles that were open before. */
    val knownArt = com.pova.ui.data.KnownArt(storage.cacheFolder)
    val installedAddons = mutableStateListOf<InstalledAddon>().apply { addAll(storage.loadAddons()) }
}
