package com.globalsdr.ui.receiver

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpectrumSignedDbTest {
    @Test
    fun zeroDbIsAtTopAndMinus120AtBottom() {
        val h = 96f
        assertEquals(0f, spectrumDbY(0f, h), 1e-3f)
        assertEquals(h, spectrumDbY(-120f, h), 1e-3f)
        assertEquals(h / 2f, spectrumDbY(-60f, h), 1e-3f)
    }

    @Test
    fun signedValuesAreNotAbsoluted() {
        val h = 100f
        // -90 dB is below mid-scale; +60 dB clamps to the top.
        assertTrue(spectrumDbY(-90f, h) > h / 2f)
        assertEquals(0f, spectrumDbY(60f, h), 1e-3f)
    }

    @Test
    fun ticksAreDescendingWithinRange() {
        assertEquals(0f, SPECTRUM_DB_TICKS.first(), 1e-3f)
        assertEquals(-120f, SPECTRUM_DB_TICKS.last(), 1e-3f)
        for (i in 1 until SPECTRUM_DB_TICKS.size) {
            assertTrue(SPECTRUM_DB_TICKS[i] < SPECTRUM_DB_TICKS[i - 1])
        }
    }
}