/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.domain.model

enum class SdrProtocol { KIWI, OPENWEBRX, WEBSDR, WEB888, FMDX }

enum class DemodMode { AM, LSB, USB, CW, FM, NFM, WFM,
    // Additional modes advertised by OpenWebRX servers. They are only shown
    // when the server reports support; the app never pretends otherwise.
    SAM, BCFM, IQ, DMR, DSTAR, NXDN, YSF, FUSION, P25, DAB, HDR,
    // Digital modes that OpenWebRX bookmarks can carry. They are tuned and
    // displayed from the server bookmark, but stay out of the analog mode row.
    PSK, RTTY, FT8, FT4, JS8, WSPR, JT9, APRS, WINS,
}

/** True for modes the server demodulates but the app's analog mode row omits. */
val DemodMode.isDigital: Boolean get() = this in DIGITAL_MODES

private val DIGITAL_MODES = setOf(
    DemodMode.DMR, DemodMode.DSTAR, DemodMode.YSF, DemodMode.FUSION, DemodMode.PSK,
    DemodMode.RTTY, DemodMode.FT8, DemodMode.FT4, DemodMode.JS8, DemodMode.WSPR,
    DemodMode.JT9, DemodMode.APRS, DemodMode.WINS,
)

/** A bookmark/frequency marker published by an OpenWebRX server over /ws/. */
data class ServerBookmark(
    val frequencyHz: Long,
    val modulation: DemodMode,
    val name: String,
    val description: String,
    val underlying: String,
    val scannable: Boolean = false,
    /** Raw modulation string from the server, kept for digital modes and diagnostics. */
    val modulationRaw: String = "",
) {
    /** Stable identity for de-duplication within one server. */
    val key: String
        get() = listOf(frequencyHz, modulationRaw.ifEmpty { modulation.name.lowercase() }, name.trim().lowercase(), underlying.trim().lowercase())
            .joinToString("\u001f")
}

enum class Band { HF, VHF, UHF, FM }

enum class ConnectionState {
    DISCONNECTED,
    CONNECTING,
    HANDSHAKING,
    STREAMING,
    ERROR,
}

enum class FailureType {
    OFFLINE,
    FULL,
    TIMEOUT,
    PROTOCOL_MISMATCH,
    UNSUPPORTED,
}

data class ConnectionFailure(
    val type: FailureType,
    val message: String,
    val alternatives: List<SdrReceiver> = emptyList(),
) {
}
