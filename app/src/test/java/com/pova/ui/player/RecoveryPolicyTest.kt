package com.pova.ui.player

import androidx.media3.common.MimeTypes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecoveryPolicyTest {
    @Test fun networkTroubleRetriesThenSwitchesThenStops() {
        val policy = RecoveryPolicy(switchesLeft = 1)
        val steps = List(5) { policy.next(FailureKind.NETWORK) }
        assertEquals(
            listOf(
                RecoveryStep.Retry(1_000), RecoveryStep.Retry(3_000), RecoveryStep.Retry(8_000),
                RecoveryStep.SwitchSource, RecoveryStep.GiveUp,
            ),
            steps,
        )
    }

    @Test fun playingAgainRestoresTheRetries() {
        val policy = RecoveryPolicy(0)
        repeat(3) { policy.next(FailureKind.NETWORK) }
        policy.onProgress()
        assertEquals(RecoveryStep.Retry(1_000), policy.next(FailureKind.NETWORK))
    }

    @Test fun softwareDecodingIsTriedOnce() {
        val policy = RecoveryPolicy(0)
        assertEquals(RecoveryStep.UseSoftwareDecoder, policy.next(FailureKind.DECODER))
        policy.onProgress()
        assertEquals(RecoveryStep.GiveUp, policy.next(FailureKind.DECODER))
    }

    @Test fun containerComesFromThePathNotTheQuery() {
        assertEquals(MimeTypes.APPLICATION_MPD, streamMimeType("https://a.b/x.MPD?token=1.mp4"))
        assertEquals(MimeTypes.APPLICATION_M3U8, streamMimeType("https://a.b/live.m3u8"))
        assertNull(streamMimeType("https://a.b/play/123"))
    }
}
