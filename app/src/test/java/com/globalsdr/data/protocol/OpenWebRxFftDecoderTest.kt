/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.data.protocol

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class OpenWebRxFftDecoderTest {
    @Test
    fun decodesLiveSpectrumFrame() {
        val stream = javaClass.classLoader.getResourceAsStream("openwebrx_frame.bin")
        val frame = requireNotNull(stream).readBytes()
        val samples = OpenWebRxProtocol.decodeSpectrumFrame(frame)
        assertNotNull("decoder returned null for a spectrum frame", samples)
        val decoded = samples!!
        // 4101 payload bytes -> 2 samples per byte, including the 10-sample encoder pad.
        assertEquals(8202, decoded.size)

        val first = 10
        val bins = ByteArray(decoded.size - first) { i ->
            (kotlin.math.abs(decoded[first + i].toInt()) / 100.0).toInt().coerceIn(0, 255).toByte()
        }
        assertEquals(8192, bins.size)
        val max = bins.maxOf { it.toInt() }
        val mean = bins.average().toInt()
        val zeros = bins.count { it.toInt() == 0 }
        println("PROBE bins=${bins.size} max=$max mean=$mean zeros=$zeros")
        assertTrue("expected a usable spectrum, max=$max mean=$mean", max > 20)
        assertTrue("spectrum is mostly empty, mean=$mean", mean > 2)
    }
}
