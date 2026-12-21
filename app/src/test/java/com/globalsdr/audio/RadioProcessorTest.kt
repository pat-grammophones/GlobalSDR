/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.audio

import kotlin.math.sqrt
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RadioProcessorTest {
    private val processor = RadioProcessor()

    @Before
    fun reset() {
        AudioControl.noiseReduction = 0
        AudioControl.noiseBlanker = false
        AudioControl.attenuation = 0
        AudioControl.agc = false
    }

    @After
    fun resetAfter() = reset()

    private fun chunkOf(vararg samples: Int): ByteArray {
        val chunk = ByteArray(samples.size * 2)
        samples.forEachIndexed { i, v ->
            val s = v.toShort()
            chunk[i * 2] = s.toByte()
            chunk[i * 2 + 1] = (s.toInt() shr 8).toByte()
        }
        return chunk
    }

    private fun tone(amplitude: Int, samples: Int = 1024): ByteArray {
        val data = IntArray(samples) { i ->
            (amplitude * kotlin.math.sin(2.0 * Math.PI * 440.0 * i / 48_000.0)).toInt()
        }
        return chunkOf(*data)
    }

    private fun rms(chunk: ByteArray): Float {
        var sum = 0f
        var n = 0
        var i = 0
        while (i + 1 < chunk.size) {
            val v = ((chunk[i].toInt() and 0xFF) or (chunk[i + 1].toInt() shl 8)).toShort()
            sum += v.toFloat() * v.toFloat()
            n++
            i += 2
        }
        return if (n == 0) 0f else sqrt(sum / n)
    }

    private fun maxSample(chunk: ByteArray): Int {
        var max = 0
        var i = 0
        while (i + 1 < chunk.size) {
            val raw = ((chunk[i].toInt() and 0xFF) or (chunk[i + 1].toInt() shl 8)).toShort().toInt()
            val v = if (raw < 0) -raw else raw
            if (v > max) max = v
            i += 2
        }
        return max
    }

    @Test
    fun `noise reduction lowers low level audio`() {
        val input = tone(60)
        val before = rms(input)
        AudioControl.noiseReduction = 100
        repeat(20) { processor.process(input) }
        val after = rms(input)
        assertTrue("expected reduction: $before -> $after", after < before * 0.5f)
    }

    @Test
    fun `attenuation scales output`() {
        val input = tone(1000)
        val before = rms(input)
        AudioControl.attenuation = 50
        processor.process(input)
        val after = rms(input)
        assertTrue("expected about half: $before -> $after", after < before * 0.75f && after > before * 0.25f)
    }

    @Test
    fun `agc boosts quiet audio`() {
        val input = tone(100)
        val before = rms(input)
        AudioControl.agc = true
        repeat(20) { processor.process(input) }
        val after = rms(input)
        assertTrue("expected boost: $before -> $after", after > before * 2f)
    }

    @Test
    fun `noise blanker tames impulses`() {
        val data = IntArray(512) { 100 }
        data[256] = 30_000
        val input = chunkOf(*data)
        val before = maxSample(input)
        AudioControl.noiseBlanker = true
        processor.process(input)
        val after = maxSample(input)
        assertTrue("expected impulse tamed: $before -> $after", after < before * 0.8f)
    }
}
