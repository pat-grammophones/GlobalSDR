package com.globalsdr.ui.receiver

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FrequencyRulerTest {
    @Test
    fun `tiers are consistent and majors cover the span`() {
        val center = 95_000_000L
        val span = 2_400_000L
        val t = computeRulerTicks(center, span, 1200)

        assertTrue("major > 0", t.majorHz > 0)
        assertEquals("medium = major/5", t.majorHz / 5, t.mediumHz)
        assertEquals("minor = major/10", t.majorHz / 10, t.minorHz)

        val left = center - span / 2
        val right = center + span / 2
        assertTrue("majors not empty", t.majors.isNotEmpty())
        assertTrue("all majors inside span", t.majors.all { it in left..right })
        assertTrue("majors on major grid", t.majors.all { it % t.majorHz == 0L })
        assertTrue(
            "major spacing consistent",
            t.majors.zipWithNext().all { (a, b) -> b - a == t.majorHz },
        )
    }

    @Test
    fun `higher zoom picks finer major step`() {
        val coarse = computeRulerTicks(95_000_000, 2_400_000, 1200)
        val fine = computeRulerTicks(95_000_000, 100_000, 1200)
        assertTrue("fine zoom major smaller", fine.majorHz < coarse.majorHz)
        assertTrue("fine minor smaller", fine.minorHz < coarse.minorHz)
    }
}