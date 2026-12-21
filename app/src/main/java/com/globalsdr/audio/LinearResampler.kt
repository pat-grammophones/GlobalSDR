/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.audio

/**
 * Stateful linear resampler for mono signed 16-bit little-endian PCM.
 *
 * The fractional phase and the last input sample are kept between chunks, so a
 * stream split into websocket chunks is not restarted at sample 0 (no clicks)
 * and interpolation at a chunk boundary uses the previous chunk's last sample.
 * Linear interpolation is not an anti-alias filter; for the 48 -> 44.1 kHz
 * conversion this is a small, usually acceptable aliasing source.
 */
class Resampler(private val inRate: Int, private val outRate: Int) {
    private val ratio = inRate.toDouble() / outRate
    private var pos = 0.0 // absolute input position of the next output
    private var chunkStart = 0 // absolute index of the current chunk's first sample
    private var lastPrev = 0 // input sample at chunkStart - 1
    private var havePrev = false

    fun process(input: ByteArray): ByteArray {
        val n = input.size / 2
        if (n == 0) return ByteArray(0)
        if (inRate == outRate) return input
        val capacity = (((chunkStart + n - pos) / ratio).toInt() + 2).coerceAtLeast(1)
        val out = ByteArray(capacity * 2)
        var oi = 0
        while (true) {
            val i0 = pos.toInt()
            val frac = (pos - i0).toFloat()
            val s0: Int
            val s1: Int
            when {
                i0 == chunkStart - 1 && havePrev -> {
                    s0 = lastPrev
                    s1 = read(input, 0)
                }
                i0 >= chunkStart && i0 < chunkStart + n -> {
                    s0 = read(input, i0 - chunkStart)
                    s1 = read(input, minOf(i0 - chunkStart + 1, n - 1))
                }
                else -> break
            }
            val v = (s0 + (s1 - s0) * frac).toInt().coerceIn(-32768, 32767)
            out[oi * 2] = v.toByte()
            out[oi * 2 + 1] = (v shr 8).toByte()
            oi++
            pos += ratio
            if (pos >= chunkStart + n) break
        }
        lastPrev = read(input, n - 1)
        havePrev = true
        chunkStart += n
        return if (oi == capacity) out else out.copyOf(oi * 2)
    }

    private fun read(input: ByteArray, i: Int): Int =
        (input[i * 2].toInt() and 0xFF) or (input[i * 2 + 1].toInt() shl 8)
}

/** One-shot convenience for complete buffers/tests. */
object LinearResampler {
    fun resample(input: ByteArray, inRate: Int, outRate: Int): ByteArray =
        if (inRate == outRate) input else Resampler(inRate, outRate).process(input)
}
