package com.globalsdr.data.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TuningRangeTest {
    @Test
    fun rangeIsCentrePlusOrMinusHalfSampleRate() {
        assertEquals(91_800_000L..94_200_000L, tunableRangeFor(93_000_000L, 2_400_000L))
    }

    @Test
    fun unknownConfigHasNoRange() {
        assertNull(tunableRangeFor(0L, 2_400_000L))
        assertNull(tunableRangeFor(93_000_000L, 0L))
    }
}