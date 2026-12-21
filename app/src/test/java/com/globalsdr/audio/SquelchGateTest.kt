/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.audio

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt

class SquelchGateTest {
    private val rate = 44_100

    @Before
    fun setUp() {
        AudioControl.squelch = -150
    }

    private fun sine(amplitude: Int, seconds: Double): ByteArray {
        val n = (seconds * rate).toInt()
        val out = ByteArray(n * 2)
        for (i in 0 until n) {
            val v = (amplitude * sin(2.0 * PI * 440.0 * i / rate)).toInt().coerceIn(-32768, 32767)
            out[i * 2] = v.toByte()
            out[i * 2 + 1] = (v shr 8).toByte()
        }
        return out
    }

    private fun rms(bytes: ByteArray): Double {
        var sum = 0.0
        val n = bytes.size / 2
        for (i in 0 until n) {
            val v = ((bytes[i * 2].toInt() and 0xFF) or (bytes[i * 2 + 1].toInt() shl 8))
                .toShort().toDouble()
            sum += v * v
        }
        return sqrt(sum / n)
    }

    private fun process(gate: SquelchGate, input: ByteArray): ByteArray {
        val out = ByteArray(input.size)
        var off = 0
        while (off < input.size) {
            val end = minOf(off + 1024 * 2, input.size)
            val chunk = input.copyOfRange(off, end)
            gate.process(chunk)
            chunk.copyInto(out, off)
            off = end
        }
        return out
    }

    @Test
    fun offPassesEverything() {
        AudioControl.squelch = -150
        val input = sine(20000, 0.2)
        assertArrayEquals(input, process(SquelchGate(), input))
    }

    @Test
    fun mutesBelowThreshold() {
        AudioControl.squelch = -40 // ~327 of full scale
        val input = sine(300, 0.5) // below threshold
        val out = process(SquelchGate(), input)
        assertTrue("expected mute, rms=${rms(out)}", rms(out) < 1.0)
    }

    @Test
    fun passesAboveThreshold() {
        AudioControl.squelch = -40
        val input = sine(10000, 0.2)
        val out = process(SquelchGate(), input)
        assertTrue("expected pass, rms=${rms(out)} vs ${rms(input)}", rms(out) > rms(input) * 0.5)
    }

    @Test
    fun releasesAfterSignalStops() {
        AudioControl.squelch = -40
        val input = sine(10000, 0.2) + ByteArray((0.5 * rate * 2).toInt())
        val out = process(SquelchGate(), input)
        val tailStart = (0.5 * rate * 2).toInt()
        val tail = out.copyOfRange(tailStart, out.size)
        assertTrue("expected release to silence, rms=${rms(tail)}", rms(tail) < 50.0)
    }
}
