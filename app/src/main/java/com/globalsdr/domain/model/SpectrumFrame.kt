/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.domain.model

/**
 * OpenWebRX FFT frame. Values are signed centi-dB (e.g. -6812 = -68.12 dB);
 * they must not be abs()'d or mis-scaled before plotting, or weak signals
 * are drawn as strong ones and the waterfall washes out to white or black.
 */
 data class SpectrumFrame(
     val timestamp: Long,
     val frequencyStartHz: Long,
     val frequencySpanHz: Long,
     val binsCentidB: ShortArray,
     val fftSize: Int,
     /** Monotonic per-connection frame number, used to correlate spectrum/waterfall and the diagnostic log. */
     val frameNumber: Long = 0L,
 )