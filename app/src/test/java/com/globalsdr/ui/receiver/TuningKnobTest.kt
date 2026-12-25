/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.receiver

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.PI

class TuningKnobTest {
    @Test
    fun `zero rotation keeps the frequency`() {
        assertEquals(94_000_000L, knobFrequency(94_000_000L, 0f, 100L))
    }

    @Test
    fun `half revolution is fifty steps`() {
        assertEquals(94_005_000L, knobFrequency(94_000_000L, (PI.toFloat() * 2f * 0.5f), 100L))
    }

    @Test
    fun `small incremental rotations accumulate without jumps`() {
        var freq = 94_000_000L
        var angle = 0f
        repeat(100) {
            angle += 2 * PI.toFloat() / 100f
            freq = knobFrequency(94_000_000L, angle, 100L)
        }
        assertEquals(94_010_000L, freq)
    }

    @Test
    fun `non-positive step does not move`() {
        assertEquals(94_000_000L, knobFrequency(94_000_000L, 1f, 0L))
    }
}
