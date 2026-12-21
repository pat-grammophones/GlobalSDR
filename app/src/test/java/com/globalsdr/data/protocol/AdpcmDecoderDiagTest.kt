/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.data.protocol

import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Temporary diagnostic: decodes captured WS frames with the Kotlin stream decoder
 * and prints level/glitch statistics. Not part of the shipped test suite.
 */
class AdpcmDecoderDiagTest {
    @Test
    fun decodeStats() {
        val f = File("/tmp/frames.bin")
        if (!f.exists()) {
            println("NO_FRAMES")
            return
        }
        val data = f.readBytes()
        val frames = mutableListOf<ByteArray>()
        var o = 0
        while (o + 4 <= data.size) {
            val len = ((data[o].toInt() and 0xFF shl 24) or (data[o + 1].toInt() and 0xFF shl 16) or
                (data[o + 2].toInt() and 0xFF shl 8) or (data[o + 3].toInt() and 0xFF))
            o += 4
            if (len <= 0 || o + len > data.size) break
            frames.add(data.copyOfRange(o, o + len))
            o += len
        }
        val dec = OpenWebRxProtocol.AdpcmStreamDecoder()
        val pcm = ShortArray(frames.sumOf { it.size * 2 })
        var oi = 0
        for (fr in frames) {
            val out = dec.decode(fr.copyOfRange(1, fr.size))
            for (s in out) pcm[oi++] = s
        }
        val n = oi
        val sum = DoubleArray(n)
        var peak = 0
        var clips = 0
        var glitches = 0
        var prev = 0
        for (i in 0 until n) {
            val v = pcm[i].toInt()
            sum[i] = v.toDouble() * v
            if (abs(v) > peak) peak = abs(v)
            if (abs(v) >= 32767) clips++
            if (i > 0 && abs(v - prev) > 20000) glitches++
            prev = v
        }
        val rms = sqrt(sum.sum() / n) / 32768.0
        println("KOTLIN_DECODER n=$n rms=${(rms * 1000).toInt()}/1000 peak=$peak clip=${(clips * 100.0 / n)}% glitch=${(glitches * 100.0 / n)}% drift=${dec.driftCount}/${dec.blockCount} blocks")
        java.io.File("/tmp/kotlin_fixed.pcm").outputStream().use { out ->
            val bb = java.nio.ByteBuffer.allocate(n * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until n) bb.putShort(pcm[i])
            out.write(bb.array())
        }
    }
}
