/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.receiver

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkerDragTest {
    @Test
    fun markerRoundTrips() {
        val center = 94_000_000L
        val span = 2_400_000L
        val width = 1200
        val freqs = listOf(
            center - span / 2,
            center - 1_234_567L,
            center,
            center + 999_999L,
            center + span / 2,
        )
        for (f in freqs) {
            val x = markerFreqToX(f, center, span, width)
            assertEquals(f.toDouble(), markerFreqAt(x, center, span, width).toDouble(), 1.0)
        }
    }

    @Test
    fun markerEdgesMapToEdges() {
        val center = 94_000_000L
        val span = 2_400_000L
        val width = 1200
        assertEquals(0.0, markerFreqToX(center - span / 2, center, span, width), 0.01)
        assertEquals(width.toDouble(), markerFreqToX(center + span / 2, center, span, width), 0.01)
        assertEquals((center - span / 2).toDouble(), markerFreqAt(0.0, center, span, width).toDouble(), 1.0)
        assertEquals((center + span / 2).toDouble(), markerFreqAt(width.toDouble(), center, span, width).toDouble(), 1.0)
    }

    @Test
    fun backgroundDragRightRaisesFrequency() {
        val startCenter = 433_925_000L
        val span = 2_800_000L
        val width = 1200
        val center = DragMapping.newCenter(
            startCenter, span, width, 300f, 900f, fine = false,
        )
        assertTrue("dragging right must raise the frequency", center > startCenter)
        assertEquals(startCenter + 1_400_000L, center)
    }

    @Test
    fun hitRadius() {
        val markerX = 600.0
        assertTrue(isMarkerHit(600f, markerX, 100f))
        assertTrue(isMarkerHit(700f, markerX, 100f))
        assertFalse(isMarkerHit(701f, markerX, 100f))
        assertFalse(isMarkerHit(499f, markerX, 100f))
    }
}