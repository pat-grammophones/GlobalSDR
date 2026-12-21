/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.audio

import android.util.Log
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Field diagnostics for the audio path.
 *
 * Every few seconds it logs measured samples/s (catches rate/mix errors), level
 * and clipping, sample-to-sample discontinuities (stream corruption/dropouts),
 * buffer depth, the longest silence and an estimated noise floor (10th percentile
 * of per-second RMS). That makes it possible to tell app/playback problems apart
 * from a noisy source.
 *
 * Logcat tag: AudioDiag
 */
object AudioDiagnostics {
    private const val TAG = "AudioDiag"
    private const val REPORT_MS = 5_000L
    private const val GLITCH_THRESHOLD = 20_000
    private const val SILENCE = 30
    private const val SECONDS_KEPT = 120

    private var intervalStart = 0L
    private var chunks = 0
    private var samples = 0
    private var sum = 0.0
    private var sumSq = 0.0
    private var peak = 0
    private var clips = 0
    private var glitches = 0
    private var prev = 0
    private var maxSilence = 0
    private var silenceRun = 0
    private var bufferDepth = 0
    private var rate = 0

    private val secondRms = ArrayList<Double>(SECONDS_KEPT)
    private var windowStart = 0L
    private var windowSum = 0.0
    private var windowSq = 0.0
    private var windowCount = 0

    fun reset(newRate: Int) {
        intervalStart = System.currentTimeMillis()
        windowStart = intervalStart
        chunks = 0
        samples = 0
        sum = 0.0
        sumSq = 0.0
        peak = 0
        clips = 0
        glitches = 0
        prev = 0
        maxSilence = 0
        silenceRun = 0
        bufferDepth = 0
        rate = newRate
        secondRms.clear()
        Log.d(TAG, "started rate=$newRate")
    }

    fun accept(chunk: ByteArray, newRate: Int, depth: Int) {
        if (intervalStart == 0L) reset(newRate)
        if (newRate != rate) {
            Log.d(TAG, "rate changed $rate -> $newRate")
            rate = newRate
        }
        bufferDepth = depth
        val n = chunk.size / 2
        chunks++
        samples += n
        val now = System.currentTimeMillis()
        for (i in 0 until n) {
            val v = ((chunk[i * 2].toInt() and 0xFF) or (chunk[i * 2 + 1].toInt() shl 8)).toShort()
            val a = abs(v.toInt())
            sum += v.toDouble()
            sumSq += v.toDouble() * v.toDouble()
            if (a > peak) peak = a
            if (a >= 32767) clips++
            if (i > 0 && abs(v.toInt() - prev) > GLITCH_THRESHOLD) glitches++
            prev = v.toInt()
            if (a < SILENCE) {
                silenceRun++
                if (silenceRun > maxSilence) maxSilence = silenceRun
            } else {
                silenceRun = 0
            }
            windowSum += v.toDouble()
            windowSq += v.toDouble() * v.toDouble()
            windowCount++
        }
        if (now - windowStart >= 1_000L) {
            if (windowCount > 0) secondRms.add(sqrt(windowSq / windowCount) / 32768.0)
            if (secondRms.size > SECONDS_KEPT) secondRms.removeAt(0)
            windowStart = now
            windowSum = 0.0
            windowSq = 0.0
            windowCount = 0
        }
        if (now - intervalStart >= REPORT_MS) report(now)
    }

    private fun report(now: Long) {
        val seconds = (now - intervalStart) / 1000.0
        val measured = if (seconds > 0 && samples > 0) samples / seconds else 0.0
        val rms = if (samples > 0) sqrt(sumSq / samples) / 32768.0 else 0.0
        val clipPct = if (samples > 0) clips * 100.0 / samples else 0.0
        val glitchPct = if (samples > 0) glitches * 100.0 / samples else 0.0
        val floor = percentile(secondRms, 0.10)
        val line = "rate=$rate measured=${measured.toInt()} chunks=$chunks samples=$samples " +
            "rms=${"%.3f".format(rms)} peak=$peak clip=${"%.2f".format(clipPct)}% " +
            "glitches=${"%.3f".format(glitchPct)}% silenceMax=${"%.2f".format(maxSilence.toDouble() / AudioRates.OUTPUT)}s " +
            "buffer=$bufferDepth noiseFloor=${"%.3f".format(floor)}"
        Log.d(TAG, line)
        if (rate > 0 && abs(measured - rate) > rate * 0.02) {
            Log.w(TAG, "RATE MISMATCH: measured ${measured.toInt()} Hz vs $rate Hz")
        }
        if (glitchPct > 0.1) Log.w(TAG, "DISCONTINUITIES: $glitches glitch samples ($glitchPct%)")
        if (clipPct > 1.0) Log.w(TAG, "CLIPPING: $clips samples ($clipPct%)")

        // reset interval accumulators, keep the rolling noise-floor window
        intervalStart = now
        chunks = 0
        samples = 0
        sum = 0.0
        sumSq = 0.0
        peak = 0
        clips = 0
        glitches = 0
        prev = 0
        maxSilence = 0
        silenceRun = 0
    }

    private fun percentile(values: List<Double>, p: Double): Double {
        if (values.isEmpty()) return 0.0
        val sorted = values.sorted()
        return sorted[(sorted.size * p).toInt().coerceIn(0, sorted.size - 1)]
    }
}
