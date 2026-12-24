/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.receiver

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoReconnectTest {

    @Test
    fun `backoff doubles across four attempts`() {
        assertEquals(4, ReconnectPolicy.MAX_ATTEMPTS)
        assertEquals(
            listOf(2_000L, 4_000L, 8_000L, 16_000L),
            ReconnectPolicy.delaysMs.toList(),
        )
    }

    @Test
    fun `delays increase and stay capped`() {
        val delays = ReconnectPolicy.delaysMs
        for (i in delays.indices) {
            if (i > 0) assertTrue(delays[i] > delays[i - 1])
            assertTrue(delays[i] <= 16_000L)
        }
    }
}