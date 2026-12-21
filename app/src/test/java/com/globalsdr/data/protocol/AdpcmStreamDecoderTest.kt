/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.data.protocol

import java.io.ByteArrayOutputStream
import kotlin.math.PI
import kotlin.math.sin
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Regression test for [OpenWebRxProtocol.AdpcmStreamDecoder].
 *
 * A standard IMA ADPCM encoder (written independently below, with its own
 * tables) produces OpenWebRX-style blocks: "SYNC" + int16 LE step index +
 * int16 LE predictor + 1001 data bytes (low nibble first). The decoder output
 * must equal the encoder's own reconstruction exactly. This catches the two
 * bugs found on real captures:
 *  - reading 1000 instead of 1001 data bytes per block (2 samples lost per block)
 *  - using the step for the NEW index instead of the current one
 */
class AdpcmStreamDecoderTest {
    private val steps = intArrayOf(
        7, 8, 9, 10, 11, 12, 13, 14, 16, 17,
        19, 21, 23, 25, 28, 31, 34, 37, 41, 45,
        50, 55, 60, 66, 73, 80, 88, 97, 107, 118,
        130, 143, 157, 173, 190, 209, 230, 253, 279, 307,
        337, 371, 408, 449, 494, 544, 598, 658, 724, 796,
        876, 963, 1060, 1166, 1282, 1411, 1552, 1707, 1878, 2066,
        2272, 2499, 2749, 3024, 3327, 3660, 4026, 4428, 4871, 5358,
        5894, 6484, 7132, 7845, 8630, 9493, 10442, 11487, 12635, 13899,
        15289, 16818, 18500, 20350, 22385, 24623, 27086, 29794, 32767,
    )
    private val indexTable = intArrayOf(
        -1, -1, -1, -1, 2, 4, 6, 8, -1, -1, -1, -1, 2, 4, 6, 8,
    )

    private var encIndex = 0
    private var encPredictor = 0
    private val reconstruction = ArrayList<Short>()

    private fun signal(i: Int): Int =
        (12000 * sin(2 * PI * 440 * i / 48000) + 6000 * sin(2 * PI * 3000 * i / 48000)).toInt()

    /** Standard IMA ADPCM encode of one sample; also records the reconstructed sample. */
    private fun encode(sample: Int): Int {
        val step = steps[encIndex]
        var diff = sample - encPredictor
        var nibble = 0
        if (diff < 0) {
            nibble = 8
            diff = -diff
        }
        var vpdiff = step shr 3
        var t = step
        if (diff >= t) { nibble = nibble or 4; diff -= t; vpdiff += t }
        t = t shr 1
        if (diff >= t) { nibble = nibble or 2; diff -= t; vpdiff += t }
        t = t shr 1
        if (diff >= t) { nibble = nibble or 1; vpdiff += t }
        encPredictor = (if (nibble and 8 != 0) encPredictor - vpdiff else encPredictor + vpdiff)
            .coerceIn(-32768, 32767)
        encIndex = (encIndex + indexTable[nibble]).coerceIn(0, 88)
        reconstruction.add(encPredictor.toShort())
        return nibble
    }

    private fun buildStream(blocks: Int): ByteArray {
        val out = ByteArrayOutputStream()
        for (b in 0 until blocks) {
            out.write(byteArrayOf(0x53, 0x59, 0x4e, 0x43)) // "SYNC"
            out.write(encIndex and 0xff)
            out.write((encIndex shr 8) and 0xff)
            out.write(encPredictor and 0xff)
            out.write((encPredictor shr 8) and 0xff)
            for (k in 0 until DATA_BYTES) {
                val i = (b * DATA_BYTES + k) * 2
                val low = encode(signal(i))
                val high = encode(signal(i + 1))
                out.write(low or (high shl 4))
            }
        }
        return out.toByteArray()
    }

    private fun decodeInChunks(
        decoder: OpenWebRxProtocol.AdpcmStreamDecoder,
        stream: ByteArray,
        chunkSize: Int,
    ): ShortArray {
        val out = ArrayList<Short>()
        var offset = 0
        while (offset < stream.size) {
            val end = minOf(offset + chunkSize, stream.size)
            for (s in decoder.decode(stream.copyOfRange(offset, end))) out.add(s)
            offset = end
        }
        return out.toShortArray()
    }

    @Test
    fun `decoder matches reference encoder exactly with 1001 data bytes per block`() {
        val blocks = 6
        val stream = buildStream(blocks)
        val decoder = OpenWebRxProtocol.AdpcmStreamDecoder()

        val decoded = decodeInChunks(decoder, stream, 777)

        assertEquals("2002 samples per block", blocks * DATA_BYTES * 2, decoded.size)
        assertArrayEquals(reconstruction.toShortArray(), decoded)
        assertEquals(blocks, decoder.blockCount)
        assertEquals("running state must match every SYNC header", 0, decoder.driftCount)
    }

    @Test
    fun `output does not depend on how the stream is split into messages`() {
        val stream = buildStream(3)
        val whole = decodeInChunks(OpenWebRxProtocol.AdpcmStreamDecoder(), stream, stream.size)
        val oddChunks = decodeInChunks(OpenWebRxProtocol.AdpcmStreamDecoder(), stream, 131)
        val singleBytes = decodeInChunks(OpenWebRxProtocol.AdpcmStreamDecoder(), stream, 1)
        assertArrayEquals(whole, oddChunks)
        assertArrayEquals(whole, singleBytes)
    }

    private companion object {
        const val DATA_BYTES = 1001
    }
}