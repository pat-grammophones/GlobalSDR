/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.domain.model

import java.util.Locale

/**
 * Receiver filter bandwidth and its two symmetric passband boundaries.
 *
 * The boundaries always sit at [center] +/- bandwidth/2, so dragging either
 * edge moves the other edge by the same amount and the centre marker never
 * moves. The value is clamped to the range the SDR backends can implement.
 */
object FilterBandwidth {
    /** Narrowest usable filter; keeps the two edges apart at the centre. */
    const val MIN_HZ = 100

    /** Conservative upper bound for a symmetric filter on 2.4-3 MSPS receivers. */
    const val MAX_HZ = 1_000_000

    /** Defaults already used by the project's mode tuning. */
    fun defaultFor(mode: DemodMode): Int = when (mode) {
        DemodMode.WFM, DemodMode.FM -> 200_000
        DemodMode.NFM -> 12_500
        else -> 3_000
    }

    fun clamp(hz: Int): Int = hz.coerceIn(MIN_HZ, MAX_HZ)

    fun halfBandwidth(hz: Int): Int = clamp(hz) / 2

    /** The two edge frequencies around [centerHz], in the same order. */
    fun boundaries(centerHz: Long, bandwidthHz: Int): Pair<Long, Long> {
        val half = halfBandwidth(bandwidthHz)
        return (centerHz - half) to (centerHz + half)
    }

    /**
     * Bandwidth implied by dragging [boundaryHz] while the centre stays at
     * [centerHz]. [left] says which edge the finger is on, so a drag past the
     * centre is clamped to [MIN_HZ] instead of flipping to the other edge.
     */
    fun bandwidthForBoundary(centerHz: Long, boundaryHz: Long, left: Boolean): Int {
        val delta = if (left) centerHz - boundaryHz else boundaryHz - centerHz
        if (delta <= 0L) return MIN_HZ
        val doubled = (delta.coerceAtMost(MAX_HZ / 2L) * 2L).toInt()
        return clamp(doubled)
    }

    fun format(hz: Int): String {
        val clamped = clamp(hz)
        return when {
            clamped >= 1_000_000 -> String.format(Locale.US, "%.2f MHz", clamped / 1_000_000.0)
            clamped >= 1_000 -> String.format(Locale.US, "%.1f kHz", clamped / 1_000.0)
            else -> "$clamped Hz"
        }
    }
}