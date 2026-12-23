package com.globalsdr.ui.receiver

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DragMappingTest {
    private val start = 94_000_000L
    private val wideSpan = 2_400_000L
    private val width = 1200

    @Test
    fun normalDragRightRaisesFrequency() {
        val center = DragMapping.newCenter(start, wideSpan, width, 0f, 100f, fine = false)
        // 100 px / 1200 px * 2.4 MHz = 200 kHz higher, matching the marker drag.
        assertEquals(94_200_000L, center)
    }

    @Test
    fun normalDragLeftLowersFrequency() {
        val center = DragMapping.newCenter(start, wideSpan, width, 0f, -100f, fine = false)
        assertEquals(93_800_000L, center)
    }

    @Test
    fun fineDragUsesSmallerSteps() {
        val center = DragMapping.newCenter(start, wideSpan, width, 0f, 100f, fine = true)
        // 100 px -> 20 kHz
        assertEquals(94_020_000L, center)
    }

    @Test
    fun movementIsProportionalToSpanAndWidth() {
        val narrowCenter = DragMapping.newCenter(start, 1_200_000L, 600, 0f, 100f, fine = false)
        val wideCenter = DragMapping.newCenter(start, wideSpan, width, 0f, 100f, fine = false)
        val smallCenter = DragMapping.newCenter(start, 600_000L, 600, 0f, 100f, fine = false)
        assertEquals(94_200_000L, narrowCenter)
        assertEquals(94_200_000L, wideCenter)
        assertEquals(94_100_000L, smallCenter)
    }

    @Test
    fun repeatedSmallMovesAccumulateToSameResult() {
        val totalPx = 100f
        val steps = 10
        val perStep = totalPx / steps
        var center = start
        var cumulativePx = 0f
        repeat(steps) {
            cumulativePx += perStep
            // Each event is evaluated from the original drag anchor, as a real drag does.
            center = DragMapping.newCenter(start, wideSpan, width, 0f, cumulativePx, fine = false)
        }
        assertEquals(94_200_000L, center)
        assertTrue(center > start)
    }

    @Test
    fun zeroMovementLeavesFrequencyUnchanged() {
        assertEquals(start, DragMapping.newCenter(start, wideSpan, width, 123f, 123f, fine = false))
    }

    @Test
    fun fractionalMovementIsKeptInDoubleUntilTheFinalConversion() {
        val change = DragMapping.frequencyChange(wideSpan, width, 0.5f, fine = false)
        assertEquals(1000.0, change, 1e-9)
        val center = DragMapping.newCenter(start, wideSpan, width, 0f, 0.5f, fine = false)
        assertEquals(start + 1000L, center)
    }

    @Test
    fun zoomedSpanUsesTheCurrentSpan() {
        // After zooming in the waterfall span is 600 kHz; 100 px is 100 kHz.
        val center = DragMapping.newCenter(start, 600_000L, 600, 0f, 100f, fine = false)
        assertEquals(94_100_000L, center)
    }
}
