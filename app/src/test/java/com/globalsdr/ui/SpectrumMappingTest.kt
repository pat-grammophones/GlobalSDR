package com.globalsdr.ui

import com.globalsdr.ui.receiver.SpectrumMapping
import org.junit.Assert.assertEquals
import org.junit.Test

class SpectrumMappingTest {

    @Test
    fun `center pixel maps to the center frequency`() {
        assertEquals(94_000_000L, SpectrumMapping.freqAt(94_000_000L, 2_400_000L, 1200, 600f))
    }

    @Test
    fun `left of center is a higher frequency`() {
        // 1200px wide, 2.4 MHz span -> 2000 Hz per px; 500px left of center = +1 MHz
        assertEquals(95_000_000L, SpectrumMapping.freqAt(94_000_000L, 2_400_000L, 1200, 100f))
    }

    @Test
    fun `right of center is a lower frequency`() {
        assertEquals(93_000_000L, SpectrumMapping.freqAt(94_000_000L, 2_400_000L, 1200, 1100f))
    }

    @Test
    fun `non-positive width falls back to 300px per span scaling`() {
        // 2.4 MHz / 300 px = 8000 Hz per px; with no measured width the center is x=0,
        // so x=150 is 150px right of center -> -1.2 MHz
        assertEquals(92_800_000L, SpectrumMapping.freqAt(94_000_000L, 2_400_000L, 0, 150f))
        assertEquals(8_000f, SpectrumMapping.hzPerPx(2_400_000L, 0), 0.01f)
    }
}