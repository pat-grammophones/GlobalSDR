/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.data.frequency

import org.junit.Assert.assertEquals
import org.junit.Test

class FrequencySeedTest {
    @Test
    fun `explicit mhz entries are converted to hertz`() {
        val entries = FrequencySeedData.parse(
            """[{"freq":100,"mode":"FM","label":"FM broadcast example","unit":"mhz"},
               {"freq":156,"mode":"USB","label":"Maritime CH16","unit":"mhz"}]""",
        )
        assertEquals(100_000_000L, entries[0].freq)
        assertEquals(156_000_000L, entries[1].freq)
    }

    @Test
    fun `entries without a unit default to kilohertz`() {
        val entries = FrequencySeedData.parse(
            """[{"freq":1610,"mode":"AM","label":"2300m broadcast 1"}]""",
        )
        assertEquals(1_610_000L, entries[0].freq)
    }

    @Test
    fun `explicit hz entries stay in hertz`() {
        val entries = FrequencySeedData.parse(
            """[{"freq":450000,"mode":"FM","label":"70cm","unit":"hz"}]""",
        )
        assertEquals(450_000L, entries[0].freq)
    }
}