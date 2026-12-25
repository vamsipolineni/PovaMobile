package com.pova.ui.components

import com.pova.ui.theme.Effects
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LightEffectsTest {
    @Test fun `phones with little memory count as weak`() {
        assertTrue(isWeakPhone(lowRam = true, totalMemory = 8_000_000_000))
        assertTrue(isWeakPhone(lowRam = false, totalMemory = 2_900_000_000))
        assertFalse(isWeakPhone(lowRam = false, totalMemory = 3_800_000_000))
    }

    @Test fun `automatic follows the phone and the battery saver, the choices do not`() {
        assertFalse(wantsLightEffects(Effects.AUTOMATIC, weakPhone = false, savingBattery = false))
        assertTrue(wantsLightEffects(Effects.AUTOMATIC, weakPhone = true, savingBattery = false))
        assertTrue(wantsLightEffects(Effects.AUTOMATIC, weakPhone = false, savingBattery = true))
        assertFalse(wantsLightEffects(Effects.FULL, weakPhone = true, savingBattery = true))
        assertTrue(wantsLightEffects(Effects.LIGHT, weakPhone = false, savingBattery = false))
    }

    @Test fun `lengths read as hours and minutes`() {
        assertEquals(listOf("1h 52m", "2h", "45m", "", "1h 5min"), listOf("112 min", "120", "45m", "N/A", "1h 5min").map(::lengthLabel))
    }
}
