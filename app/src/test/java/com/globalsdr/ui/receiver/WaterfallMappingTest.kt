package com.globalsdr.ui.receiver

import org.junit.Assert.assertEquals
import org.junit.Test

class WaterfallMappingTest {

    @Test
    fun strongestBinUsesUnsignedByteValues() {
        val row = byteArrayOf(200.toByte(), 250.toByte(), 220.toByte(), 0)

        assertEquals(1, WaterfallMapping.strongestBinIndex(row))
    }

    @Test
    fun strongestBinHandlesAnEmptyRow() {
        assertEquals(0, WaterfallMapping.strongestBinIndex(ByteArray(0)))
    }
}
