/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.receiver

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpectrumLevelAxisTest {
    @Test
    fun levelMapUsesFullZeroToOneHundredRange() {
        val h = 100f
        assertEquals(100f, levelFromDb(0f), 1e-3f)
        assertEquals(0f, levelFromDb(-120f), 1e-3f)
        assertEquals(50f, levelFromDb(-60f), 1e-3f)
        assertEquals(100f, levelFromRelative(MAX_REL_DB), 1e-3f)
        assertEquals(0f, levelFromRelative(0f), 1e-3f)
    }

    @Test
    fun levelYPutsHundredAtTopAndZeroAtBottom() {
        val h = 240f
        assertEquals(0f, levelY(100f, h), 1e-3f)
        assertEquals(h, levelY(0f, h), 1e-3f)
        assertEquals(h / 2f, levelY(50f, h), 1e-3f)
        assertTrue(levelY(60f, h) < levelY(40f, h))
    }

    @Test
    fun levelTicksRunFromZeroToHundredInStepsOfTen() {
        assertEquals(11, SPECTRUM_LEVEL_TICKS.size)
        assertEquals(0f, SPECTRUM_LEVEL_TICKS.first(), 1e-3f)
        assertEquals(100f, SPECTRUM_LEVEL_TICKS.last(), 1e-3f)
        SPECTRUM_LEVEL_TICKS.forEachIndexed { i, tick ->
            assertEquals(i * 10f, tick, 1e-3f)
        }
    }
}