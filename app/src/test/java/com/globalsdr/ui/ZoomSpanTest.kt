package com.globalsdr.ui

import com.globalsdr.ui.receiver.ZoomSpan
import org.junit.Assert.assertEquals
import org.junit.Test

class ZoomSpanTest {

    @Test
    fun `zooms in by the factor`() {
        assertEquals(1_200_000L, ZoomSpan.next(2_400_000L, 2f))
    }

    @Test
    fun `zooms out by the factor`() {
        assertEquals(4_800_000L, ZoomSpan.next(2_400_000L, 0.5f))
    }

    @Test
    fun `factors below 0_1 are treated as 0_1`() {
        assertEquals(20_000_000L, ZoomSpan.next(2_400_000L, 0.01f))
    }

    @Test
    fun `span is clamped to the maximum`() {
        assertEquals(ZoomSpan.MAX_HZ, ZoomSpan.next(20_000_000L, 0.5f))
    }

    @Test
    fun `span is clamped to the minimum`() {
        assertEquals(ZoomSpan.MIN_HZ, ZoomSpan.next(100_000L, 10f))
    }
}