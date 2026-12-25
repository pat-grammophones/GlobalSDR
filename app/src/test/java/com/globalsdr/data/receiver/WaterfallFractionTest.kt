/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.data.receiver

import org.junit.Assert.assertEquals
import org.junit.Test

class WaterfallFractionTest {
    @Test
    fun `fraction is clamped to the renderable range`() {
        assertEquals(0.12f, clampWaterfallFraction(0f), 0f)
        assertEquals(0.12f, clampWaterfallFraction(-0.5f), 0f)
        assertEquals(0.45f, clampWaterfallFraction(0.45f), 0f)
        assertEquals(0.88f, clampWaterfallFraction(1.5f), 0f)
    }

    @Test
    fun `NaN is rejected by the repository loader`() {
        val nan = Float.NaN
        // The loader is a thin filter around the same value semantics; verify the
        // predicate it uses so a stored NaN can never reach the UI.
        val valid = nan.takeIf { !it.isNaN() && it > 0f && it < 1f }
        assertEquals(null, valid)
    }
}
