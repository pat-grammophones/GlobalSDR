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
)
