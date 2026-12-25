package com.pova.ui.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionOrderTest {
    @Test fun numericPreReleasePartsCompareAsNumbers() {
        assertTrue(VersionOrder.isNewer("v1.2.0-beta.10", "1.2.0-beta.2"))
        assertFalse(VersionOrder.isNewer("v1.2.0-beta.2", "1.2.0-beta.10"))
    }

    @Test fun stableOutranksItsBetas() {
        assertTrue(VersionOrder.isNewer("v1.2.0", "1.2.0-beta.3"))
        assertFalse(VersionOrder.isNewer("v1.2.0-beta.3", "1.2.0"))
    }

    @Test fun sameOrOlderIsNotNewer() {
        assertFalse(VersionOrder.isNewer("v1.2.0", "1.2.0"))
        assertFalse(VersionOrder.isNewer("v0.3.0", "1.2.0-beta.3"))
        assertFalse(VersionOrder.isNewer("v1.2", "1.2.0"))
        assertTrue(VersionOrder.isNewer("v1.10.0", "1.9.9"))
    }

    @Test fun eachAppTakesItsOwnFile() {
        val release = listOf("pova-android-1.4.0.apk", "pova-tv-1.4.0.apk", "notes.txt")
        assertEquals(listOf("pova-android-1.4.0.apk"), release.filter { AppUpdater.isForThisApp(it, isTv = false) })
        assertEquals(listOf("pova-tv-1.4.0.apk"), release.filter { AppUpdater.isForThisApp(it, isTv = true) })
        assertTrue("files of older releases", AppUpdater.isForThisApp("pova-v1.3.0.apk", isTv = false))
    }
}
