package com.pova.ui.model

import org.junit.Assert.*
import org.junit.Test

class GestureDefaultsTest {
    @Test fun choicesRoundTrip() { listOf(5,10,15,30).forEach { assertEquals(it, seekSeconds(it.toString())) } }
    @Test fun invalidFallsBack() { listOf("", "60", "-5", "x").forEach { assertEquals(10, seekSeconds(it)) } }
    @Test fun holdOnlyDuringLocalUnlockedVideo() {
        assertTrue(holdAllowed(true,false,false,false))
        assertFalse(holdAllowed(false,false,false,false))
        assertFalse(holdAllowed(true,true,false,false))
        assertFalse(holdAllowed(true,false,true,false))
        assertFalse(holdAllowed(true,false,false,true))
    }
}
