package com.pova.ui.player

enum class FailureKind { NETWORK, LIVE_EDGE, DECODER, SOURCE }

sealed interface RecoveryStep {
    data class Retry(val delayMs: Long) : RecoveryStep
    data object JumpToLive : RecoveryStep
    data object UseSoftwareDecoder : RecoveryStep
    data object SwitchSource : RecoveryStep
    data object GiveUp : RecoveryStep
}

/** Decides what to try after a playback failure. One per source; [onProgress] resets it once video plays again. */
class RecoveryPolicy(private var switchesLeft: Int) {
    private var networkTries = 0
    private var liveJumps = 0
    private var softwareTried = false

    fun next(kind: FailureKind): RecoveryStep = when (kind) {
        FailureKind.NETWORK -> if (networkTries < DELAYS.size) RecoveryStep.Retry(DELAYS[networkTries++]) else switch()
        FailureKind.LIVE_EDGE -> if (liveJumps++ < 3) RecoveryStep.JumpToLive else switch()
        FailureKind.DECODER -> if (!softwareTried) { softwareTried = true; RecoveryStep.UseSoftwareDecoder } else switch()
        FailureKind.SOURCE -> switch()
    }

    fun onProgress() {
        networkTries = 0
        liveJumps = 0
    }

    private fun switch(): RecoveryStep =
        if (switchesLeft > 0) { switchesLeft--; RecoveryStep.SwitchSource } else RecoveryStep.GiveUp

    private companion object {
        val DELAYS = listOf(1_000L, 3_000L, 8_000L)
    }
}
