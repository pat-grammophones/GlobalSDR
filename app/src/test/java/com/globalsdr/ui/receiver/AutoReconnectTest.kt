/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.receiver

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoReconnectTest {

    @Test
    fun `backoff doubles then caps across attempts`() {
        assertEquals(5, ReconnectPolicy.MAX_ATTEMPTS)
        assertEquals(
            listOf(5_000L, 10_000L, 20_000L, 40_000L, 60_000L),
            ReconnectPolicy.delaysMs.toList(),
        )
    }

    @Test
    fun `delays increase and stay capped`() {
        val delays = ReconnectPolicy.delaysMs
        for (i in delays.indices) {
            if (i > 0) assertTrue(delays[i] > delays[i - 1])
            assertTrue(delays[i] <= 60_000L)
        }
    }
}