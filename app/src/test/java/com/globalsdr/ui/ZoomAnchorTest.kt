package com.globalsdr.ui

import com.globalsdr.ui.receiver.ZoomAnchor
import org.junit.Assert.assertEquals
import org.junit.Test

class ZoomAnchorTest {

    @Test
    fun `anchor at the center stays at the center`() {
        assertEquals(
            94_000_000L,
            ZoomAnchor.keepAnchor(2_400_000L, 600_000L, 94_000_000L, 94_000_000L),
        )
    }

    @Test
    fun `anchor keeps its relative position when zooming in`() {
        val oldCenter = 94_000_000L
        val oldSpan = 2_400_000L
        val anchor = 95_000_000L
        val newSpan = 600_000L

        val newCenter = ZoomAnchor.keepAnchor(oldSpan, newSpan, anchor, oldCenter)

        val oldFrac = (anchor - oldCenter) / oldSpan.toDouble()
        val newFrac = (anchor - newCenter) / newSpan.toDouble()
        assertEquals(oldFrac, newFrac, 1e-6)
    }

    @Test
    fun `anchor keeps its relative position when zooming out`() {
        val oldCenter = 94_000_000L
        val oldSpan = 2_400_000L
        val anchor = 95_000_000L
        val newSpan = 10_000_000L

        val newCenter = ZoomAnchor.keepAnchor(oldSpan, newSpan, anchor, oldCenter)

        val oldFrac = (anchor - oldCenter) / oldSpan.toDouble()
        val newFrac = (anchor - newCenter) / newSpan.toDouble()
        assertEquals(oldFrac, newFrac, 1e-6)
    }

    @Test
    fun `non-positive old span keeps the center`() {
        assertEquals(94_000_000L, ZoomAnchor.keepAnchor(0L, 1_000_000L, 95_000_000L, 94_000_000L))
    }
}