package com.pova.ui.components

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class ChristmasTest {
    @Test fun lastsFromTheFirstOfDecemberToTheSixthOfJanuary() {
        val days = generateSequence(LocalDate.of(2026, 7, 1)) { it.plusDays(1) }.takeWhile { it < LocalDate.of(2027, 7, 1) }.filter { Christmas.isHere(it) }.toList()
        assertEquals(LocalDate.of(2026, 12, 1), days.first())
        assertEquals(LocalDate.of(2027, 1, 6), days.last())
        assertEquals(37, days.size)
    }

    @Test fun needsBothTheDaysAndTheSwitch() {
        assertEquals(listOf(false, false, false, true), listOf(Christmas(), Christmas(isHere = true), Christmas(isWanted = true), Christmas(isHere = true, isWanted = true)).map { it.isOn })
    }
}
