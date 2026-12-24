/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.data.protocol

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamWatchdogTest {

    @Test
    fun `fresh stream is not stale`() {
        assertFalse(BaseSdrConnection.StreamWatchdog.isStale(System.currentTimeMillis(), System.currentTimeMillis()))
    }

    @Test
    fun `stream is stale only after the stall window`() {
        val lastFrame = 1_000L
        assertFalse(BaseSdrConnection.StreamWatchdog.isStale(lastFrame, lastFrame + BaseSdrConnection.StreamWatchdog.STALL_MS))
        assertTrue(BaseSdrConnection.StreamWatchdog.isStale(lastFrame, lastFrame + BaseSdrConnection.StreamWatchdog.STALL_MS + 1))
    }

    @Test
    fun `custom stall window is respected`() {
        val lastFrame = 100L
        assertFalse(BaseSdrConnection.StreamWatchdog.isStale(lastFrame, lastFrame + 1_000L, stallMs = 2_000L))
        assertTrue(BaseSdrConnection.StreamWatchdog.isStale(lastFrame, lastFrame + 3_000L, stallMs = 2_000L))
    }
}