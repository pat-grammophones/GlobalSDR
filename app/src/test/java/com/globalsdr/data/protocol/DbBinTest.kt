package com.globalsdr.data.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DbBinTest {
    @Test
    fun mapsDbRangeToByte() {
        assertEquals(255, OpenWebRxProtocol.dbToBin(0f))
        assertEquals(0, OpenWebRxProtocol.dbToBin(-70f))
        assertEquals(128, OpenWebRxProtocol.dbToBin(-52.5f))
        assertEquals(255, OpenWebRxProtocol.dbToBin(-35f))
    }

    @Test
    fun clampsOutOfRange() {
        assertEquals(255, OpenWebRxProtocol.dbToBin(10f))
        assertEquals(0, OpenWebRxProtocol.dbToBin(-200f))
    }

    @Test
    fun observedRangeSpansColors() {
        // Decoded frames observed around -68..-36 dB; these should spread across
        // the waterfall colours rather than all landing on one cyan value.
        val dark = OpenWebRxProtocol.dbToBin(-68f)
        val bright = OpenWebRxProtocol.dbToBin(-36f)
        assertTrue("dark too bright: $dark", dark < 100)
        assertTrue("bright not bright enough: $bright", bright > 200)
        assertTrue("no contrast: $dark..$bright", bright - dark > 100)
    }

    @Test
    fun convertsCentiDb() {
        assertEquals(-68.12f, OpenWebRxProtocol.centidbToDb(-6812), 0.01f)
        assertEquals(0f, OpenWebRxProtocol.centidbToDb(0), 0f)
    }
}