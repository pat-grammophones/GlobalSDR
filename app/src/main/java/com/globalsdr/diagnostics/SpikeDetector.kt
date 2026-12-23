/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.diagnostics

import kotlin.math.abs

/**
 * Detects sudden isolated amplitude peaks in a dB trace.
 *
 * Observational only: the input array is never modified. A spike is a run of
 * bins whose value sits more than [thresholdDb] above the median of the
 * surrounding [radius] bins on each side. Runs may be a single bin or many
 * bins wide; both are reported.
 */
object SpikeDetector {
    data class Candidate(
        val firstBin: Int,
        val lastBin: Int,
        val peakBin: Int,
        val peak: Float,
        val median: Float,
    ) {
        val widthBins: Int get() = lastBin - firstBin + 1
        val excessDb: Float get() = peak - median
    }

    fun detect(
        values: FloatArray,
        thresholdDb: Float = 20f,
        radius: Int = 6,
    ): List<Candidate> {
        val n = values.size
        if (n < 3 || radius < 1) return emptyList()
        val r = radius.coerceAtMost((n - 1) / 2)
        val scratch = FloatArray(2 * r)
        val marked = BooleanArray(n)

        for (i in 0 until n) {
            val med = medianExcluding(values, i, r, scratch)
            if (values[i] > med + thresholdDb) marked[i] = true
        }

        val out = ArrayList<Candidate>(4)
        var i = 0
        while (i < n) {
            if (!marked[i]) {
                i++
                continue
            }
            var j = i
            while (j + 1 < n && marked[j + 1]) j++
            var peakBin = i
            var peak = values[i]
            for (k in i..j) {
                if (values[k] > peak) {
                    peak = values[k]
                    peakBin = k
                }
            }
            val med = medianExcluding(values, peakBin, r, scratch)
            out.add(Candidate(i, j, peakBin, peak, med))
            i = j + 1
        }
        return out
    }

    /**
     * Median of the neighbours around [i], excluding [i] itself. Excluding the
     * centre keeps a genuine multi-bin plateau detectable: with a window that
     * includes the centre, a 5-bin plateau would outvote its own baseline.
     */
    private fun medianExcluding(values: FloatArray, i: Int, radius: Int, scratch: FloatArray): Float {
        var len = 0
        val lo = (i - radius).coerceAtLeast(0)
        val hi = (i + radius).coerceAtMost(values.lastIndex)
        for (k in lo..hi) {
            if (k != i) scratch[len++] = values[k]
        }
        for (k in 1 until len) {
            val v = scratch[k]
            var m = k - 1
            while (m >= 0 && scratch[m] > v) {
                scratch[m + 1] = scratch[m]
                m--
            }
            scratch[m + 1] = v
        }
        if (len == 0) return 0f
        return if (len % 2 == 1) scratch[len / 2] else (scratch[len / 2 - 1] + scratch[len / 2]) / 2f
    }
}
