package com.globalsdr.ui.receiver

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpectrumScaleTest {
    @Test
    fun zeroAtBottomAndIncreasingUpwards() {
        val h = 96f
        assertEquals(h, spectrumY(0f, h), 1e-3f)
        assertEquals(0f, spectrumY(MAX_REL_DB, h), 1e-3f)
        assertTrue(spectrumY(10f, h) < spectrumY(0f, h))
        assertTrue(spectrumY(40f, h) < spectrumY(10f, h))
    }

    @Test
    fun relativeDbStartsAtZero() {
        assertEquals(0f, relativeDb(0), 1e-3f)
        assertTrue(relativeDb(255) > 40f)
        assertTrue(relativeDb(0) < relativeDb(128))
    }

    @Test
    fun ticksAreIncreasingAndWithinScale() {
        assertEquals(0f, SPECTRUM_TICKS.first(), 1e-3f)
        assertEquals(MAX_REL_DB, SPECTRUM_TICKS.last(), 1e-3f)
        for (i in 1 until SPECTRUM_TICKS.size) {
            assertTrue(SPECTRUM_TICKS[i] > SPECTRUM_TICKS[i - 1])
        }
        assertTrue(SPECTRUM_TICKS.all { it <= MAX_REL_DB })
    }

    @Test
    fun spectrumLineUsesBinCentres() {
        val w = 1000f
        val n = 512
        assertEquals(w * 0.5f / n, spectrumX(0, n, w), 1e-3f)
        assertEquals(w * (n - 0.5f) / n, spectrumX(n - 1, n, w), 1e-3f)
        assertTrue(spectrumX(0, n, w) < spectrumX(n / 2, n, w))
    }
}