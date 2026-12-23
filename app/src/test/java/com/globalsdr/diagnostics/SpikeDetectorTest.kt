/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpikeDetectorTest {
    private fun flat(n: Int, db: Float = -80f) = FloatArray(n) { db }

    private fun withSpike(
        n: Int = 512,
        spikeBin: Int = 100,
        spikeDb: Float = -20f,
        baseDb: Float = -80f,
    ): FloatArray = FloatArray(n) { if (it == spikeBin) spikeDb else baseDb }

    @Test
    fun `flat trace has no spikes`() {
        assertTrue(SpikeDetector.detect(flat(1000)).isEmpty())
    }

    @Test
    fun `single bin spike is detected as one bin`() {
        val spikes = SpikeDetector.detect(withSpike(spikeBin = 200, spikeDb = -10f))
        assertEquals(1, spikes.size)
        assertEquals(200, spikes[0].peakBin)
        assertEquals(1, spikes[0].widthBins)
        assertTrue(spikes[0].excessDb > 40f)
    }

    @Test
    fun `multi bin plateau is detected as one multi bin spike`() {
        val values = flat(512)
        for (i in 99..103) values[i] = -20f
        val spikes = SpikeDetector.detect(values)
        assertEquals(1, spikes.size)
        assertEquals(5, spikes[0].widthBins)
        assertEquals(99, spikes[0].firstBin)
        assertEquals(103, spikes[0].lastBin)
    }

    @Test
    fun `two separate spikes are both reported`() {
        val values = withSpike(spikeBin = 100, spikeDb = -10f)
        values[300] = -15f
        val spikes = SpikeDetector.detect(values)
        assertEquals(2, spikes.size)
        assertEquals(setOf(100, 300), spikes.map { it.peakBin }.toSet())
    }

    @Test
    fun `spikes at the edges are detected`() {
        val values = flat(256)
        values[0] = -10f
        values[255] = -12f
        val spikes = SpikeDetector.detect(values)
        assertEquals(2, spikes.size)
        assertEquals(setOf(0, 255), spikes.map { it.peakBin }.toSet())
    }

    @Test
    fun `input is not modified`() {
        val values = withSpike(spikeBin = 50, spikeDb = -10f)
        val copy = values.copyOf()
        SpikeDetector.detect(values)
        assertTrue(values.contentEquals(copy))
    }

    @Test
    fun `small excursion below threshold is not a spike`() {
        assertTrue(SpikeDetector.detect(withSpike(spikeBin = 40, spikeDb = -70f)).isEmpty())
    }

    @Test
    fun `deep dip is not reported as a spike`() {
        val values = flat(512)
        values[100] = -120f
        assertTrue(SpikeDetector.detect(values).isEmpty())
    }
}