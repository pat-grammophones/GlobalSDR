/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.data.protocol

import com.globalsdr.domain.model.DemodMode
import com.globalsdr.domain.model.FilterBandwidth

object KiwiProtocol {
    const val USER_AGENT = "Mozilla/5.0 (Android) GlobalSDR/1.0"
    const val AUDIO_PREFIX = "SND"
    const val WATERFALL_PREFIX = "W/F"

    /** JSON form retained for diagnostics/tests; Kiwi servers use SET text control. */
    fun tuneJson(freq: Long, mode: DemodMode, bw: Int): String = buildString {
        append("{\"tune\":{\"freq\":").append(freq)
        append(",\"mode\":\"").append(mode.name.lowercase()).append('"')
        append(",\"bw\":").append(bw).append("}}")
    }

    fun modeName(mode: DemodMode): String = when (mode) {
        DemodMode.AM -> "am"
        DemodMode.LSB -> "lsb"
        DemodMode.USB -> "usb"
        DemodMode.CW -> "cw"
        DemodMode.FM, DemodMode.NFM -> "nfm"
        DemodMode.WFM -> "wfm"
        // Digital modes Kiwi may pass through; the server decides what it supports.
        else -> mode.name.lowercase()
    }

    fun cuts(mode: DemodMode, bandwidthHz: Int): Pair<Int, Int> {
        val bw = FilterBandwidth.clamp(bandwidthHz.takeIf { it > 0 } ?: FilterBandwidth.defaultFor(mode))
        val half = bw / 2
        return -half to half
    }

    fun tuneCommand(freqHz: Long, mode: DemodMode, bandwidthHz: Int): String {
        val (low, high) = cuts(mode, bandwidthHz)
        return "SET mod=${modeName(mode)} low_cut=$low high_cut=$high freq=${freqHz / 1000.0}"
    }

    fun authCommand(): String = "SET auth t=kiwi p="

    fun audioSetupCommands(sampleRate: Int, freqHz: Long, mode: DemodMode, bandwidthHz: Int): List<String> = listOf(
        "SET AR OK in=$sampleRate out=48000",
        "SET compression=0",
        "SET agc=1 hang=0 thresh=-100 slope=6 decay=1000 manGain=50",
        tuneCommand(freqHz, mode, bandwidthHz),
        "SET ident_user=GlobalSDR",
        "SET keepalive",
    )

    fun waterfallCommands(freqHz: Long): List<String> = listOf(
        "SET zoom=0 cf=${freqHz / 1000.0}",
        "SET maxdb=-10 mindb=-110",
        "SET wf_comp=0",
        "SET wf_speed=3",
        "SET ident_user=GlobalSDR",
        "SET keepalive",
    )

    data class AudioFrame(val pcm: ByteArray, val compressed: Boolean)

    /**
     * Kiwi SND frame: "SND" + flags:u8 + seq:u32le + smeter:u16be + PCM.
     * Non-ADPCM audio is signed big-endian 16-bit mono PCM.
     */
    fun parseAudioFrame(frame: ByteArray): AudioFrame? {
        if (frame.size < 10 || String(frame, 0, 3) != AUDIO_PREFIX) return null
        val flags = frame[3].toInt() and 0xff
        val compressed = (flags and 0x10) != 0
        return AudioFrame(frame.copyOfRange(10, frame.size), compressed)
    }

    /** Convert signed big-endian PCM to little-endian. */
    fun pcmBigEndianToLittleEndian(input: ByteArray): ByteArray {
        val out = ByteArray(input.size)
        var i = 0
        while (i + 1 < input.size) {
            out[i] = input[i + 1]
            out[i + 1] = input[i]
            i += 2
        }
        if (i < input.size) out[i] = input[i]
        return out
    }

    data class WaterfallData(val bins: ByteArray, val fftSize: Int)

    /**
     * Kiwi W/F frame: "W/F" + pad:u8 + x_bin:u32le + flags:u32le + seq:u32le
     * + 1024 bytes of 0..255 magnitudes (at zoom 0 / 1024 FFT).
     */
    fun parseWaterfallFrame(frame: ByteArray): WaterfallData? {
        if (frame.size < 16 || String(frame, 0, 3) != WATERFALL_PREFIX) return null
        val bins = frame.copyOfRange(16, frame.size)
        val fft = if (bins.size == 1024) 1024 else bins.size
        return WaterfallData(bins, fft)
    }

    fun parseMsg(frame: ByteArray): Map<String, String>? {
        if (frame.size < 4 || String(frame, 0, 3) != "MSG") return null
        val text = String(frame, 4, frame.size - 4, Charsets.UTF_8)
        val out = LinkedHashMap<String, String>()
        for (part in text.split(' ')) {
            if (part.isEmpty()) continue
            val eq = part.indexOf('=')
            if (eq > 0) out[part.substring(0, eq)] = part.substring(eq + 1)
            else out[part] = ""
        }
        return out
    }
}
