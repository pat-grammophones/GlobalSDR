package com.globalsdr.data.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WaterfallPaletteTest {
    private val navy = 0xFF07152F.toInt()
    private val mediumBlue = 0xFF2456B8.toInt()
    private val cyan = 0xFF28DDEB.toInt()
    private val yellow = 0xFFFFDF32.toInt()

    @Test
    fun paletteStopsAndClamps() {
        assertEquals(navy, WaterfallPalette.colorForDb(-50f))
        assertEquals(mediumBlue, WaterfallPalette.colorForDb(-40f))
        assertEquals(cyan, WaterfallPalette.colorForDb(-30f))
        assertEquals(yellow, WaterfallPalette.colorForDb(-20f))
        // Below the weakest stop and above the strongest stop clamp to the end colours.
        assertEquals(navy, WaterfallPalette.colorForDb(-100f))
        assertEquals(yellow, WaterfallPalette.colorForDb(0f))
    }

    @Test
    fun interpolationBetweenStops() {
        // Midpoints of the three dB intervals; linear RGB interpolation.
        assertEquals(0xFF163674.toInt(), WaterfallPalette.colorForDb(-45f))
        assertEquals(0xFF269AD2.toInt(), WaterfallPalette.colorForDb(-35f))
        assertEquals(0xFF94DE8F.toInt(), WaterfallPalette.colorForDb(-25f))
        // The interpolated colours are neither endpoint and lie inside the stop range.
        val mid = WaterfallPalette.colorForDb(-45f)
        assertNotEquals(navy, mid)
        assertNotEquals(mediumBlue, mid)
    }

    @Test
    fun dbByteScaleRoundTripAndClamp() {
        assertEquals(0, WaterfallPalette.dbToByte(-120f))
        assertEquals(255, WaterfallPalette.dbToByte(0f))
        assertEquals(149, WaterfallPalette.dbToByte(-50f))
        assertEquals(170, WaterfallPalette.dbToByte(-40f))
        assertEquals(191, WaterfallPalette.dbToByte(-30f))
        assertEquals(213, WaterfallPalette.dbToByte(-20f))
        assertEquals(128, WaterfallPalette.dbToByte(-60f))
        assertEquals(0, WaterfallPalette.dbToByte(-200f))
        assertEquals(255, WaterfallPalette.dbToByte(100f))

        assertEquals(-40f, WaterfallPalette.byteToDb(170), 0.5f)
        assertEquals(-30f, WaterfallPalette.byteToDb(191), 0.5f)
        assertEquals(-20f, WaterfallPalette.byteToDb(213), 0.5f)
        assertEquals(-50f, WaterfallPalette.byteToDb(149), 0.5f)
    }

    @Test
    fun openwebrxFftToDisplayUsesDbNotRawBytes() {
        // OpenWebRX centi-dB: -4000 = -40 dB, -3000 = -30, -2000 = -20, -6000 = -60.
        assertEquals(-40f, OpenWebRxProtocol.centidbToDb((-4000).toShort()), 0.01f)
        assertEquals(-30f, OpenWebRxProtocol.centidbToDb((-3000).toShort()), 0.01f)
        assertEquals(-20f, OpenWebRxProtocol.centidbToDb((-2000).toShort()), 0.01f)
        assertEquals(-60f, OpenWebRxProtocol.centidbToDb((-6000).toShort()), 0.01f)

        val db40 = OpenWebRxProtocol.centidbToDb((-4000).toShort())
        assertEquals(170, WaterfallPalette.dbToByte(db40))
        assertEquals(mediumBlue, WaterfallPalette.colorForDb(db40))

        val db30 = OpenWebRxProtocol.centidbToDb((-3000).toShort())
        assertEquals(191, WaterfallPalette.dbToByte(db30))
        assertEquals(cyan, WaterfallPalette.colorForDb(db30))

        val db20 = OpenWebRxProtocol.centidbToDb((-2000).toShort())
        assertEquals(213, WaterfallPalette.dbToByte(db20))
        assertEquals(yellow, WaterfallPalette.colorForDb(db20))

        val db60 = OpenWebRxProtocol.centidbToDb((-6000).toShort())
        assertEquals(128, WaterfallPalette.dbToByte(db60))
        assertEquals(navy, WaterfallPalette.colorForDb(db60))
    }

    @Test
    fun paletteIsDarkBlueToBlueCyanToYellow() {
        val navy = WaterfallPalette.colorForDb(-50f)
        val blue = WaterfallPalette.colorForDb(-40f)
        val cyan = WaterfallPalette.colorForDb(-30f)
        val yellow = WaterfallPalette.colorForDb(-20f)
        fun channels(c: Int) = listOf((c shr 16) and 0xff, (c shr 8) and 0xff, c and 0xff)
        val (nr, ng, nb) = channels(navy)
        val (br, bg, bb) = channels(blue)
        val (cr, cg, cb) = channels(cyan)
        val (yr, yg, yb) = channels(yellow)
        assertTrue(nb > ng && ng > nr)          // dark blue
        assertTrue(bb > bg && bg > br)          // blue
        assertTrue(cb > cg && cg > cr)          // cyan
        assertTrue(yr > yg && yg > yb)          // yellow
        // Magnitude path follows the same sequence at its stops.
        assertEquals(0xFF0B1A3A.toInt(), WaterfallPalette.colorForMagnitude(0))
        assertEquals(0xFF2F5FC8.toInt(), WaterfallPalette.colorForMagnitude(85))
        assertEquals(0xFF4FD8FF.toInt(), WaterfallPalette.colorForMagnitude(170))
        assertEquals(0xFFFFD34A.toInt(), WaterfallPalette.colorForMagnitude(255))
    }

    @Test
    fun magnitudeBytesDoNotUseDbStops() {
        // Kiwi magnitude bytes are not dB: the same numeric 170 must not be
        // treated as the -40 dB stop.
        val magnitude170 = WaterfallPalette.colorForMagnitude(170)
        assertNotEquals(mediumBlue, magnitude170)
        assertEquals(0xFF0B1A3A.toInt(), WaterfallPalette.colorForMagnitude(0))
        assertEquals(0xFFFFD34A.toInt(), WaterfallPalette.colorForMagnitude(255))
    }
}