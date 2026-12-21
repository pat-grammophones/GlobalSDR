/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.domain.model

enum class SdrProtocol { KIWI, OPENWEBRX, WEBSDR, WEB888, FMDX }

enum class DemodMode { AM, LSB, USB, CW, FM, NFM, WFM }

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
    val userMessage: String
        get() = when (type) {
            FailureType.OFFLINE -> "Receiver is offline"
            FailureType.FULL -> "Receiver is full"
            FailureType.TIMEOUT -> "Did not respond"
            FailureType.PROTOCOL_MISMATCH -> "Unsupported configuration"
            FailureType.UNSUPPORTED -> "Unsupported configuration"
        }

    val recoveryHint: String
        get() = when (type) {
            FailureType.OFFLINE -> "Try the nearest online alternative."
            FailureType.FULL -> "Three alternatives within 500 km are shown below."
            FailureType.TIMEOUT -> "Retry or choose an alternative."
            FailureType.PROTOCOL_MISMATCH -> "Falling back to WebView mode where available."
            FailureType.UNSUPPORTED -> "Falling back to WebView mode where available."
        }
}
