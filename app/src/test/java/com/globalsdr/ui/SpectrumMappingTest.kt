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
    fun leftOfCenterIsALowerFrequency() {
        // 1200px wide, 2.4 MHz span -> 2000 Hz per px; 500px left of center = -1 MHz
        assertEquals(93_000_000L, SpectrumMapping.freqAt(94_000_000L, 2_400_000L, 1200, 100f))
    }

    @Test
    fun rightOfCenterIsAHigherFrequency() {
        assertEquals(95_000_000L, SpectrumMapping.freqAt(94_000_000L, 2_400_000L, 1200, 1100f))
    }

    @Test
    fun leftEdgeIsLowestAndRightEdgeIsHighest() {
        assertEquals(92_800_000L, SpectrumMapping.freqAt(94_000_000L, 2_400_000L, 1200, 0f))
        assertEquals(95_200_000L, SpectrumMapping.freqAt(94_000_000L, 2_400_000L, 1200, 1200f))
    }

    @Test
    fun nonPositiveWidthFallsBackToAConsistent300pxSpan() {
        // With no measured width the fallback is 300px; its centre is x=150.
        assertEquals(94_000_000L, SpectrumMapping.freqAt(94_000_000L, 2_400_000L, 0, 150f))
        assertEquals(92_800_000L, SpectrumMapping.freqAt(94_000_000L, 2_400_000L, 0, 0f))
        assertEquals(95_200_000L, SpectrumMapping.freqAt(94_000_000L, 2_400_000L, 0, 300f))
        assertEquals(8_000f, SpectrumMapping.hzPerPx(2_400_000L, 0), 0.01f)
    }
}