/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.domain.model

data class WaterfallFrame(
    val timestamp: Long,
    val frequencyStartHz: Long,
    val frequencySpanHz: Long,
    val bins: ByteArray,
    val fftSize: Int,
    /** True when [bins] are linear dB intensities (0 = -120 dB, 255 = 0 dB). */
    val binsAreDb: Boolean = false,
    /** Monotonic per-connection frame number, used to correlate frames and the diagnostic log. */
    val frameNumber: Long = 0L,
)
