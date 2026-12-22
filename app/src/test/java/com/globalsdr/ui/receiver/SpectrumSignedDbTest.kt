package com.globalsdr.ui.receiver

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpectrumSignedDbTest {
    @Test
    fun zeroDbIsAtTopAndMinus20AtBottom() {
        val h = 96f
        assertEquals(0f, spectrumDbY(0f, h), 1e-3f)
        assertEquals(h, spectrumDbY(-20f, h), 1e-3f)
        assertEquals(h / 2f, spectrumDbY(-10f, h), 1e-3f)
    }

    @Test
    fun valuesBelowMinus20ClipBelowCanvas() {
        val h = 100f
        // -30 dB and below sit under the canvas; +60 dB clamps to the top.
        assertTrue(spectrumDbY(-30f, h) > h)
        assertTrue(spectrumDbY(-90f, h) > h)
        assertEquals(0f, spectrumDbY(60f, h), 1e-3f)
    }

    @Test
    fun ticksStayWithinTopTwentyDb() {
        assertEquals(0f, SPECTRUM_DB_TICKS.first(), 1e-3f)
        assertEquals(-20f, SPECTRUM_DB_TICKS.last(), 1e-3f)
        for (i in 1 until SPECTRUM_DB_TICKS.size) {
            assertTrue(SPECTRUM_DB_TICKS[i] < SPECTRUM_DB_TICKS[i - 1])
        }
    }
}