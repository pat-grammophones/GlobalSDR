package com.globalsdr.data.protocol

/**
 * Tunable range implied by an OpenWebRX receiver's centre and sample rate:
 * [centerFreqHz] ± [sampleRateHz]/2. Returns null when the config is unknown.
 */
internal fun tunableRangeFor(centerFreqHz: Long, sampleRateHz: Long): ClosedRange<Long>? {
    if (centerFreqHz <= 0L || sampleRateHz <= 0L) return null
    val half = sampleRateHz / 2
    return (centerFreqHz - half).coerceAtLeast(0L)..(centerFreqHz + half)
}