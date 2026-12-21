package com.globalsdr.data.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DbBinTest {
    @Test
    fun mapsDbRangeToByte() {
        // Strongest (-45 dB) is yellow/255, weakest (-70 dB) is navy/0.
        assertEquals(255, OpenWebRxProtocol.dbToBin(-45f))
        assertEquals(0, OpenWebRxProtocol.dbToBin(-70f))
        assertEquals(128, OpenWebRxProtocol.dbToBin(-57.5f))
        assertEquals(255, OpenWebRxProtocol.dbToBin(0f))
        assertEquals(0, OpenWebRxProtocol.dbToBin(-200f))
    }

    @Test
    fun clampsOutOfRange() {
        assertEquals(255, OpenWebRxProtocol.dbToBin(10f))
        assertEquals(0, OpenWebRxProtocol.dbToBin(-200f))
    }

    @Test
    fun strongIsBrightWeakIsNavy() {
        val strong = OpenWebRxProtocol.dbToBin(-40f)
        val weak = OpenWebRxProtocol.dbToBin(-68f)
        assertTrue("strong not bright: $strong", strong > 200)
        assertTrue("weak not navy: $weak", weak < 100)
        assertTrue("no contrast: $strong..$weak", strong - weak > 100)
    }

    @Test
    fun convertsCentiDb() {
        assertEquals(-68.12f, OpenWebRxProtocol.centidbToDb(-6812), 0.01f)
        assertEquals(0f, OpenWebRxProtocol.centidbToDb(0), 0f)
    }
}