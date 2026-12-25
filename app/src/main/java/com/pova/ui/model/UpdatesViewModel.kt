package com.pova.ui.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.pova.ui.data.AppUpdater
import com.pova.ui.data.ReleaseInfo

/** Checks GitHub Releases for a newer pova. */
class UpdatesViewModel(settings: SettingsViewModel, session: AppSession) : ViewModel() {
    private var toastMessage by session::toastMessage
    private val isOffline by session::isOffline
    private val betaAccessEnabled by settings::betaAccessEnabled
    var availableUpdate by mutableStateOf<ReleaseInfo?>(null)
    var isCheckingUpdate by mutableStateOf(false)
    var isDownloadingUpdate by mutableStateOf(false)
    var updateProgress by mutableStateOf(0f)

    suspend fun checkForUpdates(currentVersion: String, manual: Boolean) {
        if (isCheckingUpdate) return
        if (isOffline) {
            if (manual) toastMessage = "You're offline"
            return
        }
        isCheckingUpdate = true
        try {
            val found = AppUpdater.checkLatestRelease(currentVersion, includeBeta = betaAccessEnabled)
            availableUpdate = found
            if (manual && found == null) {
                toastMessage = if (betaAccessEnabled) {
                    "No newer stable or beta release (v$currentVersion)"
                } else {
                    "You're on the latest version (v$currentVersion)"
                }
            }
        } catch (_: Exception) {
            if (manual) toastMessage = "Could not check for updates"
        } finally {
            isCheckingUpdate = false
        }
    }
}
