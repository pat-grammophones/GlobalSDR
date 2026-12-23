/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.receiver

import com.globalsdr.domain.model.FilterBandwidth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BandwidthDragTest {
    private val center = 434_000_000L
    private val span = 2_800_000L
    private val width = 1200

    @Test
    fun `nearest edge beats the marker when the finger is on the edge`() {
        val freq = center
        val bw = 12_500
        val left = markerFreqToX(freq - bw / 2, center, span, width).toFloat()
        val right = markerFreqToX(freq + bw / 2, center, span, width).toFloat()
        val marker = markerFreqToX(freq, center, span, width).toFloat()
        val hit = 24f
        val markerHit = 51f

        assertEquals(-1, bandwidthHitTarget(left, center, span, width, freq, bw, hit, markerHit)?.side)
        assertEquals(1, bandwidthHitTarget(right, center, span, width, freq, bw, hit, markerHit)?.side)
        // The marker itself is not an edge, so no bandwidth drag starts there.
        assertNull(bandwidthHitTarget(marker, center, span, width, freq, bw, hit, markerHit))
    }

    @Test
    fun `a wide filter still lets the marker win near the centre`() {
        val freq = center
        val bw = 200_000
        val marker = markerFreqToX(freq, center, span, width).toFloat()
        assertNull(bandwidthHitTarget(marker, center, span, width, freq, bw, 24f, 51f))
    }

    @Test
    fun `edge drag maps to the full bandwidth`() {
        val center = 434_000_000L
        assertEquals(12_500, FilterBandwidth.bandwidthForBoundary(center, 434_006_250L, left = false))
        assertEquals(12_500, FilterBandwidth.bandwidthForBoundary(center, 433_993_750L, left = true))
    }
}