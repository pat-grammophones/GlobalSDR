/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.audio

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Local DSP chain for the received 16-bit mono PCM: noise reduction (gate),
 * noise blanker (impulse suppressor), AGC and attenuation. Settings are read
 * from [AudioControl] per chunk; all processing preserves the sample count.
 */
class RadioProcessor {
    private var gateGain = 1f
    private var nbGain = 1f
    private var previous = 0f
    private var agcGain = 1f

    fun process(chunk: ByteArray): ByteArray {
        if (chunk.size < 2) return chunk
        val gain = if (AudioControl.agc) 1f else AudioControl.gain
        if (AudioControl.noiseReduction == 0 && !AudioControl.noiseBlanker && !AudioControl.agc && AudioControl.attenuation == 0 && gain == 1f) {
            return chunk
        }
        val n = chunk.size / 2
        val samples = FloatArray(n)
        for (i in 0 until n) samples[i] = readSample(chunk, i)

        if (AudioControl.noiseReduction > 0) reduceNoise(samples)
        if (AudioControl.noiseBlanker) blankNoise(samples)
        if (AudioControl.agc) applyAgc(samples)

        val attenuation = 1f - AudioControl.attenuation / 100f
        val effective = attenuation * gain
        if (effective != 1f) {
            for (i in samples.indices) samples[i] *= effective
        }

        for (i in 0 until n) writeSample(chunk, i, samples[i])
        return chunk
    }

    private fun reduceNoise(s: FloatArray) {
        val level = AudioControl.noiseReduction / 100f
        var sum = 0f
        for (v in s) sum += v * v
        val rms = sqrt(sum / s.size)
        val threshold = 200f + (1f - level) * 2000f
        val target = if (rms < threshold) (rms / threshold).coerceIn(0f, 1f) else 1f
        gateGain = gateGain * 0.7f + target * 0.3f
        for (i in s.indices) s[i] *= gateGain
    }

    private fun blankNoise(s: FloatArray) {
        for (i in s.indices) {
            val d = abs(s[i] - previous)
            previous = s[i]
            nbGain = if (d > 5000f) nbGain * 0.5f + 0.1f * 0.5f else nbGain * 0.9f + 1f * 0.1f
            s[i] *= nbGain
        }
    }

    private fun applyAgc(s: FloatArray) {
        var peak = 0f
        for (v in s) peak = max(peak, abs(v))
        val desired = (12_000f / peak.coerceAtLeast(1f)).coerceIn(0.25f, 8f)
        agcGain = agcGain * 0.8f + desired * 0.2f
        for (i in s.indices) s[i] *= agcGain
    }

    private fun readSample(chunk: ByteArray, i: Int): Float =
        ((chunk[i * 2].toInt() and 0xFF) or (chunk[i * 2 + 1].toInt() shl 8)).toShort().toFloat()

    private fun writeSample(chunk: ByteArray, i: Int, value: Float) {
        val v = value.coerceIn(-32_768f, 32_767f).toInt()
        chunk[i * 2] = v.toByte()
        chunk[i * 2 + 1] = (v shr 8).toByte()
    }
}
