/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.domain.model

/**
 * OpenWebRX FFT frame. Values are signed FFT samples in centi-dB
 * (e.g. -6000 = -60 dB, 0 = 0 dB); they must not be abs()'d or turned into
 * magnitude bytes before plotting, or weak signals are drawn as strong ones.
 */
data class SpectrumFrame(
    val timestamp: Long,
    val frequencyStartHz: Long,
    val frequencySpanHz: Long,
    val binsCentidB: ShortArray,
    val fftSize: Int,
)