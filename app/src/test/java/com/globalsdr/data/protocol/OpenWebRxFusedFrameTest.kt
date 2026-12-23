/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.data.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class OpenWebRxFusedFrameTest {
    private val frame: ByteArray =
        requireNotNull(javaClass.classLoader?.getResourceAsStream("openwebrx_frame.bin")) { "missing test resource" }
            .readBytes()

    @Test
    fun singleSpectrumPacketIsNotSplit() {
        val packets = OpenWebRxProtocol.splitSpectrumFrames(frame)
        assertEquals(1, packets.size)
        assertArrayEquals(frame, packets[0])
    }

    @Test
    fun fusedPacketWithLostSecondOpcodeIsSplitIntoTwoPackets() {
        // Two packets concatenated, but the second opcode byte was dropped: 4102 + 4101.
        val fused = frame + frame.copyOfRange(1, frame.size)
        assertEquals(OpenWebRxProtocol.SPECTRUM_PACKET_BYTES * 2 - 1, fused.size)

        val packets = OpenWebRxProtocol.splitSpectrumFrames(fused)
        assertEquals(2, packets.size)
        assertEquals(OpenWebRxProtocol.SPECTRUM_PACKET_BYTES, packets[0].size)
        assertEquals(OpenWebRxProtocol.SPECTRUM_PACKET_BYTES, packets[1].size)
        assertArrayEquals(frame, packets[0])
        assertArrayEquals(frame, packets[1])

        val first = OpenWebRxProtocol.decodeSpectrumFrame(packets[0])!!
        val second = OpenWebRxProtocol.decodeSpectrumFrame(packets[1])!!
        assertEquals(8202, first.size)
        assertEquals(8202, second.size)
    }

    @Test
    fun fusedPacketWithBothOpcodesIsSplitIntoTwoPackets() {
        val fused = frame + frame
        assertEquals(OpenWebRxProtocol.SPECTRUM_PACKET_BYTES * 2, fused.size)

        val packets = OpenWebRxProtocol.splitSpectrumFrames(fused)
        assertEquals(2, packets.size)
        assertArrayEquals(frame, packets[0])
        assertArrayEquals(frame, packets[1])
    }

    @Test
    fun shortPacketIsNotSplit() {
        val truncated = frame.copyOf(4100)
        val packets = OpenWebRxProtocol.splitSpectrumFrames(truncated)
        assertEquals(1, packets.size)
        assertArrayEquals(truncated, packets[0])
    }
}