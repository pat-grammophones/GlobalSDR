package com.globalsdr.ui.receiver

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpectrumTraceTest {
    @Test
    fun traceIsShiftedDownByTheOffset() {
        val h = 96f
        assertEquals(
            spectrumDbY(-60f, h) + SPECTRUM_TRACE_OFFSET_PX,
            spectrumTraceDbY(-60f, h),
            1e-3f,
        )
        assertEquals(
            spectrumY(20f, h) + SPECTRUM_TRACE_OFFSET_PX,
            spectrumTraceY(20f, h),
            1e-3f,
        )
    }

    @Test
    fun labelYIsNotMultipliedByHeightAgain() {
        val h = 100f
        // Old bug: heightPx * spectrumDbY(db, heightPx) gave 100 * 50 = 5000.
        assertEquals(50f, spectrumLabelY(-60f, h, signed = true), 1e-3f)
        assertEquals(spectrumDbY(-60f, h), spectrumLabelY(-60f, h, signed = true), 1e-3f)
        assertEquals(spectrumY(0f, h), spectrumLabelY(0f, h, signed = false), 1e-3f)
        assertTrue(spectrumLabelY(-60f, h, signed = true) in 0f..h)
    }
}