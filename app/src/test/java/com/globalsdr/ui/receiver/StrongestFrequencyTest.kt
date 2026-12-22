package com.globalsdr.ui.receiver

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StrongestFrequencyTest {
    @Test
    fun `null or empty row has no strongest frequency`() {
        assertNull(strongestFrequencyIn(null, 94_000_000L, 2_400_000L))
        assertNull(strongestFrequencyIn(ByteArray(0), 94_000_000L, 2_400_000L))
    }

    @Test
    fun `silent row has no strongest frequency`() {
        assertNull(strongestFrequencyIn(ByteArray(64), 94_000_000L, 2_400_000L))
    }

    @Test
    fun `strongest peak maps to its frequency`() {
        val row = ByteArray(5) { if (it == 3) 200.toByte() else 10.toByte() }
        // Index 3 of 5 -> fraction 3/4 -> centre + span/4.
        assertEquals(94_600_000L, strongestFrequencyIn(row, 94_000_000L, 2_400_000L))
    }

    @Test
    fun `unsigned peak above 127 wins over signed bins`() {
        val row = ByteArray(5) { if (it == 0) 255.toByte() else if (it == 4) 200.toByte() else 10.toByte() }
        // 255 is unsigned 255, so index 0 is strongest (centre - span/2).
        assertEquals(92_800_000L, strongestFrequencyIn(row, 94_000_000L, 2_400_000L))
    }
}