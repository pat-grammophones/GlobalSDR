/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.data.protocol

import com.globalsdr.domain.model.ConnectionState
import com.globalsdr.domain.model.DemodMode
import com.globalsdr.domain.model.SdrReceiver
import com.globalsdr.domain.model.SpectrumFrame
import com.globalsdr.domain.model.WaterfallFrame
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Common remote-receiver contract. All DSP stays server-side; this interface
 * only transports the server's audio and waterfall frames.
 */
interface SdrConnection {
    val receiver: SdrReceiver
    val connectionState: StateFlow<ConnectionState>
    val audioStream: Flow<ByteArray>
    val waterfallFrames: Flow<WaterfallFrame>
    /** Signed OpenWebRX FFT values; empty for protocols without a spectrum stream. */
    val spectrumFrames: Flow<SpectrumFrame>
    val currentFrequency: StateFlow<Long>
    val demodMode: StateFlow<DemodMode>
    /**
     * Frequencies the receiver can actually be tuned to, or null when the
     * protocol/driver does not report a fixed range. Tuning outside this must
     * be rejected: the server would otherwise silently ignore/clamp the offset
     * and the UI would show a frequency the receiver is not on.
     */
    val tunableRangeHz: ClosedRange<Long>? get() = null
    /** Server audio rate in Hz, once known (12000, 20250, 48000, ...). */
    val audioSampleRate: StateFlow<Int>

    /**
     * Modulation names the server advertised (lower-case). Empty means the
     * protocol did not report them; callers must then use conservative
     * protocol defaults and never claim a mode the server did not advertise.
     */
    val reportedModes: StateFlow<Set<String>>

    suspend fun connect()
    suspend fun disconnect()
    suspend fun tune(frequencyHz: Long, mode: DemodMode, bandwidthHz: Int = 0)
    suspend fun setBandwidth(hz: Int)
    suspend fun setVolume(percent: Int)

    /** Optional server-side DSP tweak; implementations without DSP support no-op. */
    fun setSquelch(level: Int) {
    }
}
