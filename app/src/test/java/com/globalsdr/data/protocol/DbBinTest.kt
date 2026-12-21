package com.globalsdr.data.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DbBinTest {
    @Test
    fun mapsDbRangeToByteInverted() {
        // Inverted: strong (-35 dB) is dark/0, weak (-70 dB) is bright yellow/220.
        assertEquals(0, OpenWebRxProtocol.dbToBin(-35f))
        assertEquals(220, OpenWebRxProtocol.dbToBin(-70f))
        assertEquals(110, OpenWebRxProtocol.dbToBin(-52.5f))
        assertEquals(0, OpenWebRxProtocol.dbToBin(0f))
        assertEquals(220, OpenWebRxProtocol.dbToBin(-200f))
    }

    @Test
    fun clampsOutOfRange() {
        assertEquals(0, OpenWebRxProtocol.dbToBin(10f))
        assertEquals(220, OpenWebRxProtocol.dbToBin(-200f))
    }

    @Test
    fun strongIsDarkWeakIsBright() {
        val strong = OpenWebRxProtocol.dbToBin(-36f)
        val weak = OpenWebRxProtocol.dbToBin(-68f)
        assertTrue("strong not dark: $strong", strong < 100)
        assertTrue("weak not bright: $weak", weak > 200)
        assertTrue("no contrast: $strong..$weak", weak - strong > 100)
    }

    @Test
    fun convertsCentiDb() {
        assertEquals(-68.12f, OpenWebRxProtocol.centidbToDb(-6812), 0.01f)
        assertEquals(0f, OpenWebRxProtocol.centidbToDb(0), 0f)
    }
}