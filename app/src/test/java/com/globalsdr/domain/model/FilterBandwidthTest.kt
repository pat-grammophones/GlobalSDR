/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class FilterBandwidthTest {
    @Test
    fun `defaults match the project mode values`() {
        assertEquals(12_500, FilterBandwidth.defaultFor(DemodMode.NFM))
        assertEquals(200_000, FilterBandwidth.defaultFor(DemodMode.WFM))
        assertEquals(200_000, FilterBandwidth.defaultFor(DemodMode.FM))
        assertEquals(3_000, FilterBandwidth.defaultFor(DemodMode.AM))
        assertEquals(3_000, FilterBandwidth.defaultFor(DemodMode.USB))
        assertEquals(3_000, FilterBandwidth.defaultFor(DemodMode.LSB))
        assertEquals(3_000, FilterBandwidth.defaultFor(DemodMode.CW))
    }

    @Test
    fun `clamps to the backend range`() {
        assertEquals(100, FilterBandwidth.clamp(0))
        assertEquals(100, FilterBandwidth.clamp(-50))
        assertEquals(100, FilterBandwidth.clamp(100))
        assertEquals(1_000_000, FilterBandwidth.clamp(1_000_000))
        assertEquals(1_000_000, FilterBandwidth.clamp(2_000_000))
    }

    @Test
    fun `boundaries are symmetric around the tuned centre`() {
        val center = 434_000_000L
        val (left, right) = FilterBandwidth.boundaries(center, 12_500)
        assertEquals(433_993_750L, left)
        assertEquals(434_006_250L, right)
        assertEquals(right - center, center - left)
    }

    @Test
    fun `dragging either edge gives the same bandwidth`() {
        val center = 434_000_000L
        assertEquals(12_500, FilterBandwidth.bandwidthForBoundary(center, 434_006_250L, left = false))
        assertEquals(12_500, FilterBandwidth.bandwidthForBoundary(center, 433_993_750L, left = true))
        // Same distance, opposite edge.
        assertEquals(
            FilterBandwidth.bandwidthForBoundary(center, 434_012_500L, left = false),
            FilterBandwidth.bandwidthForBoundary(center, 433_987_500L, left = true),
        )
    }

    @Test
    fun `dragging past the centre clamps instead of flipping`() {
        val center = 434_000_000L
        assertEquals(100, FilterBandwidth.bandwidthForBoundary(center, 434_000_001L, left = true))
        assertEquals(100, FilterBandwidth.bandwidthForBoundary(center, 433_999_999L, left = false))
    }

    @Test
    fun `huge drag clamps to the maximum`() {
        val center = 434_000_000L
        assertEquals(1_000_000, FilterBandwidth.bandwidthForBoundary(center, 500_000_000L, left = false))
    }

    @Test
    fun `formats the displayed bandwidth`() {
        assertEquals("12.5 kHz", FilterBandwidth.format(12_500))
        assertEquals("200.0 kHz", FilterBandwidth.format(200_000))
        assertEquals("3.0 kHz", FilterBandwidth.format(3_000))
        assertEquals("700 Hz", FilterBandwidth.format(700))
        assertEquals("1.00 MHz", FilterBandwidth.format(1_000_000))
    }
}